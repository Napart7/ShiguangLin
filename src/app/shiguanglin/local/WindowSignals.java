package app.shiguanglin.local;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional, enabled only by the user in Android settings. Request just activity
 * window changes, and only during an unlocked strict session. No node access,
 * gestures, text, screenshots, notification events, or accessibility overlays.
 */
public final class WindowSignals extends AccessibilityService {
    private Grove app;
    private boolean listening;
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        app=(Grove)getApplication();app.signals=this;
        sync();
    }
    void sync(){
        if(app==null || app.signals!=this)return;
        boolean enabled=active();
        try{
            AccessibilityServiceInfo info=getServiceInfo();
            if(info==null)return;
            int mask=enabled?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:0;
            if(info.eventTypes!=mask){
                info.eventTypes=mask;
                setServiceInfo(info);
            }
            listening=enabled;
        }catch(RuntimeException unavailable){listening=false;}
        if(!listening && app.monitor!=null)app.monitor.forgetWindow();
    }
    boolean listening(){return listening;}
    private boolean active(){
        return app!=null && app.signals==this && app.monitor!=null && app.timerRunning
            && app.s!=null && app.monitor.session==app.s && app.s.monitoring(Grove.now())
            && !UsageGate.locked(app) && UsageGate.ready(app);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(!listening || event==null || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !active())return;
        long age=SystemClock.uptimeMillis()-event.getEventTime();
        if(age<0 || age>1500 || age>app.s.elapsed(Grove.now()))return;
        CharSequence pkg=event.getPackageName(),page=event.getClassName();
        if(pkg==null || page==null || getPackageName().contentEquals(pkg))return;
        app.monitor.window(pkg.toString(),page.toString(),app.wallTime()-age);
    }
    @Override public void onInterrupt(){
        if(app!=null && app.signals==this && app.monitor!=null)app.monitor.forgetWindow();
    }
    private void detach(){
        listening=false;
        if(app!=null && app.signals==this){
            app.signals=null;
            if(app.monitor!=null)app.monitor.forgetWindow();
        }
        app=null;
    }
    @Override public boolean onUnbind(Intent intent){detach();return super.onUnbind(intent);}
    @Override public void onDestroy(){detach();super.onDestroy();}
}
