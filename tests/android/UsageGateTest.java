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
import static android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED;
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
    @Test public void oldScreenPauseDoesNotClearNewScreenOfSameApp(){
        advance(180000);assertFalse(gate.poll(timer,wall()));
        event(READER,"Main",wall()+20,ACTIVITY_PAUSED);
        event(GAME,"Splash",wall()+40,ACTIVITY_RESUMED);
        event(GAME,"Main",wall()+70,ACTIVITY_RESUMED);
        event(GAME,"Splash",wall()+90,ACTIVITY_PAUSED);
        advance(220);assertTrue("Main is still resumed",gate.poll(timer,wall()));
        advance(220);event(GAME,"Splash",wall(),ACTIVITY_STOPPED);
        assertTrue(gate.poll(timer,wall()));
        advance(3600);assertTrue("Replaying must not lose Main",gate.poll(timer,wall()));
        advance(220);event(GAME,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void oldInstanceStopDoesNotClearRelaunchedScreen(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        event(GAME,"Main",wall()+10,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+40,ACTIVITY_RESUMED);
        event(GAME,"Main",wall()+110,ACTIVITY_STOPPED);
        advance(220);assertTrue("Old instance stopped after its replacement resumed",gate.poll(timer,wall()));
        advance(3600);assertTrue(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void sameScreenStoppedWithoutPauseClearsReminder(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(220);event(GAME,"Main",wall(),ACTIVITY_STOPPED);
        assertFalse(gate.poll(timer,wall()));
        advance(3300);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void resumeArrivesOverAMinuteAfterAllowedAppPaused(){
        advance(180000);assertFalse(gate.poll(timer,wall()));
        long switched=wall()+100;
        event(READER,"Main",switched-20,ACTIVITY_PAUSED);
        // Poll continuously for 66 s to exclude recovery through a long polling gap.
        for(int i=0;i<300;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        event(GAME,"Main",switched,ACTIVITY_RESUMED);
        boolean shown=false;
        for(int i=0;i<54;i++){
            advance(220);
            if(gate.poll(timer,wall())){shown=true;break;}
        }
        assertTrue("Still missed the delayed resume after 12 s of polling",shown);
        advance(3200);assertTrue(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
        advance(13000);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void delayedActivityCannotCoverNewerSystemOrAllowedScreen(){
        String[] safe={"com.android.settings","com.android.systemui","com.android.dialer",
            "com.android.permissioncontroller","com.android.packageinstaller",NOTES,context.getPackageName()};
        for(String name:safe){
            if(name.startsWith("com.android.") && !name.equals("com.android.settings"))install(name);
            long earlier=wall()+100;
            open(name);assertFalse(name,gate.poll(timer,wall()));
            advance(70000);assertFalse(name,gate.poll(timer,wall()));
            event(GAME,"Main",earlier,ACTIVITY_RESUMED);
            advance(12000);assertFalse(name,gate.poll(timer,wall()));
            gate.reset();assertFalse(name,gate.poll(timer,wall()));
        }
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void clockRollbackDoesNotSilenceRunningTimer(){
        advance(95000);assertFalse(gate.poll(timer,wall()));
        long deadline=timer.deadline();
        long skew=3600000;
        advance(220);event(GAME,"Main",wall()-skew,ACTIVITY_RESUMED);
        assertTrue("Wall clock is earlier than session start",gate.poll(timer,wall()-skew));
        advance(220);event(NOTES,"Main",wall()-skew,ACTIVITY_RESUMED);
        assertFalse(gate.poll(timer,wall()-skew));
        assertEquals(deadline,timer.deadline());
    }
    @Test public void recoveryDoesNotUseActivityBeforeThisSession(){
        gate.reset();
        long skew=3600000;
        event(GAME,"Main",timer.start-skew-50,ACTIVITY_RESUMED);
        assertFalse(gate.poll(timer,wall()-skew));
        advance(12000);assertFalse(gate.poll(timer,wall()-skew));
        advance(220);event(GAME,"Main",wall()-skew,ACTIVITY_RESUMED);
        assertTrue(gate.poll(timer,wall()-skew));
    }
    @Test public void splitResumeOfAllowedPaneDoesNotHideAdjacentGame(){
        advance(180000);assertFalse(gate.poll(timer,wall()));
        event(READER,"Main",wall()+10,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+26,ACTIVITY_RESUMED);
        event(READER,"Main",wall()+28,ACTIVITY_RESUMED);
        for(long gap:new long[]{220,1750,3500,13000,75000}){
            advance(gap);assertTrue("Both panes are resumed",gate.poll(timer,wall()));
        }
        gate.reset();assertTrue(gate.poll(timer,wall()));
        advance(220);event(GAME,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
        advance(500);event(GAME,"Main",wall(),ACTIVITY_STOPPED);
        assertFalse(gate.poll(timer,wall()));
        advance(10000);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void quickReturnAndSystemWindowsTakePriorityOverSplit(){
        event(READER,"Main",wall()+20,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+25,ACTIVITY_RESUMED);
        event(GAME,"Main",wall()+40,ACTIVITY_PAUSED);
        event(READER,"Main",wall()+65,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        event(READER,"Main",wall()+300,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+340,ACTIVITY_RESUMED);
        event(READER,"Main",wall()+345,ACTIVITY_RESUMED);
        advance(420);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        advance(9000);assertFalse(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void missingPauseAndLateResumeAlsoRecoverWithoutForegroundChange(){
        long switchAt=wall()+60;
        for(int i=0;i<300;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        event(GAME,"Main",switchAt,ACTIVITY_RESUMED);
        advance(9200);assertTrue(gate.poll(timer,wall()));
        long pauseAt=wall()+50;
        for(int i=0;i<300;i++){advance(220);assertTrue(gate.poll(timer,wall()));}
        event(GAME,"Main",pauseAt,ACTIVITY_PAUSED);
        advance(9200);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void splitSurvivesRecreationOfAllowedPaneUntilOtherSideStops(){
        event(READER,"Main",wall()+10,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+26,ACTIVITY_RESUMED);
        event(READER,"Wide",wall()+28,ACTIVITY_RESUMED);
        event(READER,"Wide",wall()+40,ACTIVITY_RESUMED);
        advance(220);assertTrue(gate.poll(timer,wall()));
        advance(10000);assertTrue(gate.poll(timer,wall()));
        event(READER,"Wide",wall()+10,ACTIVITY_PAUSED);
        event(READER,"Wide",wall()+80,ACTIVITY_RESUMED);
        event(READER,"Wide",wall()+260,ACTIVITY_STOPPED);
        for(long gap:new long[]{300,1300,220,3000,12000,300000}){
            advance(gap);assertTrue(gate.poll(timer,wall()));
        }
        gate.reset();assertTrue(gate.poll(timer,wall()));
        advance(220);event(GAME,"Main",wall(),ACTIVITY_STOPPED);
        assertFalse(gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void addingSystemPackagesToAllowlistDoesNotChangeTheirPriority(){
        install("com.android.dialer");install("com.android.permissioncontroller");
        for(String safe:new String[]{"com.android.settings","com.android.dialer",
                "com.android.permissioncontroller",context.getPackageName(),"test.uninstalled"}){
            timer.allowed.add(safe);open(safe);assertFalse(gate.poll(timer,wall()));
            event(safe,"Main",wall()+30,ACTIVITY_PAUSED);
            event(GAME,"Main",wall()+70,ACTIVITY_RESUMED);
            event(safe,"Main",wall()+90,ACTIVITY_RESUMED);
            advance(220);assertFalse(safe,gate.poll(timer,wall()));
            gate.reset();assertFalse(safe,gate.poll(timer,wall()));
        }
    }
    private void dwell(){
        for(int i=0;i<850;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    private void requirePrompt(int checks){
        for(int i=0;i<checks;i++){advance(220);if(gate.poll(timer,wall()))return;}
        fail("No reminder after "+(checks*220)+" ms");
    }
    private void addSurface(String pkg,String name,String action,String category){
        ComponentName item=new ComponentName(pkg,pkg+"."+name);
        shadowOf(context.getPackageManager()).addActivityIfNotPresent(item).exported=true;
        IntentFilter filter=new IntentFilter(action);
        if(category!=null)filter.addCategory(category);
        if(!Intent.CATEGORY_HOME.equals(category) || name.equals("DefaultHome"))
            filter.addCategory(Intent.CATEGORY_DEFAULT);
        shadowOf(context.getPackageManager()).addIntentFilterForActivity(item,filter);
        Intent probe=new Intent(action);
        if(category!=null)probe.addCategory(category);
        assertTrue(context.getPackageManager().queryIntentActivities(probe,0).stream().anyMatch(r->r.activityInfo.packageName.equals(pkg)));
    }
    @Test public void regularAppWithOptionalLauncherIsStillRegular(){
        addSurface(GAME,"OtherHome",Intent.ACTION_MAIN,Intent.CATEGORY_HOME);
        dwell();open(GAME);requirePrompt(60);
    }
    @Test public void regularAppWithSettingsHandlerIsStillRegular(){
        addSurface(GAME,"Settings",android.provider.Settings.ACTION_SETTINGS,null);
        dwell();open(GAME);requirePrompt(60);
    }
    @Test public void transientEmptyQueryAfterValidResume(){
        dwell();open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();
        advance(220);assertTrue("one empty snapshot erased most recent valid resume",gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void resumeArrivedAfterFiveMinutes(){
        dwell();long at=wall()+100;
        event(READER,"Main",at-15,ACTIVITY_PAUSED);
        for(int i=0;i<1450;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        event(GAME,"Main",at,ACTIVITY_RESUMED);requirePrompt(120);
    }
    @Test public void launchedAfterVerySlowStop(){
        dwell();open(GAME);assertTrue(gate.poll(timer,wall()));
        event(GAME,"Main",wall()+20,ACTIVITY_PAUSED);
        event(READER,"Main",wall()+90,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        for(int i=0;i<27;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        event(READER,"Main",wall()+50,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+75,ACTIVITY_RESUMED);
        event(GAME,"Main",wall()+90,ACTIVITY_STOPPED);
        requirePrompt(60);
    }
    private void addStats(String pkg,long used){
        usage.addUsageStats(UsageStatsManager.INTERVAL_DAILY,ShadowUsageStatsManager.UsageStatsBuilder.newBuilder()
            .setPackageName(pkg).setFirstTimeStamp(timer.start-5000).setLastTimeStamp(used+1)
            .setLastTimeUsed(used).setTotalTimeInForeground(6000).build());
    }
    @Test public void missingResumeWithOnlyStatsDoesNotMisclassifyProtectedTransition(){
        dwell();long at=wall()+100;
        event(READER,"Main",at-50,ACTIVITY_PAUSED);
        event("com.android.settings","Main",at+20,ACTIVITY_RESUMED);
        addStats(READER,at-50);addStats(GAME,at+300);
        for(int i=0;i<60;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void staleInteractionDoesNotOutrankNewerAllowedResume(){
        dwell();long at=wall()+100;
        event(READER,"Main",at-50,ACTIVITY_PAUSED);
        event(GAME,null,at,android.app.usage.UsageEvents.Event.USER_INTERACTION);
        event(NOTES,"Main",at+10,ACTIVITY_RESUMED);
        addStats(READER,at-50);addStats(GAME,at);
        for(int i=0;i<60;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void packageOnOtherProfileIsNotAssumedLocal(){
        dwell();String other="test.work.only";
        assertNull(context.getPackageManager().getLaunchIntentForPackage(other));
        open(other);for(int i=0;i<60;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void protectTheActualHomePageButNotUnrelatedScreensInTheSamePackage(){
        addSurface(GAME,"OtherHome",Intent.ACTION_MAIN,Intent.CATEGORY_HOME);
        event(GAME,GAME+".OtherHome",wall()+50,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        event(GAME,GAME+".OtherHome",wall()+50,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void lossOfEvidenceCannotPinAnOverlayIndefinitely(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();advance(220);assertTrue(gate.poll(timer,wall()));
        advance(1200);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();advance(220);ShadowSettings.setCanDrawOverlays(false);
        assertFalse(gate.poll(timer,wall()));
    }
    @Test public void notificationInteractionAloneCannotProveForeground(){
        event(READER,"Main",wall()+30,ACTIVITY_PAUSED);
        event(GAME,null,wall()+100,android.app.usage.UsageEvents.Event.USER_INTERACTION);
        addStats(GAME,wall()+100);advance(260);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void unrelatedEventsCannotEraseAnOtherwiseMissingReplay(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();advance(220);
        event(READER,null,wall(),android.app.usage.UsageEvents.Event.USER_INTERACTION);
        assertTrue(gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void legacyQueryStillFindsAllowedToBlockedTransitions(){
        org.robolectric.util.ReflectionHelpers.setField(gate,"filteredQueryFailed",true);
        dwell();open(GAME);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void defaultHomeRemainsProtectedAcrossAllItsScreens(){
        install("test.launcher");addSurface("test.launcher","DefaultHome",Intent.ACTION_MAIN,Intent.CATEGORY_HOME);
        open("test.launcher");assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void aHomeAliasProtectsTheResolvedActivity(){
        addSurface(GAME,"Alias",Intent.ACTION_MAIN,Intent.CATEGORY_HOME);
        ComponentName alias=new ComponentName(GAME,GAME+".Alias");
        shadowOf(context.getPackageManager()).addActivityIfNotPresent(alias).targetActivity=GAME+".Home";
        event(GAME,GAME+".Home",wall()+50,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void switchingToHomeInAPairedPaneReleasesTheOverlay(){
        addSurface(READER,"OtherHome",Intent.ACTION_MAIN,Intent.CATEGORY_HOME);
        event(READER,"Main",wall()+10,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+25,ACTIVITY_RESUMED);
        event(READER,"Main",wall()+30,ACTIVITY_RESUMED);
        advance(100);assertTrue(gate.poll(timer,wall()));
        event(READER,READER+".OtherHome",wall()+20,ACTIVITY_RESUMED);
        advance(100);assertFalse(gate.poll(timer,wall()));
    }
}
