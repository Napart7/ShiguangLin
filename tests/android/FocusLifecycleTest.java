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
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        ShadowSettings.setCanDrawOverlays(true);
        assertTrue(UsageGate.ready(app));
        timer=new Session();timer.mode=Session.DOWN;timer.minutes=25;timer.start=System.currentTimeMillis();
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
    @After public void cleanup(){app.reminder.hide();}
    private void resumeEvent(String pkg,long delay){
        ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);
        shadowOf(app.getSystemService(UsageStatsManager.class)).addEvent(
            ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(pkg).setClass("Main")
                .setTimeStamp(System.currentTimeMillis()).setEventType(ACTIVITY_RESUMED).build());
    }
    private void open(String pkg,long delay){
        resumeEvent(pkg,delay);app.watch();
    }
    private View attached(){
        shadowOf(Looper.getMainLooper()).idle();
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
            open(GAME,180000);assertTrue(timer.watching);
            View shown=attached();
            main.onTopResumedActivityChanged(false);
            app.watch();assertSame(shown,attached());
            main.onTopResumedActivityChanged(true);
            assertFalse(timer.watching);assertFalse(app.reminder.visible());
        }
        assertEquals(deadline,timer.deadline());
        controller.pause().stop().destroy();
    }
    @Test public void restoredSecondPaneWatchesUntilItBecomesTop(){
        timer.watching=true;
        ActivityController<Main> controller=Robolectric.buildActivity(Main.class).create();
        Main main=controller.get();
        shadowOf(main).setInMultiWindowMode(true);
        controller.start().resume();
        assertTrue(timer.watching);
        assertNotNull(shadowOf(app).getNextStartedService());
        open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,180000);attached();
        main.onTopResumedActivityChanged(true);
        assertFalse(app.reminder.visible());assertFalse(timer.watching);
        controller.pause().stop().destroy();
    }
    @Test public void detachedOverlayIsReplacedOnlyIfStillBlocked(){
        timer.watching=true;
        open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,180000);
        View old=detach();app.watch();assertNotSame(old,attached());
        detach();open("com.android.settings",500);assertFalse(app.reminder.visible());
        open(GAME,500);detach();open(READER,500);assertFalse(app.reminder.visible());
        open(GAME,500);detach();
        KeyguardManager keyguard=app.getSystemService(KeyguardManager.class);
        shadowOf(keyguard).setKeyguardLocked(true);app.watch();assertFalse(app.reminder.visible());
        shadowOf(keyguard).setKeyguardLocked(false);open(GAME,500);detach();
        ShadowSettings.setCanDrawOverlays(false);app.watch();assertFalse(app.reminder.visible());
        ShadowSettings.setCanDrawOverlays(true);open(GAME,500);detach();
        ShadowSystemClock.advanceBy(timer.left(Grove.now()),TimeUnit.MILLISECONDS);
        app.watch();assertFalse(app.reminder.visible());
    }
    @Test public void serviceContinuesPollingAcrossNotificationChanges(){
        timer.watching=true;
        ServiceController<TimerService> controller=Robolectric.buildService(TimerService.class).create();
        TimerService service=controller.get();
        try{
            assertEquals(Service.START_STICKY,service.onStartCommand(null,0,1));
            Notification initial=shadowOf(service).getLastForegroundNotification();
            assertNotNull(initial);
            NotificationManager manager=app.getSystemService(NotificationManager.class);
            for(int round=0;round<3;round++){
                // Deliver events without calling watch(). The scheduled tick must be alive.
                resumeEvent(READER,300);shadowOf(Looper.getMainLooper()).idle();
                assertFalse(app.reminder.visible());
                resumeEvent(GAME,125000);attached();
                assertSame(initial,shadowOf(service).getLastForegroundNotification());
                Notification progress=shadowOf(manager).getNotification(1);
                assertTrue(progress.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("返回时光林"));
            }
            resumeEvent(READER,300);shadowOf(Looper.getMainLooper()).idle();
            assertFalse(app.reminder.visible());assertFalse(shadowOf(service).isForegroundStopped());
        }finally{controller.destroy();}
    }
    private void tick(long delay){ShadowSystemClock.advanceBy(delay,TimeUnit.MILLISECONDS);shadowOf(Looper.getMainLooper()).idle();}
    private void stayAllowedThenOpenGame(){
        resumeEvent(READER,400);tick(1000);assertFalse(app.reminder.visible());
        tick(420000);assertFalse(app.reminder.visible());
        resumeEvent(GAME,300);tick(1500);tick(1000);
    }
    private void startSticky(TimerService service){assertEquals(Service.START_STICKY,service.onStartCommand(null,0,1));}
    @Test public void startedButNotResumedCannotDisableWatch(){
        timer.watching=true;app.persist();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            service.get().onStartCommand(new Intent(),0,1);
            stayAllowedThenOpenGame();
            assertTrue("Main merely started below another activity",timer.watching);attached();
        }finally{service.destroy();main.stop().destroy();}
    }
    @Test public void stickyServiceWithStaleForegroundFlag(){
        timer.watching=false;app.persist();
        app.prefs.edit().putBoolean("watching",false).commit(); // Stored by 1.7.2
        app.s=null;app.reminder.hide();app.gate.reset();app.onCreate();
        assertNotNull(app.s);assertFalse(app.s.paused);assertTrue(app.s.strict());assertNull(app.listener);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());stayAllowedThenOpenGame();
            assertTrue("Restored session with no resumed activity did not start watching",app.s.watching);attached();
        }finally{service.destroy();}
    }
    @Test public void stickyWhileMainReallyResumedStaysUnarmed(){
        timer.watching=false;app.persist();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        main.get().onTopResumedActivityChanged(true);
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(app.getPackageName(),400);tick(1500);
            assertFalse(timer.watching);assertFalse(app.reminder.visible());
        }finally{service.destroy();main.pause().stop().destroy();}
    }
    @Test public void stickyWithBackgroundFlagIsFine(){
        timer.watching=true;app.persist();app.s=null;app.gate.reset();app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{startSticky(service.get());stayAllowedThenOpenGame();assertTrue(app.s.watching);attached();}finally{service.destroy();}
    }
    @Test public void attachedButLocalViewInvisibleCannotReportVisible(){
        timer.watching=true;open(READER,500);open(GAME,420000);View old=attached();
        assertTrue(old.isShown());old.setVisibility(View.INVISIBLE);tick(500);
        assertTrue(old.isAttachedToWindow());assertFalse(old.isShown());
        assertFalse("Visible flag must match local root",app.reminder.visible());
    }
    @Test public void attachedButLocalViewInvisibleCanRecoverForOrdinaryGame(){
        timer.watching=true;open(READER,500);open(GAME,420000);View old=attached();
        old.setVisibility(View.INVISIBLE);tick(500);assertTrue(old.isAttachedToWindow());assertFalse(old.isShown());
        for(int i=0;i<15;i++){tick(240);app.watch();}
        assertTrue("Still invisible after 3.6s",attached().isShown());
    }
    @Test public void actualLongPollingWithoutGapsIsFine(){
        timer.watching=true;
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(READER,400);
            for(int i=0;i<2000;i++){tick(220);assertFalse(app.reminder.visible());}
            resumeEvent(GAME,50);tick(220);attached();
        }finally{service.destroy();}
    }
    @Test public void systemHiddenWindowWaitsForSystemVisibility(){
        timer.watching=true;open(READER,500);open(GAME,420000);View old=attached();
        Object impl=old.getParent();
        for(boolean visible:new boolean[]{true,false,true}){
            ReflectionHelpers.callInstanceMethod(impl,"handleAppVisibility",ReflectionHelpers.ClassParameter.from(boolean.class,visible));
            shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
            assertEquals(visible,old.getWindowVisibility()==View.VISIBLE);
            for(int i=0;i<5;i++){tick(220);app.watch();}
            assertSame(old,ReflectionHelpers.getField(app.reminder,"surface"));
            assertEquals(visible,app.reminder.visible());
        }
        open("com.android.settings",300);assertFalse(app.reminder.visible());
    }
    @Test public void restSessionCannotStartWatchingAfterColdRestore(){
        timer.watching=false;timer.mode=Session.BREAK;app.persist();app.s=null;app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{startSticky(service.get());stayAllowedThenOpenGame();assertFalse(app.s.watching);assertFalse(app.reminder.visible());}finally{service.destroy();}
    }
    @Test public void restoredPausedSessionCannotStartWatching(){
        timer.watching=false;timer.paused=true;app.persist();app.s=null;app.onCreate();
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{assertEquals(Service.START_NOT_STICKY,service.get().onStartCommand(null,0,1));stayAllowedThenOpenGame();assertFalse(app.s.watching);assertFalse(app.reminder.visible());}finally{service.destroy();}
    }
    @Test public void foregroundResumeImmediatelyClearsRestoredWatch(){
        timer.watching=false;app.persist();app.s=null;app.onCreate();
        ActivityController<Main> main=Robolectric.buildActivity(Main.class).create().start().resume();
        try{main.get().onTopResumedActivityChanged(true);assertFalse(app.s.watching);assertFalse(app.reminder.visible());}
        finally{main.pause().stop().destroy();}
    }
    @Test public void aWindowFocusChangeAloneCanArmAndDisarmTheWatcher(){
        ActivityController<Main> activity=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            Main main=activity.get();main.onTopResumedActivityChanged(true);
            main.onWindowFocusChanged(false);assertTrue(timer.watching);
            open(READER,2000);open(GAME,180000);attached();
            main.onWindowFocusChanged(true);assertFalse(timer.watching);assertFalse(app.reminder.visible());
        }finally{activity.pause().stop().destroy();}
    }
    @Test public void lateStopCannotClearAnotherWindowsForegroundState(){
        ActivityController<Main> old=Robolectric.buildActivity(Main.class).create().start().resume();
        old.get().onTopResumedActivityChanged(true);
        ActivityController<Main> next=Robolectric.buildActivity(Main.class).create().start().resume();
        try{
            next.get().onTopResumedActivityChanged(true);
            old.pause().stop().destroy();assertFalse(timer.watching);assertNotNull(app.listener);
            next.get().onTopResumedActivityChanged(false);
            open(READER,1000);open(GAME,360000);attached();
        }finally{next.pause().stop().destroy();}
    }
    @Test public void serviceTickRepairsLostWatchWithoutAnotherCallback(){
        ServiceController<TimerService> service=Robolectric.buildService(TimerService.class).create();
        try{
            startSticky(service.get());resumeEvent(READER,1000);tick(500);
            timer.watching=false;resumeEvent(GAME,90000);tick(1000);
            assertTrue(timer.watching);attached();
            assertFalse(app.prefs.contains("watching"));
        }finally{service.destroy();}
    }
}
