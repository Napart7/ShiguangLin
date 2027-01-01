package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.util.*;
import org.json.*;

public final class Grove extends Application {
    // Species are stored by index in SQLite and backups. Append new varieties at the end.
    static final String[] TREES={"青栎","山樱","雪松","红枫","银杏","蓝花楹","苹果树","白桦",
        "青丝垂柳","朱砂梅","紫藤花树","海风椰树","蜜橘","凤凰木","迎客松","金秋落叶松",
        "初雪冷杉","星月桂","灯火树屋","云鲸树"};
    static final String[] SOUNDS={"安静","细雨","松涛","海浪"};
    static final String[] TAGS={"学习","工作","阅读","运动","冥想","其他"};
    SharedPreferences prefs;
    Records records;
    Art art;
    Session s;
    final FocusReminder reminder=new FocusReminder(this);
    int boot;
    Runnable listener;
    // Only TimerService starts a reader. Window changes are hints, never
    // switches that can disable checks for the rest of a session.
    FocusMonitor monitor;
    WindowSignals signals;
    private long returnedAt;
    boolean timerRunning;
    FocusHealth health=new FocusHealth(false);
    final Handler handler=new Handler(Looper.getMainLooper());
    // UsageEvents uses wall time. Deadlines use elapsed time and survive clock changes.
    java.util.function.LongSupplier wallClock=System::currentTimeMillis;
    long wallTime(){return wallClock.getAsLong();}
    static long now(){return SystemClock.elapsedRealtime();}
    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("grove",MODE_PRIVATE);
        records=new Records(this);
        boot=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,0);
        TimerService.channels(this);
        if(prefs.getBoolean("active",false)){
            s=new Session();health=new FocusHealth(true);
            s.start=prefs.getLong("start",0);s.mark=prefs.getLong("mark",0);
            s.wall=prefs.getLong("wall",0);s.base=prefs.getLong("base",0);
            s.boot=prefs.getInt("boot",0);
            s.minutes=prefs.getInt("duration",25);s.mode=prefs.getInt("mode",1);
            s.species=prefs.getInt("type",0);s.tag=prefs.getString("label","学习");
            s.note=prefs.getString("memo","");
            s.paused=prefs.getBoolean("paused",false);
            s.allowed=prefs.getStringSet("sessionApps",Collections.emptySet());
            s.restore(now(),wallTime(),boot);
            persist();
        }
    }
    List<String> tags(){
        List<String> list=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(prefs.getString("tags","[]"));
            for(int i=0;i<a.length();i++)list.add(a.getString(i));
        }catch(JSONException ignored){}
        if(list.isEmpty())Collections.addAll(list,TAGS);
        return list;
    }
    String tag(){return prefs.getString("tag","学习");}
    Set<String> allowedApps(){return prefs.getStringSet("allowedApps",Collections.emptySet());}
    void persist(){
        prefs.edit().putBoolean("active",true).putLong("start",s.start).putLong("mark",s.mark)
            .putLong("wall",s.wall).putLong("base",s.base)
            .putInt("boot",s.boot).putInt("duration",s.minutes).putInt("mode",s.mode)
            .putInt("type",s.species).putString("label",s.tag).putString("memo",s.note)
            .putStringSet("sessionApps",s.allowed).remove("watching")
            .putBoolean("paused",s.paused).commit();
    }
    void begin(int mode){
        if(s!=null || (mode!=Session.BREAK && !UsageGate.ready(this)))return;
        s=new Session();health=new FocusHealth(false);
        s.start=wallTime();
        s.mode=mode;
        s.minutes=mode==Session.BREAK?prefs.getInt("break",5):prefs.getInt("minutes",25);
        s.species=prefs.getInt("species",0);s.tag=tag();
        if(s.strict())s.allowed=new HashSet<>(allowedApps());
        s.resume(now(),s.start,boot);
        prefs.edit().remove("result").apply();
        getSystemService(NotificationManager.class).cancel(2);
        changed();
    }
    void toggle(){
        // Only a break or a paused timer carried over from an older version may resume.
        if(s==null || (s.strict() && (!s.paused || !UsageGate.ready(this))) || check())return;
        if(s.paused)s.resume(now(),wallTime(),boot);
        else s.pause(now());
        changed();
    }
    void changed(){
        persist();schedule();refreshService();notifyView();
    }
    void notifyView(){if(listener!=null)handler.post(listener);}
    void refreshService(){
        Intent i=new Intent(this,TimerService.class);
        if(s!=null && !s.paused) {
            try{startForegroundService(i);}
            catch(IllegalStateException|SecurityException denied){notifyView();}
        }else stopService(i);
    }
    void windowChanged(boolean here){
        if(s==null || !s.monitoring(now()))return;
        if(here){
            returnedAt=wallTime();
            reminder.hide();health.returned();
            if(monitor!=null)monitor.returned(returnedAt);
        }else if(monitor!=null)monitor.request();
    }
    // Top-resumed can arrive late, after another app has already opened.
    // Yield the overlay for a possible return, but don't discard activity
    // history unless our actual window receives focus.
    void topHint(){
        if(s==null || !s.monitoring(now()))return;
        reminder.hide();
        if(monitor!=null)monitor.topHint();
    }
    void recoverMonitor(){
        if(s==null || !s.monitoring(now()))return;
        if(monitor!=null && health.stale(now()))stopMonitoring();
        refreshService();
    }
    void supervise(Session timer,Runnable changed){
        if(!timer.monitoring(now())){stopMonitoring();return;}
        if(monitor!=null && monitor.session==timer){
            monitor.request();return;
        }
        stopMonitoring();
        monitor=new FocusMonitor(this,timer,changed);
        monitor.start(returnedAt);
        syncSignals();
    }
    void stopMonitoring(){
        if(monitor!=null){monitor.close();monitor=null;}
        reminder.hide();health.suspend();
        syncSignals();
    }
    void syncSignals(){if(signals!=null)signals.sync();}
    void schedule(){
        AlarmManager am=getSystemService(AlarmManager.class);
        PendingIntent intent=PendingIntent.getBroadcast(this,1,new Intent(this,Deadline.class),PendingIntent.FLAG_IMMUTABLE);
        am.cancel(intent);
        if(s==null || s.paused)return;
        try{
            if(Build.VERSION.SDK_INT<31 || am.canScheduleExactAlarms()){
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,s.deadline(),intent);return;
            }
        }catch(SecurityException ignored){}
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,s.deadline(),intent);
    }
    boolean check(){
        if(s==null || s.paused)return false;
        if(now()<s.deadline())return false;
        finish(true,true);
        return true;
    }
    void finish(boolean ok,boolean automatic){
        if(s==null)return;
        stopMonitoring();returnedAt=0;
        boolean rest=s.mode==Session.BREAK;
        Entry e=s.record(automatic?s.deadline():now(),ok);
        if(!rest)records.put(e);
        s=null;health=new FocusHealth(false);
        String message=rest?"休息结束":ok?"种下了一棵"+TREES[e.species]:"树苗枯萎了";
        prefs.edit().putBoolean("active",false).remove("sessionApps").remove("watching").putString("result",rest&&!automatic?"":message)
            .putBoolean("won",!rest&&ok).putBoolean("rested",rest)
            .putLong("resultStart",e.start).putInt("last",e.seconds).putString("memo","").commit();
        schedule();
        stopService(new Intent(this,TimerService.class));
        if(automatic)TimerService.alert(this,message);
        notifyView();
    }
}
