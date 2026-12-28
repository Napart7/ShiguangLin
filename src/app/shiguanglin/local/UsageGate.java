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
import java.util.HashSet;
import java.util.Set;

/** Used only while an opted-in strict session is away from Main. */
final class UsageGate {
    private final Context context;
    private long cursor,lastPoll;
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
                systemSurfaces.add("com.android.phone");
                systemSurfaces.add("com.android.server.telecom");
                TelecomManager calls=context.getSystemService(TelecomManager.class);
                if(calls!=null)systemSurfaces.add(calls.getDefaultDialerPackage());
            }
            return !systemSurfaces.contains(pkg) && pm.getLaunchIntentForPackage(pkg)!=null;
        }catch(RuntimeException unavailable){return false;}
    }
    void reset(){
        foreground=null;cursor=0;lastPoll=0;systemSurfaces.clear();
    }
    void enter(Session s,long now){
        reset();
        s.watching=s.supervise || !s.allowed.isEmpty();
        s.resetDeparture();
        s.locked=asleep();
        s.permitted=false;
        s.away=s.locked?-1:now;
        if(s.watching)poll(s,now);
    }
    void poll(Session s,long now){
        if(!s.watching)return;
        long wall=System.currentTimeMillis();
        boolean sleep=asleep();
        if(s.locked!=sleep){
            s.screen(sleep,now);
            reset();
        }
        if(sleep)return;
        if(!granted(context)){
            // Revocation reverts to the same grace period as a strict session without a list.
            s.supervise=false;s.outsideApp=false;s.observe(false,now);
            return;
        }
        if(s.supervise && !Settings.canDrawOverlays(context)){
            s.supervise=false;s.outsideApp=false;
        }
        if(!s.supervise && s.allowed.isEmpty()){
            s.watching=false;reset();return;
        }
        // Initial look-back may include a previous app switch. Only classify the
        // last active package in that snapshot. Later polls replay new events in order.
        boolean initial=lastPoll==0 || lastPoll>wall+1000;
        long from=Math.max(s.start,initial?wall-4000:Math.max(lastPoll-1500,wall-15000));
        if(initial){cursor=from;foreground=null;s.outsideApp=false;}
        try{
            UsageEvents events=context.getSystemService(UsageStatsManager.class).queryEvents(from,wall+1);
            if(events==null){s.outsideApp=false;return;}
            UsageEvents.Event e=new UsageEvents.Event();
            boolean found=false;
            while(events.hasNextEvent()){
                events.getNextEvent(e);
                String pkg=e.getPackageName();
                if(pkg==null || e.getTimeStamp()<cursor)continue;
                // MOVE_TO_FOREGROUND is ACTIVITY_RESUMED from API 29 onward.
                if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND){
                    s.outsideApp=false;
                    foreground=pkg;
                    if(!initial)classify(s,Math.min(now,now+(e.getTimeStamp()-wall)));
                }else if(e.getEventType()==UsageEvents.Event.MOVE_TO_BACKGROUND && pkg.equals(foreground)){
                    foreground=null;s.outsideApp=false;
                }else continue;
                cursor=e.getTimeStamp();
                found=true;
            }
            if(initial)classify(s,now);
            lastPoll=wall;
            if(found)cursor++;
        }catch(SecurityException denied){s.supervise=false;s.outsideApp=false;s.observe(false,now);}
    }
    private void classify(Session s,long at){
        if(foreground==null || context.getPackageName().equals(foreground))return;
        boolean allowed=s.allowed.contains(foreground);
        s.observe(allowed,at);
        s.outsideApp=s.supervise && !allowed && ordinaryApp(foreground);
    }
}
