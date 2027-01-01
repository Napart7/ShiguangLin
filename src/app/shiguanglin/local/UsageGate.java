package app.shiguanglin.local;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Objects;
import static android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED;
import static android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED;
import static android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED;

/** Single-reader state for one user-started strict timer. */
final class UsageGate {
    private final Context context;
    private final FocusApps apps;
    private static final long OVERLAP_MS=1500, RECHECK_MS=2000, HISTORY_MS=60000;
    private static final long DEEP_RECHECK_MS=9000, DEEP_HISTORY_MS=300000;
    private static final long TRANSITION_MS=15000, SPLIT_RESUME_MS=250, SWITCH_MS=650;
    private static final long EMPTY_GRACE_MS=1000, RECOVERY_MS=900000;
    private long missingSince,unresolvedAt,returnedAt,protectedAt;
    private long departedAt,releasedAt,barrierAt;
    private String protectedOwner;
    private boolean filteredQueryFailed;
    int windowEvents,usageChanges;
    private long reportedAt;
    private long lastPoll,lastRecheck,lastDeepCheck,lastResume;
    private Screen current,allowedPane,classified,window,outgoing,releasedTarget;
    private boolean ordinary;
    boolean unavailable,windowMatch,limitedVisibility;

    UsageGate(Context context){this.context=context;apps=new FocusApps(context);}
    static boolean granted(Context c){
        try{
            AppOpsManager ops=c.getSystemService(AppOpsManager.class);
            return ops!=null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
        }catch(RuntimeException denied){return false;}
    }
    static boolean ready(Context c){
        try{return granted(c) && Settings.canDrawOverlays(c);}
        catch(RuntimeException denied){return false;}
    }
    static boolean locked(Context c){
        try{
            return !c.getSystemService(PowerManager.class).isInteractive()
                || c.getSystemService(KeyguardManager.class).isKeyguardLocked();
        }catch(RuntimeException unavailable){return true;}
    }
    private static final class Screen {
        final String pkg,name;
        final long at;
        final int type;
        Screen(String pkg,String name,long at,int type){
            this.pkg=pkg;this.name=name==null?null:FocusApps.page(pkg,name);this.at=at;this.type=type;
        }
        boolean matches(Screen other){
            return pkg.equals(other.pkg) && (name==null || other.name==null || name.equals(other.name));
        }
    }
    // A snapshot lives for one query only. On API 35+ compare both public
    // query forms periodically, even when filtered results are nonempty.
    private static final class Batch {
        final ArrayList<Screen> events=new ArrayList<>();
        long lastStart,lastChange;
        Batch(UsageEvents data){
            UsageEvents.Event e=new UsageEvents.Event();
            while(data.hasNextEvent() && data.getNextEvent(e)){
                int type=e.getEventType();
                if(e.getPackageName()==null || (type!=ACTIVITY_RESUMED &&
                        type!=ACTIVITY_PAUSED && type!=ACTIVITY_STOPPED))continue;
                long at=e.getTimeStamp();
                if(type==ACTIVITY_RESUMED)lastStart=Math.max(at,lastStart);
                lastChange=Math.max(at,lastChange);
                events.add(new Screen(e.getPackageName(),e.getClassName(),at,type));
            }
        }
        boolean fresherThan(Batch other){
            return lastStart>other.lastStart || (lastStart==other.lastStart &&
                (lastChange>other.lastChange || (lastChange==other.lastChange && events.size()>other.events.size())));
        }
    }
    private static final class ActivityQuery {
        static UsageEvents get(UsageStatsManager manager,long from,long end){
            return manager.queryEvents(new android.app.usage.UsageEventsQuery.Builder(from,end)
                .setEventTypes(ACTIVITY_RESUMED,ACTIVITY_PAUSED,ACTIVITY_STOPPED).build());
        }
    }
    // The slow binder call owns only this request. Even when a vendor service
    // stalls, no reader thread holds or mutates the live decision state.
    static final class Read {
        final long start,from,wall,lastResume;
        final boolean recheck,deep;
        final long began=Grove.now();
        private boolean filteredQueryFailed,denied;
        private Batch batch;
        Read(long start,long from,long wall,long lastResume,boolean recheck,boolean deep,boolean legacy){
            this.start=start;this.from=from;this.wall=wall;this.lastResume=lastResume;
            this.recheck=recheck;this.deep=deep;this.filteredQueryFailed=legacy;
        }
        void load(Context context){
            try{batch=query(context.getSystemService(UsageStatsManager.class),from,wall+1,recheck);}
            catch(SecurityException unavailable){denied=true;}
            catch(RuntimeException unavailable){batch=null;}
        }
        private Batch query(UsageStatsManager manager,long from,long end,boolean crossCheck){
            if(manager==null)return null;
            Batch first=null;
            if(Build.VERSION.SDK_INT>=35 && (!filteredQueryFailed || crossCheck)){
                try{
                    UsageEvents events=ActivityQuery.get(manager,from,end);
                    if(events!=null)first=new Batch(events);
                    // During a handoff the filtered feed may end at the
                    // outgoing pause or repeat the previous resume. Check
                    // the second public API now, without waiting for history.
                    if(first!=null && !crossCheck && end-lastResume>SWITCH_MS &&
                            end-first.lastChange>SWITCH_MS &&
                            (from>lastResume || first.lastStart>=lastResume))return first;
                }catch(SecurityException denied){throw denied;}
                catch(RuntimeException unsupported){filteredQueryFailed=true;}
            }
            try{
                UsageEvents raw=manager.queryEvents(from,end);
                if(raw==null)return first;
                Batch legacy=new Batch(raw);
                if(first==null)return legacy;
                if(legacy.fresherThan(first)){
                    // Prefer the complete source on small reads. Continue to
                    // compare both sources on every longer cross-check.
                    filteredQueryFailed=true;return legacy;
                }
                if(first.fresherThan(legacy))filteredQueryFailed=false;
            }catch(SecurityException denied){throw denied;}
            catch(RuntimeException unavailable){if(first==null)throw unavailable;}
            return first;
        }
    }

    // Two panes can resume in either order during a split-screen layout.
    private boolean layoutResume(Screen next,ArrayDeque<Screen> pauses,Session s){
        if(current==null || s.allowed.contains(current.pkg) || !s.allowed.contains(next.pkg)
                || context.getPackageName().equals(next.pkg))return false;
        boolean paired=allowedPane!=null && allowedPane.pkg.equals(next.pkg);
        if(paired && next.at-allowedPane.at<=SPLIT_RESUME_MS)return apps.ordinary(next.pkg,next.name);
        for(Screen prior:pauses){
            if(!prior.pkg.equals(next.pkg) || next.at-prior.at>SPLIT_RESUME_MS)continue;
            if(paired || prior.at<=current.at)return apps.ordinary(next.pkg,next.name);
        }
        return false;
    }
    private void read(Batch batch,Session s,long from,boolean partial){
        if(!partial && from<=lastResume){current=allowedPane=outgoing=null;lastResume=0;}
        // A rapid task switch may report the outgoing reader after the
        // incoming app. Keep at most one alternative, local to this replay.
        Screen displaced=null;
        ArrayDeque<Screen> pauses=new ArrayDeque<>();
        for(Screen e:batch.events){
            while(!pauses.isEmpty() && e.at-pauses.peek().at>TRANSITION_MS)pauses.remove();
            switch(e.type){
                case ACTIVITY_RESUMED:
                    if(partial)break;
                    // A window cue can be slightly earlier than a reordered
                    // reader resume. Never carry it across an intervening app.
                    if(window!=null && window.at<e.at && !window.pkg.equals(e.pkg)
                            && (!s.allowed.contains(e.pkg) || e.at-window.at>SPLIT_RESUME_MS ||
                                !apps.ordinary(e.pkg,e.name)))forgetWindow();
                    if(layoutResume(e,pauses,s))allowedPane=e;
                    else{
                        displaced=current!=null && !s.allowed.contains(current.pkg) &&
                            s.allowed.contains(e.pkg) && e.at-current.at<=SPLIT_RESUME_MS?current:null;
                        outgoing=pauses.peekLast();
                        if(outgoing!=null && (e.at-outgoing.at>SPLIT_RESUME_MS ||
                                outgoing.pkg.equals(e.pkg)))outgoing=null;
                        current=e;allowedPane=null;lastResume=e.at;unresolvedAt=0;
                    }
                    break;
                case ACTIVITY_PAUSED:
                    if(displaced!=null && displaced.matches(e))displaced=null;
                    pauses.add(e);dismiss(e,s,displaced);
                    break;
                case ACTIVITY_STOPPED:
                    // The public API has no instance ID. Match an old page's
                    // stop with its pause before dismissing a reopened copy.
                    Screen paired=null;
                    for(Screen prior:pauses)if(prior.matches(e)){paired=prior;break;}
                    if(paired!=null){
                        pauses.remove(paired);
                        if(current!=null && current.at>=paired.at)endWindow(e,s,true);
                        // If the incoming resume was lost, a late animation
                        // from the last paused page ends with its matching stop.
                        else if(current==null && unresolvedAt==paired.at && window!=null &&
                                window.matches(e) && window.at>=paired.at && window.at<=e.at &&
                                window.at-paired.at<=OVERLAP_MS)forgetWindow();
                    }else{
                        if(displaced!=null && displaced.matches(e))displaced=null;
                        dismiss(e,s,displaced);
                    }
                    break;
            }
        }
    }
    private boolean shortAllowed(Screen cue,Screen end,Session s){
        return end.at-cue.at<=OVERLAP_MS && s.allowed.contains(cue.pkg) && apps.ordinary(cue.pkg,cue.name);
    }
    private void dismiss(Screen e,Session s,Screen displaced){
        if(current!=null && e.at>=current.at && current.matches(e)){
            if(shortAllowed(current,e,s)){
                if(current.at>releasedAt){releasedAt=current.at;releasedTarget=null;}
                current=displaced;
            }else current=null;
            unresolvedAt=current==null?e.at:0;allowedPane=null;
        }
        endWindow(e,s,false);
    }
    private void endWindow(Screen e,Session s,boolean paired){
        if(window==null || e.at<window.at || !window.matches(e))return;
        // A paired stop closes the activity whose pause preceded this resume,
        // even if its startup animation outlasted the quick-switch interval.
        // Without a matching pause only trust a short, overlapping transition.
        if(current!=null && !current.pkg.equals(window.pkg) && current.at<=window.at &&
                (paired || (window.at-current.at<=OVERLAP_MS && e.at-window.at<=OVERLAP_MS))){
            retireOutgoing(s);
        }else if(!paired)forgetWindow();
    }
    // Android can announce the outgoing splash window after the incoming
    // activity has resumed. Use the matching pause/stop in either direction.
    private boolean oldWindow(Screen cue){
        return current!=null && outgoing!=null && outgoing.matches(cue) &&
            !current.pkg.equals(cue.pkg) && cue.at>=current.at && cue.at-current.at<=SWITCH_MS;
    }
    private void retireOutgoing(Session s){
        if(window.at>=releasedAt && s.allowed.contains(window.pkg) && apps.ordinary(window.pkg,window.name)){
            releasedAt=window.at;releasedTarget=current;
        }
        forgetWindow();
    }
    private boolean released(Screen target){
        long at=target.at;
        // A slow animation can release only the particular resume observed
        // under it, never an arbitrary older app or a different window cue.
        boolean sameResume=target==current && releasedTarget!=null && releasedTarget.at==at &&
            releasedTarget.matches(target);
        return at>=barrierAt && releasedAt>=protectedAt && releasedAt>=lastResume && at<=releasedAt &&
            (sameResume || releasedAt-at<=SWITCH_MS);
    }
    private void clearUsage(){
        // An equal-time window can become usable only after the batch itself
        // confirms the allowed activity left. A missing query is not a close.
        if(window!=null && window.at<=lastResume && !windowMatch)forgetWindow();
        current=allowedPane=classified=outgoing=null;lastPoll=lastRecheck=lastDeepCheck=lastResume=0;
        missingSince=unresolvedAt=0;ordinary=false;
    }
    void reset(){
        clearUsage();forgetWindow();unavailable=false;departedAt=releasedAt=0;releasedTarget=null;
    }
    void returned(long wall){
        reset();protectedOwner=null;returnedAt=protectedAt=barrierAt=reportedAt=wall;apps.invalidateRoles();
    }
    void environmentChanged(){
        reset();apps.invalidateRoles();
    }
    // A departure is a diagnostic hint. A lost or a late callback must never
    // arm, disarm or reset the supervision loop.
    void departed(long wall){
        if(wall>returnedAt && departedAt==0)departedAt=wall;
    }
    void forgetWindow(){window=null;windowMatch=false;}
    // Optional, user-authorized activity transition. Never accept content,
    // a notification, a dialog or the reminder's own window as a new app.
    boolean window(String pkg,String name,long wall){
        if(wall<=returnedAt || wall<protectedAt || wall<lastResume ||
                (window!=null && wall<window.at) || context.getPackageName().equals(pkg))return false;
        if(!apps.activity(pkg,name))return false;
        Screen cue=new Screen(pkg,name,wall,ACTIVITY_RESUMED);
        if(oldWindow(cue))return false;
        window=cue;windowMatch=false;windowEvents++;
        return true;
    }
    boolean poll(Session s,long wall){
        if(locked(context) || !ready(context)){reset();return false;}
        Read read=prepare(s,wall);
        if(read==null)return false;
        read.load(context);
        return complete(s,read);
    }
    Read prepare(Session s,long wall){
        long now=Grove.now();
        if(!s.monitoring(now)){reset();return null;}
        if(wall<lastPoll || wall<returnedAt || wall<protectedAt)returned(0);
        apps.prepare(returnedAt!=0 && lastPoll==0);limitedVisibility=apps.limited;
        // Rebase only the event cursor after a wall-clock adjustment.
        long start=s.start;
        if(wall<start || wall-s.wall<now-s.mark-1000)start=Math.max(0,wall-s.elapsed(now));
        // UsageStats has millisecond precision and an inclusive lower bound.
        // A confirmed return wins a tie with an older pending transition.
        start=Math.max(start,returnedAt+1);
        if(wall<start)return null;
        boolean deep=lastPoll==0 || wall-lastDeepCheck>=DEEP_RECHECK_MS;
        boolean recheck=deep || wall-lastRecheck>=RECHECK_MS;
        long from=lastPoll==0?start:lastPoll-OVERLAP_MS;
        if(recheck)from=Math.min(from,wall-(deep?DEEP_HISTORY_MS:HISTORY_MS));
        if(deep && unresolvedAt>0 && wall-unresolvedAt<=RECOVERY_MS)
            from=Math.min(from,unresolvedAt-TRANSITION_MS);
        if(lastResume>0 && from<=lastResume+TRANSITION_MS)from=Math.min(from,lastResume-TRANSITION_MS);
        from=Math.max(start,from);
        return new Read(start,from,wall,lastResume,recheck,deep,filteredQueryFailed);
    }
    boolean complete(Session s,Read r){
        long from=r.from,wall=r.wall;
        Batch batch=r.batch;
        if(r.denied){reset();unavailable=true;return false;}
        unavailable=false;
        filteredQueryFailed=r.filteredQueryFailed;
        boolean replay=from<=lastResume;
        if(batch==null || (replay && batch.lastStart<lastResume)){
            // Keep a known newer resume. An incomplete replay may still pair
            // a stopped old instance with its own pause, or retire the new one.
            if(batch!=null)read(batch,s,from,true);
            if(missingSince==0)missingSince=wall;
            if(wall-missingSince>=EMPTY_GRACE_MS || wall-lastPoll>OVERLAP_MS){
                clearUsage();unavailable=true;
            }
        }else{
            if(!batch.events.isEmpty())read(batch,s,from,false);
            // Count newly observed resumes once, not repetitions in the
            // overlapping read windows. Only a count reaches the UI.
            if(lastResume>reportedAt){
                reportedAt=lastResume;
                if(current!=null && !context.getPackageName().equals(current.pkg))usageChanges++;
            }
            missingSince=0;lastPoll=wall;
            if(r.recheck)lastRecheck=wall;
            if(r.deep)lastDeepCheck=wall;
        }
        return decide(s,r.start,wall,r.recheck,batch!=null && batch.lastStart>=lastResume);
    }
    boolean fromWindow(Session s,long wall){
        return decide(s,returnedAt+1,wall,false,false);
    }
    boolean needsWindowConfirmation(boolean pending){
        // When a reader has already been observed, a fresh departure from a
        // settled page stays fast even if the next query is still in flight.
        return windowMatch && current==null && (pending || reportedAt<=returnedAt ||
            window.at-protectedAt<=SPLIT_RESUME_MS);
    }
    boolean windowOnly(Session s,long wall){
        // Never attach from a stale usage snapshot when the provider is slow.
        // Keep any independent, validated window cue and rebase the cursor.
        clearUsage();
        return fromWindow(s,wall);
    }
    private boolean decide(Session s,long start,long wall,boolean recheck,boolean replayed){
        boolean wasMatched=windowMatch;
        windowMatch=false;
        Screen candidate=current;
        if(window!=null){
            // Confirmed newer activity events supersede the optional signal.
            // Preserve a known adjacent blocked pane during multi-resume.
            if(oldWindow(window))retireOutgoing(s);
            else if(window.at<start || window.at<lastResume-SPLIT_RESUME_MS ||
                    (allowedPane!=null && allowedPane.pkg.equals(window.pkg) &&
                        apps.ordinary(window.pkg,window.name))){
                forgetWindow();
            }else if(window.at>lastResume || ((wasMatched || replayed) && current==null && released(window))){
                windowMatch=current==null || !window.pkg.equals(current.pkg);
                candidate=window;
            }
        }
        String next=candidate==null?null:candidate.pkg;
        if(candidate==null || classified==null || !classified.pkg.equals(next) ||
                !Objects.equals(classified.name,candidate.name) || (recheck && !ordinary)){
            classified=candidate;
            ordinary=next!=null && !s.allowed.contains(next) && apps.ordinary(next,candidate.name);
        }
        limitedVisibility=apps.limited;
        if(candidate==null && unresolvedAt>0 && wall-unresolvedAt>=3000)unavailable=true;
        if(departedAt!=0){
            if(candidate!=null && candidate.at>=departedAt-1000 && !context.getPackageName().equals(next))
                departedAt=0;
            else if(wall-departedAt>=3000)unavailable=true;
        }
        boolean blocked=s.blocks(next,ordinary,Grove.now());
        if(candidate!=null && !blocked && candidate.at>=protectedAt){
            // Only this allowed app's own confirmed exit may resolve an
            // out-of-order handoff. Earlier safe screens remain protected.
            if(!next.equals(protectedOwner))barrierAt=Math.max(barrierAt,protectedAt);
            protectedOwner=next;protectedAt=candidate.at;
            if(!s.allowed.contains(next) || (candidate==window && !apps.ordinary(next,candidate.name)))
                barrierAt=protectedAt;
        }
        // If a late replay establishes a real adjacent pane, use that
        // pair's last resume. No older split can outrank a newer safe window.
        return blocked && (candidate.at>=protectedAt || released(candidate) || (candidate==current &&
            allowedPane!=null && allowedPane.at>=protectedAt));
    }
}
