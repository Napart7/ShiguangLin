package app.shiguanglin.local;

import org.junit.Test;
import static org.junit.Assert.*;

public class FocusHealthTest {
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
