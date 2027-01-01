package app.shiguanglin.local;

import org.junit.Test;
import static org.junit.Assert.*;

public class FocusHealthTest {
    @Test public void countsOutagesRatherThanEveryPoll(){
        FocusHealth h=new FocusHealth(false);
        for(int i=0;i<40;i++)h.response(FocusHealth.Status.UNAVAILABLE,220*i);
        assertEquals(1,h.queryErrors);
        h.response(FocusHealth.Status.RUNNING,9000);
        h.response(FocusHealth.Status.UNAVAILABLE,9400);
        assertEquals(2,h.queryErrors);
    }
    @Test public void rejectionBacksOffAndStillCountsASingleVisit(){
        FocusHealth h=new FocusHealth(false);
        h.sample(100,true);assertTrue(h.canAttach(100));h.windowRejected(100);
        for(int i=1;i<7;i++){h.sample(100+i*220,true);assertFalse(h.canAttach(100+i*220));}
        h.sample(1700,true);assertTrue(h.canAttach(1700));h.windowRejected(1700);
        assertEquals(1,h.attempts);assertEquals(1,h.rejected);
        h.returned();h.sample(1800,true);assertTrue(h.canAttach(1800));
        h.windowFocused();assertEquals(2,h.attempts);assertEquals(1,h.focused);
    }
    @Test public void staleFirstReadAndRecoveryAreVisible(){
        FocusHealth h=new FocusHealth(true);
        h.response(FocusHealth.Status.STARTING,100);
        assertFalse(h.stale(4900));assertEquals(FocusHealth.Status.STALLED,h.display(5200));
        h.response(FocusHealth.Status.UNAVAILABLE,5300);
        assertEquals(FocusHealth.Status.STARTING,h.display(5310));
        h.response(FocusHealth.Status.UNAVAILABLE,6400);
        assertEquals(FocusHealth.Status.UNAVAILABLE,h.display(7300));
        h.response(FocusHealth.Status.RUNNING,7800);
        assertEquals(FocusHealth.Status.RUNNING,h.display(7800));
        h.suspend();h.response(FocusHealth.Status.ASLEEP,23000);
        assertFalse(h.stale(23010));
    }
    @Test public void oneContinuousVisitHasOneRequestAndOneConfirmation(){
        FocusHealth h=new FocusHealth(false);
        h.sample(100,false);h.windowFocused();
        assertEquals(0,h.focused);
        for(int i=1;i<=50;i++){
            h.sample(i*220,true);h.windowFocused();
        }
        assertEquals(1,h.attempts);assertEquals(1,h.focused);
        h.sample(12000,false);h.sample(12220,true);
        assertEquals(2,h.attempts);assertEquals(1,h.focused);
        h.windowFocused();assertEquals(2,h.focused);
    }
    @Test public void lockAndForegroundGapsDoNotCountAsStalls(){
        FocusHealth h=new FocusHealth(true);
        h.sample(100,true);h.suspend();h.windowFocused();
        h.sample(400000,false);assertEquals(0,h.longestGap);assertEquals(0,h.focused);
        h.sample(408000,true);assertEquals(8000,h.longestGap);
        assertEquals(2,h.attempts);assertTrue(h.restored);
        FocusHealth next=new FocusHealth(false);
        assertEquals(0,next.attempts);assertEquals(0,next.longestGap);assertFalse(next.restored);
    }
}
