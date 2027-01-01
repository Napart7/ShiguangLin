package app.shiguanglin.local;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Looper;
import android.os.Process;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowBitmapFactory;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.shadows.ShadowUsageStatsManager;
import org.robolectric.util.ReflectionHelpers;
import static android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Uses the actual service-facing watch path and an attached WindowManager overlay. */
@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk=35,application=Grove.class,shadows=FocusLifecycleTest.Images.class,
        qualifiers="w800dp-h400dp-land")
public class FocusLifecycleTest {
    // The JVM harness has no packaged drawables. Only replace bitmap decoding.
    @Implements(BitmapFactory.class)
    public static class Images extends ShadowBitmapFactory {
        @Implementation public static Bitmap decodeResource(Resources r,int id,BitmapFactory.Options options){
            return Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        }
    }
    private static final String READER="test.reader",GAME="test.game";
    private Grove app;
    private Session timer;

    @Before public void setup(){
        app=(Grove)RuntimeEnvironment.getApplication();
        // The shadow clock advances elapsed time, not the host wall clock.
        // Give all producers and both worker threads the same millisecond.
        app.wallClock=()->1700000000000L+Grove.now();
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(UsageGate.ready(app));
        timer=new Session();timer.mode=Session.DOWN;timer.minutes=25;timer.start=app.wallTime();
        timer.resume(Grove.now(),timer.start,app.boot);
        timer.allowed=Collections.singleton(READER);app.s=timer;
        for(String pkg:new String[]{READER,GAME,"com.android.settings"}){
            ComponentName component=new ComponentName(pkg,pkg+".Main");
            shadowOf(app.getPackageManager()).addActivityIfNotPresent(component).exported=true;
            IntentFilter filter=new IntentFilter(Intent.ACTION_MAIN);
            filter.addCategory(Intent.CATEGORY_LAUNCHER);
            shadowOf(app.getPackageManager()).addIntentFilterForActivity(component,filter);
        }
    }
    private ServiceController<TimerService> manualService;
    @After public void cleanup(){
        if(manualService!=null)manualService.destroy();
        app.stopMonitoring();app.records.close();
    }
    // Drain the independent reader then the UI. No sleeps or elapsed wall-clock
    // assumptions are needed, including on the simulated seven-minute waits.
    private void pumpReader(){
        android.os.Handler worker=ReflectionHelpers.getField(app.monitor,"worker");
        android.os.Handler queries=ReflectionHelpers.getField(app.monitor,"queries");
        shadowOf(worker.getLooper()).idle();
        shadowOf(queries.getLooper()).idle();
        shadowOf(worker.getLooper()).idle();
    }
    private void drain(){
        shadowOf(Looper.getMainLooper()).idle();
        if(app.monitor!=null){pumpReader();pumpReader();}
        shadowOf(Looper.getMainLooper()).idle();
    }
    private void checkNow(){
        if(app.monitor==null && app.s!=null && app.s.monitoring(Grove.now())){
            manualService=Robolectric.buildService(TimerService.class).create();
            startSticky(manualService.get());
        }
        if(app.monitor!=null)app.monitor.request();
        drain();
    }
    private void resumeEvent(String pkg,long delay){
        activityEvent(pkg,delay,ACTIVITY_RESUMED);
    }
    private void activityEvent(String pkg,long delay,int eventType){
        // Advancing the shadow clock also wakes background loopers. Insert
        // the event at its intended tick before that tick's scan can query it.
        android.os.Handler worker=app.monitor==null?null:ReflectionHelpers.getField(app.monitor,"worker");
        if(worker!=null)shadowOf(worker.getLooper()).pause();
        try{
            ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);
            shadowOf(app.getSystemService(UsageStatsManager.class)).addEvent(
                ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(pkg).setClass("Main")
                    .setTimeStamp(app.wallTime()).setEventType(eventType).build());
        }finally{if(worker!=null)shadowOf(worker.getLooper()).unPause();}
    }
    private void open(String pkg,long delay){
        resumeEvent(pkg,delay);checkNow();
    }
    private View attached(){
        drain();
        View root=ReflectionHelpers.getField(app.reminder,"surface");
        assertTrue(app.reminder.visible() && root!=null && root.isAttachedToWindow());
        return root;
    }
    private View detach(){
        View root=attached();
        WindowManager manager=ReflectionHelpers.getField(app.reminder,"manager");
        manager.removeViewImmediate(root);
        assertFalse(root.isAttachedToWindow());
        return root;
    }
    @Test public void switchWhileMainRemainsResumed(){
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create().start().resume();
        Main main=controller.get();
        main.onTopResumedActivityChanged(true);
        long deadline=timer.deadline();
        for(int i=0;i<3;i++){
            main.onTopResumedActivityChanged(false);
            open(READER,500);assertFalse(app.reminder.visible());
            open(GAME,180000);assertTrue(timer.monitoring(Grove.now()));
            View shown=attached();
            main.onTopResumedActivityChanged(false);
            checkNow();assertSame(shown,attached());
            main.onTopResumedActivityChanged(true);
            assertTrue(timer.monitoring(Grove.now()));assertFalse(app.reminder.visible());
        }
        assertEquals(deadline,timer.deadline());
        controller.pause().stop().destroy();
    }
    @Test public void restoredSecondPaneWatchesUntilItBecomesTop(){
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create();
        Main main=controller.get();
        shadowOf(main).setInMultiWindowMode(true);
        controller.start().resume();
        assertTrue(timer.monitoring(Grove.now()));
        assertNotNull(shadowOf(app).getNextStartedService());
        open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,180000);attached();
        main.onTopResumedActivityChanged(true);
        assertFalse(app.reminder.visible());assertTrue(timer.monitoring(Grove.now()));
        controller.pause().stop().destroy();
    }
    @Test public void detachedOverlayIsReplacedOnlyIfStillBlocked(){
        open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,180000);
        View old=detach();checkNow();assertNotSame(old,attached());
        detach();open("com.android.settings",500);assertFalse(app.reminder.visible());
        open(GAME,500);detach();open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,500);detach();
        KeyguardManager keyguard=app.getSystemService(KeyguardManager.class);
        shadowOf(keyguard).setKeyguardLocked(true);checkNow();assertFalse(app.reminder.visible());
        shadowOf(keyguard).setKeyguardLocked(false);open(GAME,500);detach();
        ShadowSettings.setCanDrawOverlays(false);checkNow();assertFalse(app.reminder.visible());
        ShadowSettings.setCanDrawOverlays(true);open(GAME,500);detach();
        ShadowSystemClock.advanceBy(timer.left(Grove.now()),TimeUnit.MILLISECONDS);
        checkNow();assertFalse(app.reminder.visible());
    }
    @Test public void serviceContinuesPollingAcrossNotificationChanges(){
        ServiceController<TimerService> controller=Robolectric.buildService(TimerService.class).create();
        TimerService service=controller.get();
        try{
            assertEquals(Service.START_STICKY,service.onStartCommand(null,0,1));
            Notification initial=shadowOf(service).getLastForegroundNotification();
            assertNotNull(initial);
            NotificationManager manager=app.getSystemService(NotificationManager.class);
            for(int round=0;round<3;round++){
                // Deliver events without requesting a check. The reader must be alive.
                resumeEvent(READER,300);drain();
                assertFalse(app.reminder.visible());
                resumeEvent(GAME,125000);attached();
                assertSame(initial,shadowOf(service).getLastForegroundNotification());
                Notification progress=shadowOf(manager).getNotification(1);
                assertTrue(progress.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("返回时光林"));
            }
            resumeEvent(READER,300);drain();
            assertFalse(app.reminder.visible());assertFalse(shadowOf(service).isForegroundStopped());
        }finally{controller.destroy();}
    }
    private void tick(long delay){ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);drain();}
    private void drainExceptQueries(){
        android.os.Handler worker=ReflectionHelpers.getField(app.monitor,"worker");
        shadowOf(worker.getLooper()).idle();
        shadowOf(Looper.getMainLooper()).idle();
    }
    private void windowAfter(String pkg,long delay){
        ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);
        app.monitor.window(pkg,"Main",app.wallTime());drain();
    }
    @Test public void outgoingSplashCannotStealFocusBeforeTheReaderAnnouncesItsWindow(){
        checkNow();tick(300);
        // No usage events. On API 37 the outgoing app's animation can be
        // announced just after the new reader, before it receives input focus.
        windowAfter(READER,1);windowAfter(GAME,18);tick(80);
        assertFalse(app.reminder.visible());
        windowAfter(READER,160);tick(1200);
        assertFalse(app.reminder.visible());assertEquals(0,app.health.attempts);
    }
    @Test public void windowAloneStillShowsWhenTheFinalTargetIsBlocked(){
        checkNow();tick(300);
        windowAfter(GAME,1);windowAfter(READER,18);
        assertEquals(0,app.health.attempts);
        windowAfter(GAME,280);
        for(int i=0;i<6;i++)windowAfter(GAME,100);
        attached();assertEquals(1,app.health.attempts);
        windowAfter(READER,1);assertFalse(app.reminder.visible());
    }
    @Test public void usageConfirmationDoesNotWaitForTheWindowToSettle(){
        checkNow();tick(300);
        windowAfter(READER,1);windowAfter(GAME,15);
        assertFalse(app.reminder.visible());
        open(GAME,20);View actual=attached();
        tick(800);assertSame(actual,attached());assertEquals(1,app.health.attempts);
    }
    @Test public void missingActivityHistoryCanSettleEvenWhileTheReaderIsBlocked(){
        checkNow();tick(300);
        android.os.Handler queries=ReflectionHelpers.getField(app.monitor,"queries");
        shadowOf(queries.getLooper()).pause();
        try{
            app.monitor.request();drainExceptQueries();
            Object pending=ReflectionHelpers.getField(app.monitor,"pending");assertNotNull(pending);
            app.monitor.window(READER,"Main",app.wallTime());drainExceptQueries();
            ShadowSystemClock.advanceBy(10,TimeUnit.MILLISECONDS);
            app.monitor.window(GAME,"Main",app.wallTime());drainExceptQueries();
            assertFalse(app.reminder.visible());
            ShadowSystemClock.advanceBy(550,TimeUnit.MILLISECONDS);drainExceptQueries();
            assertTrue(app.reminder.visible());assertTrue(app.health.windowAssisted);
            assertSame(pending,ReflectionHelpers.getField(app.monitor,"pending"));
            app.monitor.forgetWindow();drainExceptQueries();assertFalse(app.reminder.visible());
        }finally{shadowOf(queries.getLooper()).unPause();}
        tick(1000);assertFalse(app.reminder.visible());
    }
    @Test public void pendingWindowCannotOutliveTheSignalSourceOrReturn(){
        checkNow();tick(300);
        windowAfter(READER,1);windowAfter(GAME,15);
        app.monitor.forgetWindow();tick(700);
        assertEquals(0,app.health.attempts);
        windowAfter(READER,1);windowAfter(GAME,15);
        app.windowChanged(true);tick(700);
        assertEquals(0,app.health.attempts);
        windowAfter(READER,1);windowAfter(GAME,15);
        ShadowSettings.setCanDrawOverlays(false);tick(700);
        assertEquals(0,app.health.attempts);
        ShadowSettings.setCanDrawOverlays(true);tick(800);
        windowAfter(READER,1);windowAfter(GAME,15);
        FocusHealth health=app.health;
        tick(timer.left(Grove.now()));assertNull(app.monitor);
        assertFalse(app.reminder.visible());assertEquals(0,health.attempts);
    }
    @Test public void instantSwitchDoesNotDependOnAPendingStatsQuery(){
        open(READER,350);
        FocusMonitor monitor=app.monitor;
        android.os.Handler queries=ReflectionHelpers.getField(monitor,"queries");
        shadowOf(queries.getLooper()).pause();
        ShadowSystemClock.advanceBy(300,TimeUnit.MILLISECONDS);
        monitor.request();drainExceptQueries();
        Object pending=ReflectionHelpers.getField(monitor,"pending");assertNotNull(pending);
        for(int delay:new int[]{1,16,50,100,200}){
            ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);
            monitor.window(GAME,"Main",app.wallTime());drainExceptQueries();
            assertTrue("delay="+delay,app.reminder.visible());
            ShadowSystemClock.advanceBy(1,TimeUnit.MILLISECONDS);
            monitor.window(READER,"Main",app.wallTime());drainExceptQueries();
            assertFalse(app.reminder.visible());
            assertSame(pending,ReflectionHelpers.getField(monitor,"pending"));
        }
        ShadowSystemClock.advanceBy(3000,TimeUnit.MILLISECONDS);
        monitor.window(GAME,"Main",app.wallTime());drainExceptQueries();
        assertTrue(app.reminder.visible());
        assertSame(pending,ReflectionHelpers.getField(monitor,"pending"));
        shadowOf(queries.getLooper()).unPause();
        drain();attached();assertTrue(app.health.windowAssisted);
        open("com.android.settings",300);assertFalse(app.reminder.visible());
    }
    @Test public void aSwitchDuringAnOverdueReadIsRecheckedAsSoonAsTheReaderReturns(){
        open(READER,350);
        android.os.Handler queries=ReflectionHelpers.getField(app.monitor,"queries");
        shadowOf(queries.getLooper()).pause();
        try{
            app.monitor.request();drainExceptQueries();
            assertNotNull(ReflectionHelpers.getField(app.monitor,"pending"));
            // Both resumes fall after the end of the in-flight query.
            resumeEvent(READER,40);
            activityEvent(READER,1,android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED);
            resumeEvent(GAME,1);
            ShadowSystemClock.advanceBy(500,TimeUnit.MILLISECONDS);
            drainExceptQueries();assertFalse(app.reminder.visible());
        }finally{shadowOf(queries.getLooper()).unPause();}
        // No more time passes and there is no window event to wake the reader.
        attached();assertEquals(1,app.health.attempts);
        open(READER,300);assertFalse(app.reminder.visible());
    }
    @Test public void samePollReaderToGameSurvivesDelayedTopAndRepeatedChecks(){
        open(READER,400);
        long due=timer.deadline();
        for(int delay:new int[]{0,1,16,50,100,200,250}){
            app.windowChanged(true);
            resumeEvent(READER,50);
            activityEvent(READER,delay,android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED);
            resumeEvent(GAME,0);
            app.topHint();drain();
            tick(220);tick(220);tick(220);
            assertTrue("Missed switch after "+delay+" ms",app.reminder.visible());
            View alert=attached();
            for(int i=0;i<10;i++){tick(220);assertSame(alert,attached());}
            activityEvent(GAME,1,android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED);
            open(READER,250);assertFalse(app.reminder.visible());
        }
        assertEquals(due,timer.deadline());
    }
    @Test public void rapidWindowCanNeverOutliveTimerOrPermission(){
        open(READER,400);
        ShadowSystemClock.advanceBy(50,TimeUnit.MILLISECONDS);
        app.monitor.window(GAME,"Main",app.wallTime());drainExceptQueries();
        assertTrue(app.reminder.visible());
        ShadowSettings.setCanDrawOverlays(false);
        tick(350);assertFalse(app.reminder.visible());
        ShadowSettings.setCanDrawOverlays(true);
        ShadowSystemClock.advanceBy(50,TimeUnit.MILLISECONDS);
        app.monitor.window(GAME,"Main",app.wallTime());drainExceptQueries();
        assertTrue(app.reminder.visible());
        ShadowSystemClock.advanceBy(timer.left(Grove.now()),TimeUnit.MILLISECONDS);
        drain();assertFalse(app.reminder.visible());assertNull(app.monitor);
    }
    private void stayAllowedThenOpenGame(){
        resumeEvent(READER,400);tick(1000);assertFalse(app.reminder.visible());
        tick(420000);assertFalse(app.reminder.visible());
        resumeEvent(GAME,300);tick(1500);tick(1000);
    }
    private void startSticky(TimerService service){assertEquals(Service.START_STICKY,service.onStartCommand(null,0,1));}
    @Test public void startedButNotResumedCannotDisableWatch(){
        app.persist();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            service.get().onStartCommand(new Intent(),0,1);
            stayAllowedThenOpenGame();
            assertNotNull(app.monitor);attached();
        }finally{service.destroy();main.stop().destroy();}
    }
    @Test public void stickyServiceWithStaleForegroundFlag(){
        app.persist();
        app.prefs.edit().putBoolean("watching",false).commit(); // Stored by 1.7.2
        app.s=null;app.reminder.hide();app.onCreate();
        assertNotNull(app.s);assertFalse(app.s.paused);assertTrue(app.s.strict());assertNull(app.listener);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());stayAllowedThenOpenGame();
            assertNotNull(app.monitor);attached();
        }finally{service.destroy();}
    }
    @Test public void serviceStillReadsWhileMainIsInFront(){
        app.persist();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        main.get().onTopResumedActivityChanged(true);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(app.getPackageName(),400);tick(1500);
            assertNotNull(app.monitor);assertTrue(app.health.samples>0);
            assertTrue(timer.monitoring(Grove.now()));assertFalse(app.reminder.visible());
        }finally{service.destroy();main.pause().stop().destroy();}
    }
    @Test public void stickyWithBackgroundFlagIsFine(){
        app.persist();app.s=null;app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{startSticky(service.get());stayAllowedThenOpenGame();assertNotNull(app.monitor);attached();}finally{service.destroy();}
    }
    @Test public void attachedButLocalViewInvisibleCannotReportVisible(){
        open(READER,500);open(GAME,420000);View old=attached();
        assertTrue(old.isShown());old.setVisibility(View.INVISIBLE);
        assertTrue(old.isAttachedToWindow());assertFalse(old.isShown());
        assertFalse("Visible flag must match local root",app.reminder.visible());
    }
    @Test public void attachedButLocalViewInvisibleCanRecoverForOrdinaryGame(){
        open(READER,500);open(GAME,420000);View old=attached();
        old.setVisibility(View.INVISIBLE);assertTrue(old.isAttachedToWindow());assertFalse(old.isShown());
        tick(500);
        assertTrue("Still invisible after the next check",attached().isShown());
    }
    @Test public void actualLongPollingWithoutGapsIsFine(){
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(READER,400);
            drain();FocusMonitor reader=app.monitor;
            for(int i=0;i<2000;i++){
                tick(220);assertSame(reader,app.monitor);assertFalse(app.reminder.visible());
            }
            assertTrue("Reader stopped during a long stay",app.health.samples>=1990);
            assertTrue(app.timerRunning);assertTrue(app.health.longestGap<1000);
            resumeEvent(GAME,50);tick(220);attached();
        }finally{service.destroy();}
    }
    @Test public void systemHiddenWindowWaitsForSystemVisibility(){
        open(READER,500);open(GAME,420000);View old=attached();
        Object impl=old.getParent();
        for(boolean visible:new boolean[]{true,false,true}){
            ReflectionHelpers.callInstanceMethod(impl,"handleAppVisibility",ReflectionHelpers.ClassParameter.from(boolean.class,visible));
            shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
            assertEquals(visible,old.getWindowVisibility()==View.VISIBLE);
            for(int i=0;i<5;i++){tick(220);checkNow();}
            assertSame(old,ReflectionHelpers.getField(app.reminder,"surface"));
            assertEquals(visible,app.reminder.visible());
        }
        open("com.android.settings",300);assertFalse(app.reminder.visible());
    }
    @Test public void restSessionCannotStartWatchingAfterColdRestore(){
        timer.mode=Session.BREAK;app.persist();app.s=null;app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{startSticky(service.get());stayAllowedThenOpenGame();assertNull(app.monitor);assertFalse(app.reminder.visible());}finally{service.destroy();}
    }
    @Test public void restoredPausedSessionCannotStartWatching(){
        timer.paused=true;app.persist();app.s=null;app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{assertEquals(Service.START_NOT_STICKY,service.get().onStartCommand(null,0,1));stayAllowedThenOpenGame();assertNull(app.monitor);assertFalse(app.reminder.visible());}finally{service.destroy();}
    }
    @Test public void foregroundResumeClearsPromptWithoutStartingSecondReader(){
        app.persist();app.s=null;app.onCreate();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        try{main.get().onTopResumedActivityChanged(true);assertNull(app.monitor);assertFalse(app.reminder.visible());}
        finally{main.pause().stop().destroy();}
    }
    @Test public void windowFocusCanDismissButNeverDisarmsTheReader(){
        ActivityController<Main> activity=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            Main main=activity.get();main.onTopResumedActivityChanged(true);
            main.onWindowFocusChanged(false);assertTrue(timer.monitoring(Grove.now()));
            open(READER,2000);open(GAME,180000);attached();
            main.onWindowFocusChanged(true);assertTrue(timer.monitoring(Grove.now()));assertFalse(app.reminder.visible());
        }finally{activity.pause().stop().destroy();}
    }
    @Test public void lateStopCannotClearAnotherWindowsForegroundState(){
        ActivityController<Main> old=Robolectric.buildActivity(Main.class).create().start().resume();
        old.get().onTopResumedActivityChanged(true);
        ActivityController<Main> next=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            next.get().onTopResumedActivityChanged(true);
            old.pause().stop().destroy();assertTrue(timer.monitoring(Grove.now()));assertNotNull(app.listener);
            next.get().onTopResumedActivityChanged(false);
            open(READER,1000);open(GAME,360000);attached();
        }finally{next.pause().stop().destroy();}
    }
    @Test public void serviceNeverDependsOnPersistedWatchingFlag(){
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(READER,1000);tick(500);
            app.prefs.edit().putBoolean("watching",false).commit();app.persist();resumeEvent(GAME,90000);tick(1000);
            assertTrue(timer.monitoring(Grove.now()));attached();
            assertFalse(app.prefs.contains("watching"));
        }finally{service.destroy();}
    }
    @Test public void noDepartureCallbackLongStay(){
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        main.get().onTopResumedActivityChanged(true);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(app.getPackageName(),400);tick(1000);
            stayAllowedThenOpenGame();attached();
        }finally{service.destroy();main.pause().stop().destroy();}
    }
    @Test public void lostCallbackAfterReturn(){
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        startSticky(service.get());stayAllowedThenOpenGame();attached();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        main.get().onTopResumedActivityChanged(true);
        try{
            assertFalse(app.reminder.visible());resumeEvent(app.getPackageName(),100);tick(1000);
            stayAllowedThenOpenGame();attached();
        }finally{service.destroy();main.pause().stop().destroy();}
    }
    @Test public void staleTopAfterApprovedLaunch(){
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        main.get().onTopResumedActivityChanged(true);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());main.get().onWindowFocusChanged(false);
            resumeEvent(READER,400);tick(1000);assertFalse(app.reminder.visible());
            main.get().onTopResumedActivityChanged(true);
            tick(420000);resumeEvent(GAME,300);tick(1000);attached();
        }finally{service.destroy();main.pause().stop().destroy();}
    }
    @Test public void delayedTopWithoutWindowFocusCannotEraseAlreadyOpenedGame(){
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            main.get().onWindowFocusChanged(true);
            open(READER,500);tick(420000);open(GAME,300);attached();
            FocusMonitor reader=app.monitor;int count=app.health.samples;
            tick(100);main.get().onTopResumedActivityChanged(true);
            assertFalse(app.reminder.visible());
            tick(500);attached();assertSame(reader,app.monitor);
            assertTrue(app.health.samples>count);
            tick(300);main.get().onWindowFocusChanged(true);tick(1000);
            assertFalse(app.reminder.visible());
        }finally{main.pause().stop().destroy();}
    }
    @Test public void pickerDismissalFocusCannotEraseInstantHandoff(){
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create().start().resume();
        Main main=controller.get();
        try{
            checkNow();main.onWindowFocusChanged(true);tick(300);
            main.openAllowed(new Intent(Intent.ACTION_MAIN).setClassName(READER,READER+".Main"));
            resumeEvent(READER,30);
            activityEvent(READER,1,android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED);
            resumeEvent(GAME,1);
            // Closing the picker can briefly return focus to its underlying
            // activity before Android delivers the pending pause.
            ShadowSystemClock.advanceBy(20,TimeUnit.MILLISECONDS);
            main.onWindowFocusChanged(true);controller.pause();
            tick(500);attached();tick(3000);attached();
            controller.resume();main.onWindowFocusChanged(true);tick(500);
            assertFalse(app.reminder.visible());
        }finally{
            if(!ReflectionHelpers.<Boolean>getField(main,"resumed"))controller.resume();
            controller.pause().stop().destroy();
        }
    }
    @Test public void singleTopIntentWithoutLeavingMustNotReportMissingTransitions(){
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            checkNow();controller.get().onWindowFocusChanged(true);tick(500);
            // Android pauses and resumes an already visible singleTop activity
            // for a new intent without moving focus to another application.
            controller.pause().newIntent(new Intent(Intent.ACTION_MAIN)).resume();
            for(int i=0;i<30;i++)tick(220);
            assertEquals(FocusHealth.Status.RUNNING,app.health.display(Grove.now()));
            assertEquals(0,app.health.queryErrors);
            open(READER,250);open(GAME,1);attached();
        }finally{controller.pause().stop().destroy();}
    }
    @Test public void realDepartureWithoutEventsStillReportsMissingTransitions(){
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create().start().resume();
        checkNow();controller.get().onWindowFocusChanged(true);tick(500);
        controller.pause().stop();
        try{
            for(int i=0;i<30;i++)tick(220);
            assertEquals(FocusHealth.Status.UNAVAILABLE,app.health.display(Grove.now()));
            assertFalse(app.reminder.visible());
            open(READER,250);open(GAME,1);attached();
            assertEquals(FocusHealth.Status.RUNNING,app.health.display(Grove.now()));
        }finally{controller.destroy();}
    }
    @Test public void recoveringReaderKeepsSessionCounters(){
        open(READER,300);open(GAME,300);attached();
        ShadowSystemClock.advanceBy(1,TimeUnit.MILLISECONDS);
        app.monitor.window(READER,"Main",app.wallTime());drain();
        int changes=app.health.usageChanges,windows=app.health.windowEvents;
        assertTrue(changes>=2);assertTrue(windows>0);
        app.windowChanged(true);app.stopMonitoring();checkNow();tick(300);
        assertEquals(changes,app.health.usageChanges);assertEquals(windows,app.health.windowEvents);
        open(GAME,300);attached();assertEquals(changes+1,app.health.usageChanges);
    }
    private void signal(WindowSignals service,String pkg,String page,int type,long age){
        AccessibilityEvent event=AccessibilityEvent.obtain(type);
        event.setPackageName(pkg);event.setClassName(page);
        event.setEventTime(android.os.SystemClock.uptimeMillis()-age);
        service.onAccessibilityEvent(event);drain();
    }
    @Test public void optionalSignalsOnlyUseNewActivityWindowsInAnAuthorizedSession(){
        open(READER,400);tick(2000);
        ServiceController<WindowSignals> controller=Robolectric.buildService(WindowSignals.class).create();
        WindowSignals service=controller.get();
        int window=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        try{
            service.onServiceConnected();
            // Simulate the user enabling the service. The JVM has no bound
            // system accessibility manager to provide a service description.
            ReflectionHelpers.setField(service,"listening",true);
            signal(service,GAME,"Main",AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,0);
            signal(service,GAME,"Main",window,1600);
            signal(service,GAME,"Main",window,-1);
            signal(service,GAME,"android.widget.Toast",window,0);
            signal(service,app.getPackageName(),"Main",window,0);
            assertFalse(app.reminder.visible());assertEquals(0,app.health.windowEvents);
            signal(service,GAME,"Main",window,0);attached();
            assertEquals(1,app.health.windowEvents);
            tick(10);signal(service,READER,"Main",window,0);
            assertFalse(app.reminder.visible());assertEquals(2,app.health.windowEvents);
            KeyguardManager keyguard=app.getSystemService(KeyguardManager.class);
            shadowOf(keyguard).setKeyguardLocked(true);
            signal(service,GAME,"Main",window,0);
            shadowOf(keyguard).setKeyguardLocked(false);
            ShadowSettings.setCanDrawOverlays(false);
            signal(service,GAME,"Main",window,0);
            ShadowSettings.setCanDrawOverlays(true);
            assertFalse(app.reminder.visible());assertEquals(2,app.health.windowEvents);
            app.stopMonitoring();signal(service,GAME,"Main",window,0);
            assertFalse(app.reminder.visible());assertNull(app.monitor);
        }finally{controller.destroy();}
        assertNull(app.signals);
    }
    @Test public void callbackDuringPendingReadCannotRestoreOldWindow(){
        open(READER,300);assertFalse(app.reminder.visible());
        resumeEvent(GAME,300);
        // Finish a real read but leave its decision pending on the UI queue.
        pumpReader();
        UsageGate gate=ReflectionHelpers.getField(app.monitor,"gate");
        assertTrue(ReflectionHelpers.<Boolean>getField(gate,"ordinary"));
        assertFalse(app.reminder.visible());
        ShadowSystemClock.advanceBy(50,TimeUnit.MILLISECONDS);
        app.windowChanged(true);assertFalse(app.reminder.visible());
        tick(2000);assertFalse("Resume "+ReflectionHelpers.getField(gate,"lastResume")
            +" return "+ReflectionHelpers.getField(gate,"returnedAt")+" wall "+app.wallTime(),app.reminder.visible());
        assertEquals(0,app.health.attempts);
        resumeEvent(READER,500);tick(2500);assertFalse(app.reminder.visible());
        resumeEvent(GAME,300);tick(500);attached();
        app.stopMonitoring();tick(300);assertNull(app.monitor);assertFalse(app.reminder.visible());
    }
    @Test public void duplicateStartRetainsASingleForegroundReader(){
        ServiceController<TimerService> controller=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(controller.get());drain();
            FocusMonitor first=app.monitor;assertNotNull(first);
            for(int i=0;i<10;i++){startSticky(controller.get());tick(220);assertSame(first,app.monitor);}
            stayAllowedThenOpenGame();attached();
            assertEquals(1,app.health.attempts);
            app.s=new Session();app.s.mode=Session.BREAK;app.s.minutes=5;
            app.s.resume(Grove.now(),app.wallTime(),1);
            startSticky(controller.get());tick(1500);assertNull(app.monitor);assertFalse(app.reminder.visible());
            first.request();drain();assertFalse(app.reminder.visible());
        }finally{controller.destroy();}
    }
}
