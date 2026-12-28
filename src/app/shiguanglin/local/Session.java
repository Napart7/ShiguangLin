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
    boolean watching,permitted,locked;
    // Only a foreground classification is retained. No usage history or observed app IDs.
    void observe(boolean exempt,long at){
        if(!watching || at>=deadline())return;
        permitted=exempt;
        if(exempt)away=-1;
        else if(away<0)away=at;
    }
    void screen(boolean sleep,long at){
        if(!watching || locked==sleep || at>=deadline())return;
        locked=sleep;
        away=sleep || permitted?-1:at;
    }
    long limit(){return (mode==UP?1440:minutes)*60000L;}
    long elapsed(long now){return Math.max(0,base+(paused?0:now-mark));}
    long left(long now){return Math.max(0,limit()-elapsed(now));}
    long due(){return paused?Long.MAX_VALUE:mark+limit()-base;}
    long deadline(){return away<0?due():Math.min(away+GRACE,due());}
    boolean failed(){return away>=0 && away+GRACE<due();}
    void resume(long now,long clock,int reboot){
        mark=now;wall=clock;boot=reboot;paused=false;away=-1;
    }
    void pause(long now){base=elapsed(now);paused=true;away=-1;}
    void restore(long now,long clock,int reboot){
        if(boot!=reboot || mark>now){
            if(!paused)base+=Math.max(0,clock-wall);
            wall=clock;mark=now;boot=reboot;away=-1;
            watching=false;permitted=false;locked=false;
        }
    }
    Entry record(long now,boolean ok){
        long t=Math.max(0,Math.min(limit(),elapsed(now)));
        return new Entry(start,(int)(t/1000),species,ok,tag,note);
    }
}
