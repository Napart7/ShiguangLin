package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.graphics.Color;
public final class TimerService extends Service {
    static final String RUN="clock",DONE="results";
    Grove g;
    private MediaPlayer ambient;
    int playing;
    boolean blocked;
    static void channels(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        NotificationChannel run=new NotificationChannel(RUN,"计时进度",NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);run.setSound(null,null);
        n.createNotificationChannel(run);
        NotificationChannel done=new NotificationChannel(DONE,"结束提醒",NotificationManager.IMPORTANCE_HIGH);
        done.enableVibration(true);n.createNotificationChannel(done);
    }
    static Notification.Builder notification(Context c,String channel,String title){
        Intent open=new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return new Notification.Builder(c,channel).setSmallIcon(R.drawable.sprout).setColor(Color.rgb(32,113,79))
            .setContentTitle(title).setContentIntent(PendingIntent.getActivity(c,2,open,PendingIntent.FLAG_IMMUTABLE));
    }
    static void alert(Grove g,String text){
        NotificationManager nm=g.getSystemService(NotificationManager.class);
        if(nm.areNotificationsEnabled()){
            nm.notify(2,notification(g,DONE,text).setContentText("点击查看时光林").setAutoCancel(true).build());
        }else if(g.prefs.getBoolean("haptic",true)){
            g.getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(320,VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();g=(Grove)getApplication();}
    private final Runnable tick=new Runnable(){
        public void run(){
            if(g.s==null || g.s.paused || g.check()){stopSelf();return;}
            g.syncWatching();
            int interval=g.s.watching && g.watch()?220:750;
            g.handler.postDelayed(this,Math.min(interval,Math.max(10,g.s.deadline()-Grove.now())));
            // The service is already in the foreground. Refresh its text without
            // asking Android to start it again from the background.
            if(blocked!=g.reminder.visible()){
                try{getSystemService(NotificationManager.class).notify(1,progress(g.s));}
                catch(SecurityException denied){/* A notification is optional for supervision. */}
            }
        }
    };
    private Notification progress(Session s){
        blocked=g.reminder.visible();
        String title=s==null?"时光林":s.mode==Session.BREAK?"休息中":blocked?"严格专注 · 返回时光林":s.tag+" · 专注中";
        Notification.Builder b=notification(this,RUN,title).setOnlyAlertOnce(true).setOngoing(true)
             .setCategory(Notification.CATEGORY_STOPWATCH);
        if(s!=null){
            boolean down=s.mode!=Session.UP;
            long diff=down?s.deadline()-Grove.now():-s.elapsed(Grove.now());
            b.setUsesChronometer(true).setChronometerCountDown(down).setWhen(System.currentTimeMillis()+diff);
        }
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    @Override public int onStartCommand(Intent i,int flags,int id){
        Session s=g.s;
        try{startForeground(1,progress(s));}
        catch(IllegalStateException|SecurityException denied){
            stopSelf();g.notifyView();return START_NOT_STICKY;
        }
        if(s==null || s.paused || g.check()){stopSelf();return START_NOT_STICKY;}
        g.timerRunning=true;
        g.syncWatching();
        sound(s.mode==Session.BREAK?0:g.prefs.getInt("sound",0));
        g.handler.removeCallbacks(tick);
        g.handler.post(tick);
        return START_STICKY;
    }
    void sound(int kind){
        if(kind==playing)return;
        if(ambient!=null){
            ambient.release();
            ambient=null;
        }
        playing=0;
        int resource=kind==1?R.raw.drizzle:kind==2?R.raw.pines:kind==3?R.raw.ocean:0;
        if(resource==0)return;
        try{
            ambient=MediaPlayer.create(this,resource);
            if(ambient==null)return;
            playing=kind;
            ambient.setLooping(true);
            ambient.setOnErrorListener((player,what,extra)->{
                if(player==ambient)sound(0);
                return true;
            });
            ambient.start();
        }catch(RuntimeException ex){sound(0);}
    }
    @Override public void onDestroy(){
        g.timerRunning=false;g.health.suspend();
        g.handler.removeCallbacks(tick);g.reminder.hide();sound(0);
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
