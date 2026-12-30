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

/** Only observe app changes during a user-started strict timer in the background. */
final class UsageGate {
    private final Context context;
    private static final long OVERLAP_MS=1500, RECHECK_MS=3000, HISTORY_MS=60000;
    private long lastPoll,lastRecheck,lastResume;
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
    void reset(){
        foreground=null;lastPoll=lastRecheck=lastResume=0;ordinary=false;systemSurfaces.clear();
    }
    boolean poll(Session s){return poll(s,System.currentTimeMillis());}
    boolean poll(Session s,long wall){
        if(asleep())return false;
        if(!ready(context)){reset();return false;}
        if(wall<lastPoll)reset();
        // Keep the fast path short. Periodically recheck late events even when
        // nothing appears to change, including while an allowed app is open.
        boolean recheck=lastPoll==0 || wall-lastRecheck>=RECHECK_MS;
        long from=lastPoll==0?s.start:lastPoll-OVERLAP_MS;
        if(recheck)from=Math.min(from,wall-HISTORY_MS);
        // A service restart has no cursor. A suspended service must cover the
        // entire gap since its last successful read, however long that was.
        from=Math.max(s.start,Math.max(lastResume,from));
        if(from>wall)return false;
        String next=foreground;
        try{
            UsageEvents events=context.getSystemService(UsageStatsManager.class)
                .queryEvents(from,wall+1);
            if(events==null){reset();return false;}
            UsageEvents.Event e=new UsageEvents.Event();
            while(events.hasNextEvent()){
                events.getNextEvent(e);
                String pkg=e.getPackageName();
                if(pkg==null)continue;
                if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND){
                    // Replay ties in order. A late pause of the previous app must
                    // not exclude a delayed resume that occurred just before it.
                    next=pkg;lastResume=e.getTimeStamp();
                }else if(e.getEventType()==UsageEvents.Event.MOVE_TO_BACKGROUND && pkg.equals(next))next=null;
            }
            lastPoll=wall;
            if(recheck)lastRecheck=wall;
        }catch(SecurityException|IllegalArgumentException denied){reset();return false;}
        if(!java.util.Objects.equals(foreground,next) || (recheck && !ordinary)){
            foreground=next;
            ordinary=next!=null && !context.getPackageName().equals(next) &&
                !s.allowed.contains(next) && ordinaryApp(next);
        }
        return s.blocks(foreground,ordinary,Grove.now());
    }
}
