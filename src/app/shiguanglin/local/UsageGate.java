package app.shiguanglin.local;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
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
    private static final long TRANSITION_MS=15000, SPLIT_RESUME_MS=250;
    private static final long EMPTY_GRACE_MS=1000, RECOVERY_MS=900000;
    private long missingSince,unresolvedAt;
    private boolean filteredQueryFailed;
    private long lastPoll,lastRecheck,lastDeepCheck,lastResume;
    private Screen current,allowedPane;
    private boolean ordinary;
    private Screen classified;
    private final Set<String> systemSurfaces=new HashSet<>();
    private final Set<String> protectedPages=new HashSet<>();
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
    private void protect(ResolveInfo info){
        if(info.activityInfo==null)return;
        String pkg=info.activityInfo.packageName;
        ApplicationInfo app=info.activityInfo.applicationInfo;
        if(app!=null && (app.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)
            systemSurfaces.add(pkg);
        // A regular app may also offer a home activity. Protect that entry point
        // without silently exempting every unrelated activity in the app.
        protectedPages.add(pkg+"/"+info.activityInfo.name);
        if(info.activityInfo.targetActivity!=null)
            protectedPages.add(pkg+"/"+info.activityInfo.targetActivity);
        protectedPages.add(pkg+"/");
    }
    private boolean ordinaryApp(Screen screen){
        String pkg=screen.pkg;
        PackageManager pm=context.getPackageManager();
        try{
            if(systemSurfaces.isEmpty()){
                Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                ResolveInfo launcher=pm.resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);
                if(launcher!=null && launcher.activityInfo!=null)systemSurfaces.add(launcher.activityInfo.packageName);
                for(ResolveInfo r:pm.queryIntentActivities(home,0))protect(r);
                for(ResolveInfo r:pm.queryIntentActivities(new Intent(Settings.ACTION_SETTINGS),0))protect(r);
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
            String page=screen.name==null?"":screen.name;
            if(page.startsWith("."))page=pkg+page;
            return !systemSurfaces.contains(pkg) && !protectedPages.contains(pkg+"/"+page)
                && pm.getLaunchIntentForPackage(pkg)!=null;
        }catch(RuntimeException unavailable){
            // A partial list must never be reused after a failed package lookup.
            systemSurfaces.clear();protectedPages.clear();return false;
        }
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
        if(paired && next.at-allowedPane.at<=SPLIT_RESUME_MS)return ordinaryApp(next);
        for(Screen prior:pauses){
            if(!prior.pkg.equals(next.pkg) || next.at-prior.at>SPLIT_RESUME_MS)continue;
            // An allowlisted settings or dialer activity is still a protected surface.
            if(paired || prior.at<=current.at)return ordinaryApp(next);
        }
        return false;
    }
    private boolean read(UsageEvents events,Session s,long from){
        // Rebuild a transition as a unit on every overlapping read. Once it
        // ages out, retain just the active pages, never a log of past apps.
        boolean received=false;
        ArrayDeque<Screen> pauses=new ArrayDeque<>();
        UsageEvents.Event e=new UsageEvents.Event();
        while(events.hasNextEvent()){
            if(!events.getNextEvent(e))break;
            int type=e.getEventType();
            if(e.getPackageName()==null || (type!=UsageEvents.Event.ACTIVITY_RESUMED &&
                    type!=UsageEvents.Event.ACTIVITY_PAUSED && type!=UsageEvents.Event.ACTIVITY_STOPPED))continue;
            if(!received && from<=lastResume){current=allowedPane=null;lastResume=0;}
            received=true;
            long at=e.getTimeStamp();
            while(!pauses.isEmpty() && at-pauses.peek().at>TRANSITION_MS)pauses.remove();
            switch(type){
                case UsageEvents.Event.ACTIVITY_RESUMED:
                    Screen next=new Screen(e);
                    if(layoutResume(next,pauses,s)){
                        // Keep the other pane's resume as the replay anchor.
                        // Rotating or recreating the allowed side cannot dismiss it.
                        allowedPane=next;
                    }else{
                        current=next;allowedPane=null;lastResume=at;unresolvedAt=0;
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
        return received;
    }
    private void dismiss(UsageEvents.Event e){
        if(current!=null && current.matches(e)){
            unresolvedAt=e.getTimeStamp();current=allowedPane=null;
        }
    }
    void reset(){
        current=allowedPane=classified=null;lastPoll=lastRecheck=lastDeepCheck=lastResume=0;
        missingSince=unresolvedAt=0;ordinary=false;systemSurfaces.clear();protectedPages.clear();
    }
    // API 35+ can filter in the system process. On older builds, or when a
    // vendor rejects the filtered query, use the original public API.
    private static final class ActivityQuery {
        static UsageEvents get(UsageStatsManager manager,long from,long end){
            return manager.queryEvents(new android.app.usage.UsageEventsQuery.Builder(from,end)
                .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED).build());
        }
    }
    private UsageEvents query(long from,long end,boolean verifyEmpty){
        UsageStatsManager manager=context.getSystemService(UsageStatsManager.class);
        if(manager==null)return null;
        if(Build.VERSION.SDK_INT>=35 && !filteredQueryFailed){
            try{
                UsageEvents filtered=ActivityQuery.get(manager,from,end);
                if(filtered!=null && (filtered.hasNextEvent() || !verifyEmpty))return filtered;
            }
            catch(SecurityException denied){throw denied;}
            catch(RuntimeException unsupported){filteredQueryFailed=true;}
        }
        return manager.queryEvents(from,end);
    }
    boolean poll(Session s,long wall){
        if(asleep()){reset();return false;}
        return pollAwake(s,wall);
    }
    boolean pollAwake(Session s,long wall){
        if(!s.watching || !s.strict() || s.paused || Grove.now()>=s.deadline() || !ready(context)){
            reset();return false;
        }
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
        // A pause without a successor is a gap, not an app identity. Revisit
        // that specific transition on the slow pass if delivery was delayed.
        if(deep && unresolvedAt>0 && wall-unresolvedAt<=RECOVERY_MS)
            from=Math.min(from,unresolvedAt-TRANSITION_MS);
        // Include the pause preceding the newest resume on partial replays.
        // Never shorten an unread polling gap, even after a long suspension.
        if(from<=lastResume+TRANSITION_MS)from=Math.min(from,lastResume-TRANSITION_MS);
        from=Math.max(start,from);
        try{
            UsageEvents events=query(from,wall+1,recheck || from<=lastResume);
            // An empty incremental query is normal. An empty replay that ought
            // to contain our anchor is not. Retry without moving the cursor.
            boolean replay=from<=lastResume;
            if(events==null || (!read(events,s,from) && replay)){
                if(missingSince==0)missingSince=wall;
                if(wall-missingSince>=EMPTY_GRACE_MS || wall-lastPoll>OVERLAP_MS){
                    reset();return false;
                }
                return s.blocks(current==null?null:current.pkg,ordinary,Grove.now());
            }
            missingSince=0;
            lastPoll=wall;
            if(recheck)lastRecheck=wall;
            if(deep)lastDeepCheck=wall;
        }catch(SecurityException|IllegalArgumentException|IllegalStateException unavailable){
            reset();return false;
        }
        String next=current==null?null:current.pkg;
        if(current==null || classified==null || !classified.pkg.equals(next) ||
                !java.util.Objects.equals(classified.name,current.name) || (recheck && !ordinary)){
            classified=current;
            ordinary=next!=null && !context.getPackageName().equals(next) &&
                !s.allowed.contains(next) && ordinaryApp(current);
        }
        return s.blocks(next,ordinary,Grove.now());
    }
}
