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
            g.handler.postDelayed(this,Math.min(750,Math.max(10,g.s.deadline()-Grove.now())));
            updateNotification();
        }
    };
    private void updateNotification(){
        if(!g.timerRunning || g.s==null || g.s.paused)return;
        if(blocked!=g.reminder.visible() || status!=g.health.display(Grove.now())){
            try{getSystemService(NotificationManager.class).notify(1,progress(g.s));}
            catch(SecurityException denied){/* Notification permission is optional. */}
        }
    }
    private FocusHealth.Status status;
    private Notification progress(Session s){
        blocked=g.reminder.visible();status=g.health.display(Grove.now());
        String title=s==null?"时光林":s.mode==Session.BREAK?"休息中":blocked?"严格专注 · 返回时光林":s.tag+" · 专注中";
        Notification.Builder b=notification(this,RUN,title).setOnlyAlertOnce(true).setOngoing(true)
             .setCategory(Notification.CATEGORY_STOPWATCH);
        if(s!=null && s.strict()){
            String text=status==FocusHealth.Status.PERMISSION?"监管权限已失效，点此重新授权":
                status==FocusHealth.Status.ASLEEP?"屏幕锁定，解锁后恢复检查":
                status==FocusHealth.Status.STARTING?"正在检查前台监管状态":
                status==FocusHealth.Status.STALLED?"前台检查超时，点此自检":
                status==FocusHealth.Status.UNAVAILABLE?"暂未获取应用切换信息，点此自检":
                blocked?"点击返回时光林，计时仍在继续":"前台监管中 · 仅允许白名单应用";
            b.setContentText(text);
        }
        if(s!=null){
            boolean down=s.mode!=Session.UP;
            long diff=down?s.deadline()-Grove.now():-s.elapsed(Grove.now());
            b.setUsesChronometer(true).setChronometerCountDown(down).setWhen(g.wallTime()+diff);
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
        g.supervise(s,this::updateNotification);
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
        g.timerRunning=false;g.stopMonitoring();
        g.handler.removeCallbacks(tick);sound(0);
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
