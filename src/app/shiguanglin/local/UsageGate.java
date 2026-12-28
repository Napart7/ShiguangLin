package app.shiguanglin.local;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.PowerManager;
import android.os.Process;

/** Used only while an opted-in strict session is away from Main. */
final class UsageGate {
    private final Context context;
    private long cursor;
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
    void enter(Session s,long now){
        s.watching=!s.allowed.isEmpty();
        s.locked=asleep();
        s.permitted=false;
        s.away=s.locked?-1:now;
        cursor=0;
        if(s.watching)poll(s,now);
    }
    void poll(Session s,long now){
        if(!s.watching)return;
        long wall=System.currentTimeMillis();
        boolean sleep=asleep();
        if(s.locked!=sleep){
            s.screen(sleep,now);
            cursor=0;
        }
        if(sleep)return;
        if(!granted(context)){
            // Revocation reverts to the same grace period as a strict session without a list.
            s.observe(false,now);
            return;
        }
        // onStop can arrive after the next app has resumed. Include the hand-off.
        // Keep a short overlapping window for events reported late by Android.
        long first=Math.max(s.start,wall-4000);
        if(cursor==0 || cursor>wall+1000)cursor=first;
        long from=Math.max(first,Math.min(cursor,wall-1500));
        try{
            UsageEvents events=context.getSystemService(UsageStatsManager.class).queryEvents(from,wall+1);
            if(events==null)return;
            UsageEvents.Event e=new UsageEvents.Event();
            boolean found=false;
            while(events.hasNextEvent()){
                events.getNextEvent(e);
                // MOVE_TO_FOREGROUND is ACTIVITY_RESUMED from API 29 onward.
                if(e.getEventType()!=UsageEvents.Event.MOVE_TO_FOREGROUND)continue;
                String pkg=e.getPackageName();
                if(pkg==null || context.getPackageName().equals(pkg) || e.getTimeStamp()<cursor)continue;
                long at=Math.min(now,now+(e.getTimeStamp()-wall));
                s.observe(s.allowed.contains(pkg),at);
                cursor=e.getTimeStamp();
                found=true;
            }
            if(found)cursor++;
        }catch(SecurityException denied){s.observe(false,now);}
    }
}
