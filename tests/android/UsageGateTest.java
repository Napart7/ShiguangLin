package app.shiguanglin.local;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageEventsQuery;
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
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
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
    @Implements(UsageStatsManager.class)
    public static class PartialStats extends ShadowUsageStatsManager {
        long filteredEnd=Long.MAX_VALUE,legacyEnd=Long.MAX_VALUE;
        boolean offline;
        @Implementation protected UsageEvents queryEvents(UsageEventsQuery q){
            if(offline)throw new IllegalStateException("usage service unavailable");
            long start=q.getBeginTimeMillis();
            return super.queryEvents(start,Math.max(start+1,Math.min(q.getEndTimeMillis(),filteredEnd)));
        }
        @Implementation @Override protected UsageEvents queryEvents(long start,long end){
            return offline?null:super.queryEvents(start,Math.max(start+1,Math.min(end,legacyEnd)));
        }
    }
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
        timer.resume(Grove.now(),timer.start,1);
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
    @Test @Config(shadows=PartialStats.class)
    public void filteredAndLegacyCanTakeTurnsOmittingTheLatestSwitch(){
        PartialStats stats=(PartialStats)usage;
        stats.filteredEnd=wall()+1;
        open(GAME);requirePrompt(12);
        for(int i=0;i<10;i++){advance(220);assertTrue(gate.poll(timer,wall()));}
        stats.legacyEnd=wall()+1;stats.filteredEnd=Long.MAX_VALUE;
        open("com.android.settings");advance(2300);
        assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test @Config(shadows=PartialStats.class)
    public void temporaryFailureOfBothUsageQueriesDoesNotLoseAuthorizedWindow(){
        PartialStats stats=(PartialStats)usage;
        stats.offline=true;advance(440);gate.window(GAME,".Main",wall());
        assertTrue(gate.poll(timer,wall()));assertTrue(gate.windowMatch);
        advance(4500);assertTrue(gate.poll(timer,wall()));assertTrue(gate.unavailable);
        advance(220);gate.window(READER,"Main",wall());assertFalse(gate.poll(timer,wall()));
        stats.offline=false;open(GAME);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void shortAndQualifiedActivityNamesMatchOnPause(){
        advance(200);gate.window(GAME,GAME+".Main",wall());assertTrue(gate.poll(timer,wall()));
        advance(300);event(GAME,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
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
    @Test public void registeredWindowCanRecoverWhenUsageStillSaysReader(){
        dwell();advance(80);gate.window(GAME,GAME+".Main",wall());
        assertTrue(gate.poll(timer,wall()));assertTrue(gate.windowMatch);
        for(int i=0;i<25;i++){advance(220);assertTrue(gate.poll(timer,wall()));}
        open(NOTES);assertFalse(gate.poll(timer,wall()));assertFalse(gate.windowMatch);
    }
    @Test public void windowMustNeverOverrideNewerSafeEvidence(){
        long event=wall()+50;open("com.android.settings");
        gate.window(GAME,GAME+".Main",event);
        assertFalse(gate.poll(timer,wall()));assertFalse(gate.windowMatch);
        advance(200);gate.window(GAME,GAME+".Main",wall());assertTrue(gate.poll(timer,wall()));
        advance(220);gate.window(READER,READER+".Main",wall());assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,GAME+".Main",event);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void widgetAndReminderEventsAreNotForegroundEvidence(){
        advance(250);gate.window(GAME,"android.widget.Toast",wall());
        gate.window(GAME,null,wall());gate.window(GAME,"android.app.Dialog",wall());
        assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,GAME+".Main",wall());assertTrue(gate.poll(timer,wall()));
        advance(250);gate.window(context.getPackageName(),"android.widget.ScrollView",wall());
        assertTrue(gate.poll(timer,wall()));
        gate.forgetWindow();assertFalse(gate.poll(timer,wall()));
    }
    @Test public void optionalWindowIsClearedOnPauseLockRevocationOrReturn(){
        for(int step=0;step<4;step++){
            advance(440);gate.window(GAME,GAME+".Main",wall());assertTrue(gate.poll(timer,wall()));
            advance(50);
            switch(step){
                case 0:event(GAME,GAME+".Main",wall(),ACTIVITY_PAUSED);break;
                case 1:
                    KeyguardManager kg=context.getSystemService(KeyguardManager.class);
                    shadowOf(kg).setKeyguardLocked(true);assertFalse(gate.poll(timer,wall()));
                    shadowOf(kg).setKeyguardLocked(false);break;
                case 2:
                    ShadowSettings.setCanDrawOverlays(false);assertFalse(gate.poll(timer,wall()));
                    ShadowSettings.setCanDrawOverlays(true);break;
                default:gate.returned(wall());
            }
            advance(500);assertFalse("step "+step,gate.poll(timer,wall()));
        }
    }
    @Test public void returnDoesNotReplayOldGameOrBlockANewerSwitch(){
        open(GAME);assertTrue(gate.poll(timer,wall()));advance(100);gate.returned(wall());
        gate.window(GAME,GAME+".Main",wall()-50);
        for(int i=0;i<50;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        open(READER);assertFalse(gate.poll(timer,wall()));open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void clockRollbackAfterReturnDoesNotSilenceMonitoring(){
        long change=3600000;gate.returned(wall());
        advance(2000);event(GAME,"Main",wall()-change,ACTIVITY_RESUMED);
        assertTrue(gate.poll(timer,wall()-change));
    }
    @Test public void confirmedReturnWinsExactMillisecondTieButNotTheNextLaunch(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        gate.returned(wall());gate.window(GAME,GAME+".Main",wall());
        assertFalse(gate.poll(timer,wall()));
        advance(500);assertFalse(gate.poll(timer,wall()));
        event(GAME,"Main",wall()-499,ACTIVITY_RESUMED);
        advance(220);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void systemWindowAndDialerAreAlwaysExempt(){
        for(String safe:new String[]{"com.android.settings","com.vivo.permissionmanager","com.vivo.incallui",
                "com.iqoo.secure","com.android.permissioncontroller","com.android.dialer"}){
            if(!safe.equals("com.android.settings"))install(safe);
            open(GAME);assertTrue(gate.poll(timer,wall()));
            advance(500);gate.window(safe,safe+".Main",wall());assertFalse(safe,gate.poll(timer,wall()));
            advance(220);event(safe,safe+".Main",wall(),ACTIVITY_RESUMED);assertFalse(gate.poll(timer,wall()));
        }
    }
    @Test public void newerUnrelatedStopCannotEraseAValidForeground(){
        advance(200000);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();
        advance(220);
        event(READER,"Main",wall(),ACTIVITY_STOPPED);
        assertTrue("Transient replay returned only an unrelated stop",gate.poll(timer,wall()));
    }
    @Test public void newestUnrelatedStopCannotRestoreOldGameOverSettings(){
        advance(200000);assertFalse(gate.poll(timer,wall()));
        open(GAME);long old=wall();assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();
        event(GAME,"Main",old,ACTIVITY_RESUMED);
        advance(220);
        event(READER,"Main",wall(),ACTIVITY_STOPPED);
        assertFalse("Incomplete replay overrode newer known safe resume",gate.poll(timer,wall()));
    }
    @Test public void optionalRoleFailureCannotDisableAllKnownRegularApps(){
        Context wrapper=new android.content.ContextWrapper(context){
            @Override public Object getSystemService(String name){
                if(android.content.Context.TELECOM_SERVICE.equals(name))throw new SecurityException("No telecom");
                return super.getSystemService(name);
            }
        };
        gate=new UsageGate(wrapper);
        open(GAME);
        assertTrue("Vendor telecom service failure disabled unrelated foreground detection",gate.poll(timer,wall()));
    }
    @Test public void oldWindowMisordersAfterNewerSettingsAndUsageUnavailable(){
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        long safe=wall();
        ShadowUsageStatsManager.reset();
        advance(220);assertFalse(gate.poll(timer,wall()));
        advance(1050);
        gate.window(GAME,"Main",safe-20);
        assertFalse("Delayed window must not overtake known Settings after empty replay",gate.poll(timer,wall()));
    }
    @Test public void keyguardReleaseReplaysStaleUsageAfterMissingUpdates(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(100);gate.window(READER,"Main",wall());assertFalse(gate.poll(timer,wall()));
        KeyguardManager kg=context.getSystemService(KeyguardManager.class);
        shadowOf(kg).setKeyguardLocked(true);assertFalse(gate.poll(timer,wall()));
        advance(10000);shadowOf(kg).setKeyguardLocked(false);
        assertFalse("After unlock, old UsageStats must not overwrite current Reader",gate.poll(timer,wall()));
    }
    @Test public void removedWindowCannotReviveStaleUsage(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(220);gate.window("com.android.settings","Main",wall());
        assertFalse(gate.poll(timer,wall()));
        advance(100);gate.forgetWindow();
        assertFalse("Losing service cannot reopen old blocked state over Settings",gate.poll(timer,wall()));
    }
    @Test public void delayedSecondPaneStillBlocksIfReaderResumedFirst(){
        advance(210000);assertFalse(gate.poll(timer,wall()));
        long at=wall();
        event(READER,"Main",at+10,ACTIVITY_PAUSED);
        event(READER,"Detail",at+28,ACTIVITY_RESUMED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        event(GAME,"Main",at+24,ACTIVITY_RESUMED);
        advance(220);assertTrue("Delayed game is active alongside the allowed pane",gate.poll(timer,wall()));
        advance(3400);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void incompleteBatchWithPairedOldStopDoesNotDismissNewInstance(){
        open(GAME);long old=wall();assertTrue(gate.poll(timer,wall()));
        event(GAME,"Main",old+10,ACTIVITY_PAUSED);
        event(GAME,"Main",old+40,ACTIVITY_RESUMED);
        advance(120);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();
        event(GAME,"Main",old,ACTIVITY_RESUMED);
        event(GAME,"Main",old+10,ACTIVITY_PAUSED);
        event(GAME,"Main",old+185,ACTIVITY_STOPPED);
        advance(120);assertTrue("Only the old game instance ended",gate.poll(timer,wall()));
        advance(1100);assertFalse("Incomplete evidence should not pin the reminder",gate.poll(timer,wall()));
    }
    @Test public void incompleteReplayWithRealPauseIsNeverIgnored(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        ShadowUsageStatsManager.reset();
        advance(100);event(GAME,"Main",wall(),ACTIVITY_PAUSED);
        assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void delayedSettingsSignalDoesNotReviveGameAfterManyRepeats(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(150);gate.window("com.android.settings","Main",wall());
        assertFalse(gate.poll(timer,wall()));
        gate.forgetWindow();
        for(int i=0;i<55;i++){
            advance(220);assertFalse(gate.poll(timer,wall()));
        }
        open(GAME);assertTrue("Later genuine game launch must still work",gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void diagnosticTracksTrueNoDataButAllowsNewerWindows(){
        gate.returned(wall());
        advance(100);gate.departed(wall());
        for(int i=0;i<20;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        assertTrue("Silent missing events must be reported",gate.unavailable);
        advance(100);assertTrue(gate.window(GAME,"Main",wall()));
        assertTrue(gate.fromWindow(timer,wall()));assertTrue(gate.windowMatch);
        advance(220);assertTrue(gate.poll(timer,wall()));assertFalse(gate.unavailable);
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void safeWindowDuringLongReadCannotBeOverriddenByItsOldResult(){
        open(GAME);
        UsageGate.Read query=gate.prepare(timer,wall());
        query.load(context);
        advance(220);assertTrue(gate.window("com.android.settings","Main",wall()));
        assertFalse(gate.fromWindow(timer,wall()));
        advance(4400);assertFalse(gate.complete(timer,query));
        gate.forgetWindow();
        advance(220);assertFalse(gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void blockedWindowDuringLongReadReplacesOldReader(){
        advance(220);
        UsageGate.Read query=gate.prepare(timer,wall());
        query.load(context);
        advance(220);assertTrue(gate.window(GAME,"Main",wall()));
        assertTrue(gate.fromWindow(timer,wall()));
        advance(4400);assertTrue(gate.complete(timer,query));
        advance(220);assertTrue(gate.poll(timer,wall()));
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void telecomFailureMustStillProtectCustomDialer(){
        String phone="test.telephone";
        install(phone);
        ComponentName cn=new ComponentName(phone,phone+".StartCall");
        shadowOf(context.getPackageManager()).addActivityIfNotPresent(cn).exported=true;
        IntentFilter dial=new IntentFilter(Intent.ACTION_DIAL);
        dial.addDataScheme("tel");dial.addCategory(Intent.CATEGORY_DEFAULT);
        shadowOf(context.getPackageManager()).addIntentFilterForActivity(cn,dial);
        Intent probe=new Intent(Intent.ACTION_DIAL,android.net.Uri.parse("tel:"));
        assertTrue(context.getPackageManager().queryIntentActivities(probe,0).stream()
            .anyMatch(r->phone.equals(r.activityInfo.packageName)));
        Context wrapper=new android.content.ContextWrapper(context){
            @Override public Object getSystemService(String name){
                if(android.content.Context.TELECOM_SERVICE.equals(name))throw new SecurityException("No telecom");
                return super.getSystemService(name);
            }
        };
        gate=new UsageGate(wrapper);
        open(phone);assertFalse("Default phone package must be protected too",gate.poll(timer,wall()));
        open(GAME);assertTrue(gate.poll(timer,wall()));assertTrue(gate.limitedVisibility);
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Implements(className="android.app.ApplicationPackageManager")
    public static class LimitedPackages extends org.robolectric.shadows.ShadowApplicationPackageManager {
        static boolean noDetails,noSettings,noHomes;
        static android.content.pm.ResolveInfo knownHome;
        @Implementation @Override protected android.content.pm.ActivityInfo getActivityInfo(ComponentName cn,int flags)
            throws android.content.pm.PackageManager.NameNotFoundException {
            if(noDetails)throw new SecurityException("hidden details");
            return super.getActivityInfo(cn,flags);
        }
        @Implementation @Override protected java.util.List<android.content.pm.ResolveInfo> queryIntentActivities(Intent i,int flags){
            if((noSettings && android.provider.Settings.ACTION_SETTINGS.equals(i.getAction())) ||
                (noHomes && i.hasCategory(Intent.CATEGORY_HOME)))throw new SecurityException("hidden roles");
            return super.queryIntentActivities(i,flags);
        }
        @Implementation @Override protected android.content.pm.ResolveInfo resolveActivity(Intent i,int flags){
            if(noHomes && i.hasCategory(Intent.CATEGORY_HOME))return knownHome;
            return super.resolveActivity(i,flags);
        }
    }
    @Test @Config(shadows=LimitedPackages.class)
    public void prevalidatedComponentDoesNotRequireRepeatedLookupWhenBackgroundIsLimited(){
        advance(240000);assertFalse(gate.poll(timer,wall()));
        try{
            LimitedPackages.noDetails=true;
            advance(300);
            assertFalse(gate.window(GAME,"android.widget.Toast",wall()));
            assertFalse(gate.window(GAME,"Bogus",wall()));
            assertTrue("Launcher component was verified while foreground was visible",gate.window(GAME,".Main",wall()));
            assertTrue(gate.fromWindow(timer,wall()));
            advance(100);assertTrue(gate.window(READER,".Main",wall()));
            assertFalse(gate.fromWindow(timer,wall()));
        }finally{LimitedPackages.noDetails=false;}
    }
    @Test @Config(shadows=LimitedPackages.class)
    public void noSettingsEnumerationDoesNotDisableEverything(){
        advance(240000);assertFalse(gate.poll(timer,wall()));
        try{
            LimitedPackages.noSettings=true;gate.returned(wall());
            open(GAME);assertTrue(gate.poll(timer,wall()));assertTrue(gate.limitedVisibility);
            open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        }finally{LimitedPackages.noSettings=false;}
    }
    @Test @Config(shadows=LimitedPackages.class)
    public void noHomeEnumerationButDefaultResolves(){
        String launcher="test.defaultlauncher";
        install(launcher);
        ComponentName cn=new ComponentName(launcher,launcher+".Home");
        shadowOf(context.getPackageManager()).addActivityIfNotPresent(cn).exported=true;
        IntentFilter home=new IntentFilter(Intent.ACTION_MAIN);home.addCategory(Intent.CATEGORY_HOME);
        home.addCategory(Intent.CATEGORY_DEFAULT);
        shadowOf(context.getPackageManager()).addIntentFilterForActivity(cn,home);
        advance(240000);assertFalse(gate.poll(timer,wall()));
        try{
            LimitedPackages.knownHome=context.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            assertNotNull(LimitedPackages.knownHome);
            assertEquals(launcher,LimitedPackages.knownHome.activityInfo.packageName);
            LimitedPackages.noHomes=true;gate.returned(wall());
            open(launcher);assertFalse(gate.poll(timer,wall()));
            open(GAME);assertTrue(gate.poll(timer,wall()));assertTrue(gate.limitedVisibility);
            open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        }finally{LimitedPackages.noHomes=false;LimitedPackages.knownHome=null;}
    }

    private void requireStableGame(){
        for(int i=0;i<50;i++){
            advance(220);
            assertTrue("Missed the latest game at "+(i+1)*220+" ms",gate.poll(timer,wall()));
        }
    }
    @Test public void staleAllowedWindowAfterPauseThenMatchingStop(){
        long t=wall();
        event(READER,"Main",t+8,ACTIVITY_PAUSED);
        event(GAME,"Main",t+15,ACTIVITY_RESUMED);
        advance(31);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+90,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void staleAllowedWindowFollowedByUnpairedStop(){
        long t=wall();
        event(GAME,"Main",t+15,ACTIVITY_RESUMED);
        advance(35);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+90,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void delayedAllowedWindowThenPause(){
        long t=wall();
        event(GAME,"Main",t+15,ACTIVITY_RESUMED);
        advance(27);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+95,ACTIVITY_PAUSED);
        event(READER,"Main",t+148,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void sameMillisecondReorderedAndAllowedStops(){
        long t=wall();
        event(GAME,"Main",t+70,ACTIVITY_RESUMED);
        event(READER,"Main",t+70,ACTIVITY_RESUMED);
        event(READER,"Main",t+78,ACTIVITY_PAUSED);
        event(READER,"Main",t+130,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void reversedResumesAndOnlyAllowedStops(){
        long t=wall();
        event(GAME,"Main",t+36,ACTIVITY_RESUMED);
        event(READER,"Main",t+42,ACTIVITY_RESUMED);
        event(READER,"Main",t+65,ACTIVITY_PAUSED);
        event(READER,"Main",t+110,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void gameCueAndCoalescedReaderResumeShouldSurviveItsPause(){
        long t=wall();
        advance(40);
        event(READER,"Main",wall(),ACTIVITY_RESUMED);
        gate.window(GAME,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+80,ACTIVITY_PAUSED);
        event(READER,"Main",t+200,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void negativeReaderRemainsActiveWhenGameIsPaused(){
        long t=wall();
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        event(GAME,"Main",t+32,ACTIVITY_PAUSED);
        event(READER,"Main",t+40,ACTIVITY_RESUMED);
        advance(48);gate.window(READER,"Main",wall());
        event(GAME,"Main",t+180,ACTIVITY_STOPPED);
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void negativeOldReaderStopMustNotEraseNewReaderAfterPause(){
        long t=wall();
        event(READER,"Main",t+10,ACTIVITY_PAUSED);
        event(GAME,"Main",t+12,ACTIVITY_RESUMED);
        event(GAME,"Main",t+19,ACTIVITY_PAUSED);
        event(READER,"Main",t+23,ACTIVITY_RESUMED);
        advance(38);gate.window(READER,"Main",wall());
        event(READER,"Main",t+60,ACTIVITY_STOPPED);
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void negativeNewReaderNeverExits(){
        long t=wall();
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        event(READER,"Main",t+30,ACTIVITY_RESUMED);
        advance(48);gate.window(READER,"Main",wall());
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void negativeMoreRecentSettingsMustAlwaysWin(){
        long t=wall();
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        advance(50);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event("com.android.settings","Main",t+72,ACTIVITY_RESUMED);
        event(READER,"Main",t+80,ACTIVITY_PAUSED);
        event(READER,"Main",t+120,ACTIVITY_STOPPED);
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void lateAllowedCueAndPairedCloseAcrossAllShortGaps(){
        for(int gap:new int[]{0,1,8,16,33,50,64,100,150,200,219,220,249,250}){
            gate.returned(wall());advance(20);
            long t=wall();event(READER,"Main",t,ACTIVITY_RESUMED);
            event(READER,"Main",t+gap,ACTIVITY_PAUSED);
            event(GAME,"Main",t+gap,ACTIVITY_RESUMED);
            advance(gap+24);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
            event(READER,"Main",t+gap+110,ACTIVITY_STOPPED);
            for(int i=0;i<6;i++){advance(220);assertTrue("gap="+gap,gate.poll(timer,wall()));}
            open(READER);assertFalse(gate.poll(timer,wall()));
        }
    }
    @Test public void reversedResumesRemainStableAcrossShortGaps(){
        for(int gap:new int[]{0,1,8,16,33,50,64,100,150,200,219,220,249,250}){
            gate.returned(wall());advance(20);
            long t=wall();event(GAME,"Main",t,ACTIVITY_RESUMED);
            event(READER,"Main",t+gap,ACTIVITY_RESUMED);
            advance(gap+1);assertFalse("Reader is still active",gate.poll(timer,wall()));
            event(READER,"Main",t+gap+30,ACTIVITY_PAUSED);
            event(READER,"Main",t+gap+120,ACTIVITY_STOPPED);
            for(int i=0;i<7;i++){advance(220);assertTrue("gap="+gap,gate.poll(timer,wall()));}
            open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        }
    }
    @Test public void aNewerGamePauseAlwaysWinsOverRestoredCandidate(){
        long t=wall();
        event(GAME,"Main",t+5,ACTIVITY_RESUMED);
        event(READER,"Main",t+14,ACTIVITY_RESUMED);
        event(GAME,"Main",t+35,ACTIVITY_PAUSED);
        event(READER,"Main",t+78,ACTIVITY_PAUSED);
        event(READER,"Main",t+123,ACTIVITY_STOPPED);
        for(int i=0;i<15;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void noOldGameWhenSafeSystemPageQuicklyCloses(){
        long t=wall();
        event(GAME,"Main",t+5,ACTIVITY_RESUMED);
        event("com.android.settings","Main",t+14,ACTIVITY_RESUMED);
        event("com.android.settings","Main",t+78,ACTIVITY_PAUSED);
        event("com.android.settings","Main",t+123,ACTIVITY_STOPPED);
        timer.allowed.add("com.android.settings");
        for(int i=0;i<15;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void conflictedSettingsTieNeverBecomesWindowOnlyAfterStall(){
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,"Main",wall());
        assertFalse(gate.fromWindow(timer,wall()));
        advance(1700);assertFalse("Equal-time game must not overtake Settings when usage becomes slow",gate.windowOnly(timer,wall()));
    }
    @Test public void conflictedReaderTieNeverBecomesWindowOnlyAfterStall(){
        open(NOTES);assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,"Main",wall());
        assertFalse(gate.fromWindow(timer,wall()));
        advance(1700);assertFalse("Reader never paused",gate.windowOnly(timer,wall()));
    }
    @Test public void readerTieMustNotReplaceKnownSettingsAfterReplayLoss(){
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        ShadowUsageStatsManager.reset();advance(220);assertFalse(gate.poll(timer,wall()));
        advance(1200);assertFalse(gate.poll(timer,wall()));
    }
    @Test public void delayedPausedGameWindowAfterQuickReturnStaysDismissed(){
        long t=wall();
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        event(READER,"Main",t+11,ACTIVITY_RESUMED);
        event(GAME,"Main",t+19,ACTIVITY_PAUSED);
        event(READER,"Main",t+50,ACTIVITY_PAUSED);
        event(GAME,"Main",t+80,ACTIVITY_STOPPED);
        advance(220);assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,"Main",t+11);
        assertFalse("A late window cannot outrank a known pause",gate.fromWindow(timer,wall()));
    }
    @Test public void confirmedSameMillisecondCueRemainsStableWhenShortQueryMovesOn(){
        long t=wall();
        advance(40);
        event(READER,"Main",wall(),ACTIVITY_RESUMED);
        gate.window(GAME,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+80,ACTIVITY_PAUSED);
        event(READER,"Main",t+200,ACTIVITY_STOPPED);
        for(int i=0;i<100;i++){
            advance(220);assertTrue("Dropped a verified same-time cue at "+(i+1)*220+" ms",gate.poll(timer,wall()));
        }
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void interveningSettingsWindowNeverExplainsOlderGame(){
        long t=wall();
        event(READER,"Main",t+5,ACTIVITY_PAUSED);
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        advance(50);gate.window("com.android.settings","Main",wall());
        assertFalse(gate.fromWindow(timer,wall()));
        advance(40);gate.window(READER,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        event(READER,"Main",t+110,ACTIVITY_STOPPED);
        for(int i=0;i<20;i++){advance(220);assertFalse("Game is older than Settings",gate.poll(timer,wall()));}
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void unknownStaleWindowCannotReleaseAfterRecentGamePause(){
        long t=wall();
        event(READER,"Main",t+6,ACTIVITY_PAUSED);
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        event(GAME,"Main",t+45,ACTIVITY_PAUSED);
        advance(40);gate.window(READER,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        event(READER,"Main",t+100,ACTIVITY_STOPPED);
        for(int i=0;i<20;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void rapidPairedStopCanFollowASlowAnimation(){
        long t=wall();
        event(READER,"Main",t+8,ACTIVITY_PAUSED);
        event(GAME,"Main",t+18,ACTIVITY_RESUMED);
        advance(35);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        advance(1950);assertTrue("A known exit should not wait for a slow stop",gate.poll(timer,wall()));
        event(READER,"Main",t+2040,ACTIVITY_STOPPED);
        requireStableGame();
    }
    @Test public void resumedReaderCannotBeDismissedByAnOldDelayedStop(){
        long t=wall();
        event(READER,"Main",t+8,ACTIVITY_PAUSED);
        event(GAME,"Main",t+18,ACTIVITY_RESUMED);
        event(GAME,"Main",t+31,ACTIVITY_PAUSED);
        event(READER,"Main",t+35,ACTIVITY_RESUMED);
        advance(46);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+2290,ACTIVITY_STOPPED);
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void closeOfAnotherAllowedAppCannotReinstateGameOverNewerNotes(){
        long t=wall();
        event(GAME,"Main",t+10,ACTIVITY_RESUMED);
        advance(44);assertTrue(gate.window(NOTES,"Main",wall()));assertFalse(gate.fromWindow(timer,wall()));
        advance(36);assertTrue(gate.window(READER,"Main",wall()));assertFalse(gate.fromWindow(timer,wall()));
        event(READER,"Main",t+105,ACTIVITY_STOPPED);
        for(int i=0;i<30;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void closeOfRapidReaderRevealsEarlierVerifiedGameCue(){
        advance(20);
        assertTrue(gate.window(GAME,"Main",wall()));assertTrue(gate.fromWindow(timer,wall()));
        advance(8);event(READER,"Main",wall(),ACTIVITY_RESUMED);
        assertFalse(gate.poll(timer,wall()));
        event(READER,"Main",wall()+40,ACTIVITY_PAUSED);
        event(READER,"Main",wall()+104,ACTIVITY_STOPPED);
        requireStableGame();
        open("com.android.settings");assertFalse(gate.poll(timer,wall()));
    }
    @Test public void settingsBetweenCloseAndEarlierGameCueCannotBeOverridden(){
        advance(20);
        assertTrue(gate.window(GAME,"Main",wall()));assertTrue(gate.fromWindow(timer,wall()));
        advance(6);event("com.android.settings","Main",wall(),ACTIVITY_RESUMED);
        advance(8);event(READER,"Main",wall(),ACTIVITY_RESUMED);
        event(READER,"Main",wall()+70,ACTIVITY_PAUSED);
        for(int i=0;i<20;i++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test @Config(shadows=PartialStats.class)
    public void rapidDepartureVerifiesBothApisWithoutWaitingForHistoricalReplay(){
        PartialStats stats=(PartialStats)usage;
        advance(10000);assertFalse(gate.poll(timer,wall()));
        long t=wall();
        event(READER,"Main",t+8,ACTIVITY_PAUSED);
        event(GAME,"Main",t+16,ACTIVITY_RESUMED);
        stats.filteredEnd=t+12;
        advance(220);assertTrue("Second API has the new activity",gate.poll(timer,wall()));
        advance(220);assertTrue(gate.poll(timer,wall()));
        stats.filteredEnd=Long.MAX_VALUE;
        open(NOTES);assertFalse(gate.poll(timer,wall()));
    }
    @Test @Config(shadows=PartialStats.class)
    public void missingFilteredResumeDuringFastTransitionRecoversOnNextRead(){
        PartialStats stats=(PartialStats)usage;
        advance(10000);assertFalse(gate.poll(timer,wall()));
        open(NOTES);assertFalse(gate.poll(timer,wall()));
        stats.filteredEnd=wall()+1;
        event(GAME,"Main",wall()+20,ACTIVITY_RESUMED);
        advance(220);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void outgoingBlockedStartupWindowCannotCoverAllowedTarget(){
        long t=wall();
        event(GAME,"Main",t+1,ACTIVITY_RESUMED);
        event(GAME,"Main",t+85,ACTIVITY_PAUSED);
        event(READER,"Main",t+105,ACTIVITY_RESUMED);
        advance(200);assertFalse(gate.poll(timer,wall()));
        advance(210);gate.window(GAME,"Main",wall());gate.fromWindow(timer,wall());
        event(GAME,"Main",t+706,ACTIVITY_STOPPED);
        advance(350);
        for(int i=0;i<100;i++){assertFalse("Stale splash over reader",gate.poll(timer,wall()));advance(220);}
        open(GAME);assertTrue(gate.poll(timer,wall()));
    }
    @Test public void outgoingAllowedStartupWindowCannotMaskNewTarget(){
        long t=wall();
        event(READER,"Main",t+85,ACTIVITY_PAUSED);
        event(GAME,"Main",t+105,ACTIVITY_RESUMED);
        advance(200);assertTrue(gate.poll(timer,wall()));
        advance(210);gate.window(READER,"Main",wall());gate.fromWindow(timer,wall());
        event(READER,"Main",t+706,ACTIVITY_STOPPED);
        advance(350);
        for(int i=0;i<100;i++){assertTrue("Stale splash hid reminder",gate.poll(timer,wall()));advance(220);}
        open(READER);assertFalse(gate.poll(timer,wall()));
    }
    private void slowSplash(String source,String target,boolean paired){
        for(int delay:new int[]{650,651,900,1450,paired?2400:1500}){
            gate.returned(wall());advance(20);
            event(source,"Main",wall(),ACTIVITY_RESUMED);
            if(paired)event(source,"Main",wall()+10,ACTIVITY_PAUSED);
            advance(30);event(target,"Main",wall(),ACTIVITY_RESUMED);
            boolean expected=GAME.equals(target);
            assertEquals(expected,gate.poll(timer,wall()));
            advance(delay);gate.window(source,"Main",wall());gate.fromWindow(timer,wall());
            event(source,"Main",wall()+45,ACTIVITY_STOPPED);
            for(int j=0;j<12;j++){
                advance(220);
                assertEquals("Outgoing splash after "+delay+"ms, poll "+j,expected,gate.poll(timer,wall()));
            }
        }
    }
    @Test public void lateSplashEndsWhenItsPauseAndStopSurroundTheNewResume(){
        slowSplash(READER,GAME,true);
        slowSplash(GAME,NOTES,true);
    }
    @Test public void shortUnpairedSplashEndsWithoutAnyPause(){
        slowSplash(READER,GAME,false);
        slowSplash(GAME,NOTES,false);
    }
    @Test public void genuineReturnWinsOverTheStopOfAnEarlierSplash(){
        event(READER,"Main",wall()+8,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+15,ACTIVITY_RESUMED);
        advance(950);assertTrue(gate.poll(timer,wall()));
        gate.window(READER,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        event(GAME,"Main",wall()+8,ACTIVITY_PAUSED);
        event(READER,"Main",wall()+15,ACTIVITY_RESUMED);
        event(READER,"Main",wall()+40,ACTIVITY_STOPPED);
        for(int j=0;j<14;j++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void standaloneExitDoesNotResurrectAnOldGame(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        advance(16000);assertTrue(gate.poll(timer,wall()));
        gate.window(READER,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        event(READER,"Main",wall()+42,ACTIVITY_STOPPED);
        for(int j=0;j<14;j++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void olderGameDoesNotReappearOverInterveningSettings(){
        event(READER,"Main",wall()+8,ACTIVITY_PAUSED);
        event(GAME,"Main",wall()+15,ACTIVITY_RESUMED);
        advance(110);assertTrue(gate.poll(timer,wall()));
        gate.window("com.android.settings","Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        advance(900);gate.window(READER,"Main",wall());assertFalse(gate.fromWindow(timer,wall()));
        event(READER,"Main",wall()+46,ACTIVITY_STOPPED);
        for(int j=0;j<14;j++){advance(220);assertFalse(gate.poll(timer,wall()));}
    }
    @Test public void stoppedSplashCannotKeepBlockingWithNoIncomingResume(){
        open(GAME);assertTrue(gate.poll(timer,wall()));
        event(GAME,"Main",wall()+15,ACTIVITY_PAUSED);
        advance(920);assertFalse(gate.poll(timer,wall()));
        gate.window(GAME,"Main",wall());gate.fromWindow(timer,wall());
        event(GAME,"Main",wall()+40,ACTIVITY_STOPPED);
        for(int j=0;j<14;j++){advance(220);assertFalse(gate.poll(timer,wall()));}
        advance(3000);assertTrue(gate.window(GAME,"Main",wall()));
        assertTrue(gate.poll(timer,wall()));
    }
}
