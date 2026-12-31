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
}
