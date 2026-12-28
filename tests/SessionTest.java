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
    static void testAway(){
        Session s=timer();s.strict=true;
        s.away=5300;
        eq(s.deadline(),15300);
        if(!s.failed())throw new AssertionError();
        s.away=s.due()-5000;
        eq(s.deadline(),s.due());
        if(s.failed())throw new AssertionError();
        s.away=-1;
        eq(s.deadline(),s.due());
    }
    static void testAllowedApps(){
        Session s=timer();s.strict=true;s.watching=true;s.away=1000;
        s.observe(true,3000);
        eq(s.deadline(),s.due());
        s.observe(true,25000);
        s.observe(false,26000);
        eq(s.deadline(),36000);
        // Moving among unlisted apps does not restart the grace period.
        s.observe(false,30000);
        eq(s.deadline(),36000);
        s.observe(true,35999);
        eq(s.deadline(),s.due());
        s.screen(true,40000);s.screen(false,62000);
        eq(s.deadline(),s.due());
        s.observe(false,64000);
        s.screen(true,65000);
        eq(s.deadline(),s.due());
        s.screen(false,80000);
        eq(s.deadline(),90000);
        s.observe(true,90000);
        eq(s.deadline(),90000);
        if(!s.failed())throw new AssertionError();
        Session normal=timer();
        normal.observe(false,1000);
        eq(normal.deadline(),normal.due());
        Session almostDone=timer();almostDone.watching=true;
        almostDone.observe(false,almostDone.due()-10000);
        if(almostDone.failed())throw new AssertionError();
    }
    static void testReboot(){
        Session s=timer();
        s.restore(91000,s.start+1900000,7);
        eq(s.elapsed(91000),90900);
        s.restore(4000,s.start+320000,8);
        eq(s.elapsed(4000),320000);
        s.pause(4200);s.restore(450,s.start+900000,9);
        eq(s.elapsed(450),320200);
        s.resume(700,s.start+911000,9);
        eq(s.elapsed(800),320300);
    }
    public static void main(String[] args){
        testPause();testAway();testAllowedApps();testReboot();
        Session s=timer();
        s.mode=Session.UP;
        eq(s.limit(),86400000);
        eq(s.record(60099,true).seconds,59);
        eq(s.record(60100,true).seconds,60);
        System.out.println("Timer checks passed");
    }
}
