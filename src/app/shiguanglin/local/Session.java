package app.shiguanglin.local;
import java.util.Collections;
import java.util.Set;
/** One timer. Use elapsed realtime (including sleep) on the same boot. */
final class Session {
    static final int DOWN=1, UP=2, BREAK=3;
    static final long GRACE=10_000;
    long start,base,mark,wall,away=-1;
    int boot,mode,minutes,species;
    String note="",tag="";
    boolean strict,paused;
    Set<String> allowed=Collections.emptySet();
    boolean watching,permitted,locked,supervise;
    // A window requires a fresh foreground app observation, never just an elapsed timer.
    boolean outsideApp;
    private long returnBy=-1;
    boolean showReminder(long now){
        return strict && supervise && watching && outsideApp && !permitted && !locked &&
            !paused && mode!=BREAK && away>=0 && now<deadline();
    }
    // Honor a timely button tap while Android brings Main to the front. One hand-off
    // per departure, bounded to 1 s, cannot extend the actual focus duration.
    void requestingReturn(long at){
        if(showReminder(at) && returnBy<away)returnBy=at+1000;
    }
    void resetDeparture(){
        away=-1;returnBy=-1;outsideApp=false;
    }
    // Only a foreground classification is persisted, never observed app identifiers.
    void observe(boolean exempt,long at){
        if(!watching || at>=deadline())return;
        permitted=exempt;
        if(exempt)resetDeparture();
        else if(away<0){away=at;returnBy=-1;}
    }
    void screen(boolean sleep,long at){
        if(!watching || locked==sleep || at>=deadline())return;
        locked=sleep;
        resetDeparture();
        if(!sleep && !permitted)away=at;
    }
    long limit(){return (mode==UP?1440:minutes)*60000L;}
    long elapsed(long now){return Math.max(0,base+(paused?0:now-mark));}
    long left(long now){return Math.max(0,limit()-elapsed(now));}
    long due(){return paused?Long.MAX_VALUE:mark+limit()-base;}
    private long graceEnd(){return Math.max(away+GRACE,returnBy);}
    long deadline(){return away<0?due():Math.min(graceEnd(),due());}
    boolean failed(){return away>=0 && graceEnd()<due();}
    void resume(long now,long clock,int reboot){
        mark=now;wall=clock;boot=reboot;paused=false;resetDeparture();
    }
    void pause(long now){base=elapsed(now);paused=true;resetDeparture();}
    void restore(long now,long clock,int reboot){
        if(boot!=reboot || mark>now){
            if(!paused)base+=Math.max(0,clock-wall);
            wall=clock;mark=now;boot=reboot;resetDeparture();
            watching=false;permitted=false;locked=false;outsideApp=false;
        }
    }
    Entry record(long now,boolean ok){
        long t=Math.max(0,Math.min(limit(),elapsed(now)));
        return new Entry(start,(int)(t/1000),species,ok,tag,note);
    }
}
