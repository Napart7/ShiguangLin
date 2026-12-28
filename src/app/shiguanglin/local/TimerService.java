package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.graphics.Color;
import android.Manifest;
import java.util.Random;

public final class TimerService extends Service {
    static final String RUN="clock",DONE="results";
    Grove g;
    AudioTrack noise;
    int playing;
    long notifiedAway;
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
            if(g.s.away!=notifiedAway)startForeground(1,progress(g.s));
            g.reminder.update(g.s);
            int interval=g.s.supervise && g.s.watching && !g.s.locked?350:1000;
            g.handler.postDelayed(this,Math.min(interval,Math.max(10,g.s.deadline()-Grove.now())));
        }
    };
    private Notification progress(Session s){
        notifiedAway=s==null?-1:s.away;
        String title=s==null?"时光林":s.mode==Session.BREAK?"休息中":s.away>=0?"请及时返回，保护树苗":s.tag+" · 专注中";
        Notification.Builder b=notification(this,RUN,title).setOnlyAlertOnce(true).setOngoing(true)
             .setCategory(Notification.CATEGORY_STOPWATCH);
        if(s!=null){
            boolean down=s.mode!=Session.UP || s.away>=0;
            long diff=down?s.deadline()-Grove.now():-s.elapsed(Grove.now());
            b.setUsesChronometer(true).setChronometerCountDown(down).setWhen(System.currentTimeMillis()+diff);
        }
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    @Override public int onStartCommand(Intent i,int flags,int id){
        Session s=g.s;
        startForeground(1,progress(s));
        if(s==null || s.paused || g.check()){stopSelf();return START_NOT_STICKY;}
        sound(s.mode==Session.BREAK?0:g.prefs.getInt("sound",0));
        g.handler.removeCallbacks(tick);
        g.handler.post(tick);
        return START_STICKY;
    }
    // Looped, filtered random noise. No audio files or network resources.
    void sound(int kind){
        if(kind==playing)return;
        if(noise!=null){noise.release();noise=null;}
        playing=kind;
        if(kind==0)return;
        try{
            int rate=22050,n=rate*12;
            short[] samples=new short[n];
            Random random=new Random(7041);
            double low=0,slow=0;
            for(int j=0;j<n;j++){
                double t=2*Math.PI*j/n;
                double x=random.nextDouble()*2-1;
                low+=.165*(x-low);slow+=.025*(low-slow);
                double val=kind==1?(x*.23+low*.5+slow*.35):
                  kind==2?(low*.38+slow*1.8)*(.74+.18*Math.sin(3*t)+.08*Math.sin(7*t)):
                    (low*.71+slow*2.1)*Math.pow(.62+.37*Math.cos(2*t+.5*Math.sin(t)),2);
                samples[j]=(short)(val*11500*Math.min(1,Math.min(j,n-j)/80.0));
            }
            noise=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(rate).build())
                .setBufferSizeInBytes(n*2).setTransferMode(AudioTrack.MODE_STATIC).build();
            noise.write(samples,0,n);noise.setLoopPoints(0,n,-1);noise.play();
        }catch(RuntimeException ex){sound(0);}
    }
    @Override public void onDestroy(){
        g.handler.removeCallbacks(tick);g.reminder.hide();sound(0);
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
