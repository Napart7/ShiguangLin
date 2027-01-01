package app.shiguanglin.local;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;

/**
 * One foreground timer owns one policy loop and at most one usage query.
 * Window signals never queue behind UsageStats. Only worker touches the gate.
 */
final class FocusMonitor {
    static final long PERIOD_MS=220;
    private static final long MAX_QUERY_MS=1500;
    private static final long WINDOW_SETTLE_MS=500;
    final Session session;
    private final Session snapshot;
    private final Grove app;
    private final Runnable changed;
    private final UsageGate gate;
    private final HandlerThread thread=new HandlerThread("ShiguangLinFocus");
    private final HandlerThread reader=new HandlerThread("SglUsageQuery");
    private final Handler worker,queries;
    private UsageGate.Read pending;
    private volatile boolean closed;
    private volatile long revision;
    private long appliedRevision,returnGraceUntil;
    private boolean registered,restricted;
    private boolean awaitingWindow,confirmed;
    private long checkRestrictionAt;
    private AppOpsManager ops;
    private final Runnable scan=this::scan;
    private final Runnable settle=this::settle;
    private final Runnable refresh=this::environmentChanged;
    private final AppOpsManager.OnOpChangedListener grants=(op,pkg)->postRefresh();
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){environmentChanged();}
    };

    FocusMonitor(Grove app,Session session,Runnable changed){
        this.app=app;this.session=session;this.changed=changed;
        snapshot=session.monitorSnapshot();gate=new UsageGate(app);
        gate.windowEvents=app.health.windowEvents;gate.usageChanges=app.health.usageChanges;
        thread.start();worker=new Handler(thread.getLooper());
        reader.start();queries=new Handler(reader.getLooper());
    }
    void start(long returnedAt){
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(android.telecom.TelecomManager.ACTION_DEFAULT_DIALER_CHANGED);
        try{
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(screen,filter);
            registered=true;
        }catch(RuntimeException unavailable){/* Polling still checks the screen. */}
        try{
            ops=app.getSystemService(AppOpsManager.class);
            if(ops!=null){
                ops.startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS,app.getPackageName(),grants);
                ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,app.getPackageName(),grants);
            }
        }catch(RuntimeException unavailable){/* Polling still checks both grants. */}
        app.health.response(FocusHealth.Status.STARTING,Grove.now());
        returned(returnedAt);
    }
    private void postRefresh(){
        if(!closed)app.handler.post(refresh);
    }
    private void environmentChanged(){
        if(closed || app.monitor!=this)return;
        if(UsageGate.locked(app) || !UsageGate.ready(app)){
            app.reminder.hide();app.health.suspend();
        }
        app.syncSignals();
        invalidate(gate::environmentChanged);
    }
    void topHint(){
        returnGraceUntil=Grove.now()+250;
        request();
    }
    void returned(long wall){
        returnGraceUntil=0;
        invalidate(()->gate.returned(wall));
    }
    void request(){
        if(closed)return;
        worker.removeCallbacks(scan);worker.post(scan);
    }
    void departed(long wall){
        if(!closed)worker.post(()->gate.departed(wall));
    }
    void forgetWindow(){
        if(closed)return;
        worker.post(()->{
            if(closed || appliedRevision!=revision)return;
            boolean assisted=gate.windowMatch;
            cancelSettle();
            gate.forgetWindow();
            if(assisted)publish(appliedRevision,FocusHealth.Status.RUNNING,false);
            request();
        });
    }
    void window(String name,String page,long wall){
        if(closed)return;
        long version=revision;
        worker.post(()->{
            if(closed || version!=revision || !snapshot.monitoring(Grove.now()))return;
            long now=app.wallTime();
            if(now<wall || now-wall>1500 || UsageGate.locked(app) || !UsageGate.ready(app))return;
            try{
                if(!gate.window(name,page,wall))return;
                boolean show=gate.fromWindow(snapshot,now);
                publish(version,FocusHealth.Status.RUNNING,show);
            }catch(RuntimeException unavailable){request();}
        });
    }
    // Only a confirmed return or a change to the environment invalidates
    // queries in flight. A stream of dialogs cannot starve foreground checks.
    private void invalidate(Runnable command){
        if(closed)return;
        long version=++revision;
        worker.post(()->{
            if(closed)return;
            cancelSettle();
            try{command.run();}catch(RuntimeException unavailable){gate.reset();}
            appliedRevision=version;
            if(version==revision){
                request();
            }
        });
    }
    private boolean available(long version){
        if(closed || version!=revision || !snapshot.monitoring(Grove.now()))return false;
        boolean locked=UsageGate.locked(app);
        if(locked || !UsageGate.ready(app)){
            gate.reset();
            publish(version,locked?FocusHealth.Status.ASLEEP:FocusHealth.Status.PERMISSION,false);
            return false;
        }
        return true;
    }
    private void scan(){
        long version=appliedRevision;
        if(closed || version!=revision || !snapshot.monitoring(Grove.now()))return;
        worker.removeCallbacks(scan);
        boolean awake=available(version);
        worker.postDelayed(scan,awake?PERIOD_MS:750);
        if(!awake)return;
        try{
            if(pending!=null){
                if(Grove.now()-pending.began>MAX_QUERY_MS)slowQuery(version);
                return;
            }
            UsageGate.Read read=gate.prepare(snapshot,app.wallTime());
            if(read==null){publish(version,FocusHealth.Status.RUNNING,false);return;}
            pending=read;
            queries.post(()->{
                if(!closed && version==revision)read.load(app);
                if(!closed)worker.post(()->complete(version,read));
            });
        }catch(RuntimeException unavailable){
            gate.reset();publish(version,FocusHealth.Status.UNAVAILABLE,false);
        }
    }
    private void complete(long version,UsageGate.Read read){
        if(closed || pending!=read)return;
        pending=null;
        if(version!=revision){request();return;}
        if(!available(version))return;
        try{
            // The provider snapshots a fixed end time. A scan that fell
            // inside this read could not see a fast switch after that end.
            long age=Grove.now()-read.began;
            if(age>=PERIOD_MS)request();
            if(age>MAX_QUERY_MS){slowQuery(version);return;}
            boolean show=gate.complete(snapshot,read);
            publish(version,gate.unavailable && !show?FocusHealth.Status.UNAVAILABLE:FocusHealth.Status.RUNNING,show);
        }catch(RuntimeException unavailable){
            gate.reset();publish(version,FocusHealth.Status.UNAVAILABLE,false);
        }
    }
    private void slowQuery(long version){
        boolean show=gate.windowOnly(snapshot,app.wallTime());
        publish(version,gate.windowMatch?FocusHealth.Status.RUNNING:FocusHealth.Status.UNAVAILABLE,show);
    }
    private void cancelSettle(){
        if(awaitingWindow)worker.removeCallbacks(settle);
        awaitingWindow=confirmed=false;
    }
    private void settle(){
        awaitingWindow=false;
        long version=appliedRevision;
        if(!available(version))return;
        try{
            confirmed=gate.fromWindow(snapshot,app.wallTime());
            publish(version,FocusHealth.Status.RUNNING,confirmed);
        }catch(RuntimeException unavailable){
            gate.reset();publish(version,FocusHealth.Status.UNAVAILABLE,false);
        }
    }
    private void publish(long version,FocusHealth.Status status,boolean needed){
        long now=Grove.now();
        if(closed || version!=revision || !snapshot.monitoring(now))return;
        // With no activity history, the first cue may be a departing splash.
        // Taking focus now can prevent the real app's final window event.
        // Let it settle once, even if the query stalls or cues keep arriving.
        if(needed && !confirmed && gate.needsWindowConfirmation(awaitingWindow)){
            if(!awaitingWindow){
                awaitingWindow=true;
                worker.postDelayed(settle,WINDOW_SETTLE_MS);
            }
            return;
        }
        cancelSettle();
        confirmed=needed;
        final boolean windowMatch=gate.windowMatch,limited=gate.limitedVisibility;
        final int windowEvents=gate.windowEvents,usageChanges=gate.usageChanges;
        if(now>=checkRestrictionAt){
            restricted=backgroundRestricted();checkRestrictionAt=now+10000;
        }
        final boolean limitedBySystem=restricted;
        // Keep at most one pending result while the main looper is busy.
        app.handler.removeCallbacksAndMessages(this);
        app.handler.postAtTime(()->deliver(version,now,status,needed,windowMatch,limited,limitedBySystem,windowEvents,usageChanges),
            this,android.os.SystemClock.uptimeMillis());
    }
    private boolean backgroundRestricted(){
        if(Build.VERSION.SDK_INT<28)return false;
        try{return app.getSystemService(ActivityManager.class).isBackgroundRestricted();}
        catch(RuntimeException unavailable){return false;}
    }
    private void deliver(long version,long when,FocusHealth.Status status,boolean needed,
            boolean windowMatch,boolean limited,boolean restricted,int windows,int changes){
        if(closed || app.monitor!=this || app.s!=session || version!=revision)return;
        if(!session.monitoring(Grove.now())){app.reminder.hide();return;}
        FocusHealth h=app.health;
        boolean transition=h.status!=status;
        h.response(status,when);h.backgroundRestricted=restricted;
        h.limitedVisibility|=limited;h.windowEvents=windows;h.usageChanges=changes;
        if(status==FocusHealth.Status.PERMISSION || status==FocusHealth.Status.ASLEEP){
            h.suspend();app.reminder.hide();
        }else{
            long now=Grove.now();
            boolean fresh=now-when<1000 && now>=returnGraceUntil;
            if(windowMatch && needed && fresh)h.windowAssisted=true;
            h.sample(when,needed && fresh);
            if(h.canAttach(now))app.reminder.showFor(session);
            else app.reminder.hide();
        }
        if(transition)app.syncSignals();
        changed.run();
    }
    void close(){
        if(closed)return;
        closed=true;
        if(registered){
            try{app.unregisterReceiver(screen);}catch(RuntimeException ignored){}
        }
        if(ops!=null){
            try{ops.stopWatchingMode(grants);}catch(RuntimeException ignored){}
        }
        queries.removeCallbacksAndMessages(null);reader.quitSafely();
        worker.removeCallbacksAndMessages(null);thread.quitSafely();
        app.handler.removeCallbacksAndMessages(this);app.handler.removeCallbacks(refresh);
    }
}
