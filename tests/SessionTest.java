package app.shiguanglin.local;

public final class SessionTest {
    static Session timer(){
        Session s=new Session();
        s.mode=Session.DOWN;s.minutes=25;s.start=100000000;
        s.resume(100,s.start,7);
        return s;
    }
    static void eq(long a,long b){
        if(a!=b)throw new AssertionError(a+" != "+b);
    }
    static void testPause(){
        Session s=timer();
        if(!s.strict())throw new AssertionError();
        s.pause(300);
        if(s.paused)throw new AssertionError();
        s.mode=Session.UP;
        s.pause(500);
        if(!s.strict() || s.paused)throw new AssertionError();
        s.mode=Session.BREAK;
        if(s.strict())throw new AssertionError();
        eq(s.left(100),1500000);
        s.pause(40200);
        eq(s.left(45000),1459900);
        eq(s.deadline(),Long.MAX_VALUE);
        s.restore(150000,s.start+150000,7);
        eq(s.elapsed(150000),40100);
        s.resume(153000,s.start+152900,7);
        eq(s.deadline(),1612900);
        eq(s.record(s.deadline()+222200,true).seconds,1500);
    }
    static void testBlocking(){
        for(int mode:new int[]{Session.DOWN,Session.UP}){
            Session s=timer();s.mode=mode;
            long due=s.deadline();
            if(!s.monitoring(1000))throw new AssertionError("active strict timer must monitor");
            if(s.monitoring(due))throw new AssertionError("deadline must take precedence");
            for(long now:new long[]{1000,11000,35000,due-1}){
                if(!s.blocks("other",true,now))throw new AssertionError("empty allowlist "+now);
                eq(s.deadline(),due);
            }
            s.allowed=java.util.Collections.singleton("reader");
            if(s.blocks("reader",true,45000) || s.blocks("settings",false,46000) ||
                s.blocks(null,true,47000))throw new AssertionError("exempt");
            if(!s.blocks("other",true,48000))throw new AssertionError("switch");
            if(s.blocks("other",true,due))throw new AssertionError("completed");
            eq(s.deadline(),due);
            eq(s.elapsed(51200),51100);
            s.paused=true;
            if(s.blocks("other",true,50000))throw new AssertionError("paused");
            s.paused=false;s.mode=Session.BREAK;
            if(s.blocks("other",true,50000))throw new AssertionError("rest");
            s.mode=mode;
            s.restore(50,s.start+51000,8);
            if(!s.monitoring(51))throw new AssertionError("restarted timer does not require page callbacks");
            Session snap=s.monitorSnapshot();
            eq(snap.deadline(),s.deadline());
            s.allowed=java.util.Collections.emptySet();
            if(snap.blocks("reader",true,51))throw new AssertionError("allowlist changed during a session");
        }
    }
    static void testReboot(){
        Session s=timer();
        s.restore(91000,s.start+1900000,7);
        eq(s.elapsed(91000),90900);
        s.restore(4000,s.start+320000,8);
        eq(s.elapsed(4000),320000);
        s.mode=Session.BREAK;
        s.pause(4200);s.restore(450,s.start+900000,9);
        eq(s.elapsed(450),320200);
        s.resume(700,s.start+911000,9);
        eq(s.elapsed(800),320300);
    }
    public static void main(String[] args){
        testPause();testBlocking();testReboot();
        Session s=timer();
        s.mode=Session.UP;
        eq(s.limit(),86400000);
        eq(s.record(60099,true).seconds,59);
        eq(s.record(60100,true).seconds,60);
        System.out.println("Timer checks passed");
    }
}
