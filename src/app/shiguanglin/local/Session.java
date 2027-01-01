package app.shiguanglin.local;
import java.util.Collections;
import java.util.Set;
/** One timer. Use elapsed realtime (including sleep) on the same boot. */
final class Session {
    static final int DOWN=1, UP=2, BREAK=3;
    long start,base,mark,wall;
    int boot,mode,minutes,species;
    String note="",tag="";
    boolean paused;
    boolean strict(){return mode==DOWN || mode==UP;}
    Set<String> allowed=Collections.emptySet();
    boolean monitoring(long now){return strict() && !paused && now<deadline();}
    boolean blocks(String pkg,boolean ordinary,long now){
        return monitoring(now) && ordinary && pkg!=null && !allowed.contains(pkg);
    }
    // The reader runs on a separate looper. It never observes editable notes,
    // the Activity, or mutations to the next timer.
    Session monitorSnapshot(){
        Session copy=new Session();
        copy.mode=mode;copy.minutes=minutes;copy.start=start;copy.mark=mark;
        copy.wall=wall;copy.base=base;copy.paused=paused;
        copy.allowed=Collections.unmodifiableSet(new java.util.HashSet<>(allowed));
        return copy;
    }
    long limit(){return (mode==UP?1440:minutes)*60000L;}
    long elapsed(long now){return Math.max(0,base+(paused?0:now-mark));}
    long left(long now){return Math.max(0,limit()-elapsed(now));}
    long deadline(){return paused?Long.MAX_VALUE:mark+limit()-base;}
    void resume(long now,long clock,int reboot){
        mark=now;wall=clock;boot=reboot;paused=false;
    }
    void pause(long now){
        if(strict())return;
        base=elapsed(now);paused=true;
    }
    void restore(long now,long clock,int reboot){
        if(boot!=reboot || mark>now){
            if(!paused)base+=Math.max(0,clock-wall);
            wall=clock;mark=now;boot=reboot;
        }
    }
    Entry record(long now,boolean ok){
        long t=Math.max(0,Math.min(limit(),elapsed(now)));
        return new Entry(start,(int)(t/1000),species,ok,tag,note);
    }
}
