package app.shiguanglin.local;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Process;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.shadows.ShadowUsageStatsManager;
import static android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED;
import static android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE, sdk=35)
public class UsageGateTest {
    private static final String READER="test.reader", NOTES="test.notes", GAME="test.game";
    private Context context;
    private ShadowUsageStatsManager usage;
    private UsageGate gate;
    private Session timer;

    private static long wall(){return 1700000000000L+Grove.now();}
    private static void advance(long ms){ShadowSystemClock.advanceBy(ms,TimeUnit.MILLISECONDS);}
    private void event(String name,String activity,long at,int type){
        usage.addEvent(ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(name)
            .setClass(activity).setTimeStamp(at).setEventType(type).build());
    }
    private void open(String name){
        advance(220);
        event(name,"Main",wall(),ACTIVITY_RESUMED);
    }
    private void install(String name){
        ComponentName component=new ComponentName(name,name+".Main");
        shadowOf(context.getPackageManager()).addActivityIfNotPresent(component).exported=true;
        IntentFilter filter=new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LAUNCHER);
        shadowOf(context.getPackageManager()).addIntentFilterForActivity(component,filter);
        assertNotNull(context.getPackageManager().getLaunchIntentForPackage(name));
    }
    @Before public void setup(){
        context=RuntimeEnvironment.getApplication();
        usage=shadowOf(context.getSystemService(UsageStatsManager.class));
        shadowOf(context.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),context.getPackageName(),AppOpsManager.MODE_ALLOWED);
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(UsageGate.ready(context));
        install(READER);install(NOTES);install(GAME);install("com.android.settings");
        advance(120000);
        gate=new UsageGate(context);
        timer=new Session();timer.mode=Session.DOWN;timer.minutes=25;timer.start=wall();
        timer.resume(Grove.now(),timer.start,1);timer.watching=true;
        timer.allowed=new HashSet<>(Arrays.asList(READER,NOTES));
        open(READER);
        assertFalse(gate.poll(timer,wall()));
    }
    @Test public void longAllowedVisitThenRepeatedSwitches(){
        long due=timer.deadline();
        advance(180000);assertFalse(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
        advance(90000);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        open(context.getPackageName());assertFalse(gate.poll(timer,wall()));
        assertEquals(due,timer.deadline());
    }
    @Test public void resumesAfterLongPollingGap(){
        advance(90000);assertFalse(gate.poll(timer,wall()));
        open(GAME);advance(85000);
        assertTrue(gate.poll(timer,wall()));
        open(NOTES);advance(85000);
        assertFalse(gate.poll(timer,wall()));
    }
    @Test public void lateSwitchWhilePollingContinues(){
        timer.mode=Session.UP;
        advance(180000);assertFalse(gate.poll(timer,wall()));
        long switchTime=wall()+100;
        for(int i=0;i<18;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        event(GAME,"Main",switchTime,ACTIVITY_RESUMED);
        for(int i=0;i<25;i++){
            advance(220);
            if(gate.poll(timer,wall()))return;
        }
        fail("Still using the allowlisted app after delayed delivery");
    }
    @Test public void delayedResumeCanPrecedePreviousAppsPause(){
        advance(90000);assertFalse(gate.poll(timer,wall()));
        long switchTime=wall()+100;
        advance(220);event(READER,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
        advance(4000);assertFalse(gate.poll(timer,wall()));
        event(GAME,"Main",switchTime,ACTIVITY_RESUMED);
        advance(3200);assertTrue(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
        event(GAME,"Main",wall()-100,ACTIVITY_RESUMED);
        advance(3200);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void transientPackageLookupFailureIsRetried(){
        open("test.pending");assertFalse(gate.poll(timer,wall()));
        install("test.pending");
        advance(3500);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void restartAndPermissionRecoveryUseCurrentSession(){
        open(GAME);advance(95000);
        gate=new UsageGate(context);
        assertTrue(gate.poll(timer,wall()));
        ShadowSettings.setCanDrawOverlays(false);
        assertFalse(gate.poll(timer,wall()));
        advance(12000);ShadowSettings.setCanDrawOverlays(true);
        assertTrue(gate.poll(timer,wall()));
        gate.reset();advance(100);timer.start=wall();
        assertFalse(gate.poll(timer,wall()));
    }
    @Test public void lastActivityWinsAndLockAndDeadlineTakePriority(){
        open(GAME);event(READER,"Main",wall(),ACTIVITY_RESUMED);
        assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        KeyguardManager keyguard=context.getSystemService(KeyguardManager.class);
        shadowOf(keyguard).setKeyguardLocked(true);
        assertFalse(gate.poll(timer,wall()));
        open(READER);advance(80000);shadowOf(keyguard).setKeyguardLocked(false);
        assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(220);event(GAME,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(timer.left(Grove.now()));assertFalse(gate.poll(timer,wall()));
    }
}
