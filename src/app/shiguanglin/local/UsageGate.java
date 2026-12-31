package app.shiguanglin.local;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.telecom.TelecomManager;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Only observe app changes during a user-started strict timer in the background. */
final class UsageGate {
    private final Context context;
    private static final long OVERLAP_MS=1500, RECHECK_MS=3000, HISTORY_MS=60000;
    private static final long DEEP_RECHECK_MS=9000, DEEP_HISTORY_MS=300000;
    private static final long TRANSITION_MS=5000, SPLIT_RESUME_MS=250;
    private long lastPoll,lastRecheck,lastDeepCheck,lastResume;
    private Screen current,allowedPane;
    private boolean ordinary;
    private String foreground;
    private final Set<String> systemSurfaces=new HashSet<>();
    UsageGate(Context context){this.context=context;}
    static boolean granted(Context c){
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        try{
            return ops!=null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
        }catch(SecurityException denied){return false;}
    }
    static boolean ready(Context c){return granted(c) && Settings.canDrawOverlays(c);}
    boolean asleep(){
        return !context.getSystemService(PowerManager.class).isInteractive()
                || context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    // Never put a reminder over system navigation, access controls or the phone.
    private boolean ordinaryApp(String pkg){
        PackageManager pm=context.getPackageManager();
        try{
            if(systemSurfaces.isEmpty()){
                Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                for(ResolveInfo r:pm.queryIntentActivities(home,0))systemSurfaces.add(r.activityInfo.packageName);
                for(ResolveInfo r:pm.queryIntentActivities(new Intent(Settings.ACTION_SETTINGS),0))
                    systemSurfaces.add(r.activityInfo.packageName);
                systemSurfaces.add("com.android.permissioncontroller");
                systemSurfaces.add("com.google.android.permissioncontroller");
                systemSurfaces.add("com.android.systemui");
                systemSurfaces.add("com.android.settings");
                systemSurfaces.add("com.android.emergency");
                systemSurfaces.add("com.android.packageinstaller");
                systemSurfaces.add("com.google.android.packageinstaller");
                systemSurfaces.add("com.android.incallui");
                systemSurfaces.add("com.google.android.dialer");
                systemSurfaces.add("com.android.dialer");
                systemSurfaces.add("com.android.documentsui");
                systemSurfaces.add("com.google.android.documentsui");
                systemSurfaces.add("com.android.phone");
                systemSurfaces.add("com.android.server.telecom");
                TelecomManager calls=context.getSystemService(TelecomManager.class);
                if(calls!=null)systemSurfaces.add(calls.getDefaultDialerPackage());
            }
            return !systemSurfaces.contains(pkg) && pm.getLaunchIntentForPackage(pkg)!=null;
        }catch(RuntimeException unavailable){return false;}
    }
    // UsageEvents exposes activity names but no public instance ID. A pause
    // belongs to its own page. Pair a trailing stop with that pause before
    // considering it evidence that a newly resumed copy of the page stopped.
    private static final class Screen {
        final String pkg,name;
        final long at;
        Screen(UsageEvents.Event event){
            pkg=event.getPackageName();name=event.getClassName();at=event.getTimeStamp();
        }
        boolean matches(UsageEvents.Event event){
            return pkg.equals(event.getPackageName()) &&
                (name==null || event.getClassName()==null || name.equals(event.getClassName()));
        }
    }
    // Android can resume both panes within the same layout change, in either
    // order. A.pause -> B.resume -> A.resume leaves B interactive. A normal
    // return with B.pause, a third app or a system surface ends the pair.
    private boolean layoutResume(Screen next,ArrayDeque<Screen> pauses,Session s){
        if(current==null || s.allowed.contains(current.pkg) || !s.allowed.contains(next.pkg)
                || context.getPackageName().equals(next.pkg))return false;
        boolean paired=allowedPane!=null && allowedPane.pkg.equals(next.pkg);
        if(paired && next.at-allowedPane.at<=SPLIT_RESUME_MS)return true;
        for(Screen prior:pauses){
            if(!prior.pkg.equals(next.pkg) || next.at-prior.at>SPLIT_RESUME_MS)continue;
            // An allowlisted settings or dialer activity is still a protected surface.
            if(paired || prior.at<=current.at)return ordinaryApp(next.pkg);
        }
        return false;
    }
    private void read(UsageEvents events,Session s,long from){
        // Rebuild a transition as a unit on every overlapping read. Once it
        // ages out, retain just the active pages, never a log of past apps.
        if(from<=lastResume){current=allowedPane=null;lastResume=0;}
        ArrayDeque<Screen> pauses=new ArrayDeque<>();
        UsageEvents.Event e=new UsageEvents.Event();
        while(events.hasNextEvent()){
            events.getNextEvent(e);
            if(e.getPackageName()==null)continue;
            long at=e.getTimeStamp();
            while(!pauses.isEmpty() && at-pauses.peek().at>TRANSITION_MS)pauses.remove();
            switch(e.getEventType()){
                case UsageEvents.Event.ACTIVITY_RESUMED:
                    Screen next=new Screen(e);
                    if(layoutResume(next,pauses,s)){
                        // Keep the other pane's resume as the replay anchor.
                        // Rotating or recreating the allowed side cannot dismiss it.
                        allowedPane=next;
                    }else{
                        current=next;allowedPane=null;lastResume=at;
                    }
                    break;
                case UsageEvents.Event.ACTIVITY_PAUSED:
                    pauses.add(new Screen(e));
                    dismiss(e);
                    break;
                case UsageEvents.Event.ACTIVITY_STOPPED:
                    Screen paired=null;
                    for(Screen prior:pauses)if(prior.matches(e)){paired=prior;break;}
                    if(paired!=null)pauses.remove(paired);
                    else dismiss(e);
                    break;
            }
        }
    }
    private void dismiss(UsageEvents.Event e){
        if(current!=null && current.matches(e))current=allowedPane=null;
    }
    void reset(){
        current=allowedPane=null;foreground=null;lastPoll=lastRecheck=lastDeepCheck=lastResume=0;
        ordinary=false;systemSurfaces.clear();
    }
    boolean poll(Session s){return poll(s,System.currentTimeMillis());}
    boolean poll(Session s,long wall){
        if(asleep())return false;
        if(!ready(context)){reset();return false;}
        if(wall<lastPoll)reset();
        long now=Grove.now();
        // An adjusted clock can place the stored start in the future. Keep
        // the timer on elapsed realtime and translate only the query bound.
        long start=s.start;
        if(wall<start || wall-s.wall<now-s.mark-1000)start=Math.max(0,wall-s.elapsed(now));
        boolean deep=lastPoll==0 || wall-lastDeepCheck>=DEEP_RECHECK_MS;
        boolean recheck=deep || wall-lastRecheck>=RECHECK_MS;
        long from=lastPoll==0?start:lastPoll-OVERLAP_MS;
        if(recheck)from=Math.min(from,wall-(deep?DEEP_HISTORY_MS:HISTORY_MS));
        // Include the pause preceding the newest resume on partial replays.
        // Never shorten an unread polling gap, even after a long suspension.
        if(from<=lastResume+TRANSITION_MS)from=lastResume-TRANSITION_MS;
        from=Math.max(start,from);
        try{
            UsageEvents events=context.getSystemService(UsageStatsManager.class).queryEvents(from,wall+1);
            if(events==null){reset();return false;}
            read(events,s,from);
            lastPoll=wall;
            if(recheck)lastRecheck=wall;
            if(deep)lastDeepCheck=wall;
        }catch(SecurityException|IllegalArgumentException denied){reset();return false;}
        String next=current==null?null:current.pkg;
        if(!java.util.Objects.equals(foreground,next) || (recheck && !ordinary)){
            foreground=next;
            ordinary=next!=null && !context.getPackageName().equals(next) &&
                !s.allowed.contains(next) && ordinaryApp(next);
        }
        return s.blocks(foreground,ordinary,Grove.now());
    }
}
