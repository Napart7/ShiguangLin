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
    final UsageGate gate=new UsageGate(this);
    final FocusReminder reminder=new FocusReminder(this);
    int boot;
    Runnable listener;
    final Handler handler=new Handler(Looper.getMainLooper());
    static long now(){return SystemClock.elapsedRealtime();}
    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("grove",MODE_PRIVATE);
        records=new Records(this);
        boot=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,0);
        TimerService.channels(this);
        if(prefs.getBoolean("active",false)){
            s=new Session();
            s.start=prefs.getLong("start",0);s.mark=prefs.getLong("mark",0);
            s.wall=prefs.getLong("wall",0);s.base=prefs.getLong("base",0);
            s.away=prefs.getLong("away",-1);s.boot=prefs.getInt("boot",0);
            s.minutes=prefs.getInt("duration",25);s.mode=prefs.getInt("mode",1);
            s.species=prefs.getInt("type",0);s.tag=prefs.getString("label","学习");
            s.note=prefs.getString("memo","");s.strict=prefs.getBoolean("deep",false);
            s.paused=prefs.getBoolean("paused",false);
            s.allowed=prefs.getStringSet("sessionApps",Collections.emptySet());
            s.supervise=s.strict && prefs.getBoolean("sessionReminder",false);
            s.watching=s.strict && (s.supervise || !s.allowed.isEmpty()) && prefs.getBoolean("watching",false);
            s.permitted=prefs.getBoolean("permitted",false);
            s.locked=prefs.getBoolean("locked",false);
            s.restore(now(),System.currentTimeMillis(),boot);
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
            .putLong("wall",s.wall).putLong("base",s.base).putLong("away",s.away)
            .putInt("boot",s.boot).putInt("duration",s.minutes).putInt("mode",s.mode)
            .putInt("type",s.species).putString("label",s.tag).putString("memo",s.note)
            .putStringSet("sessionApps",s.allowed).putBoolean("watching",s.watching)
            .putBoolean("sessionReminder",s.supervise)
            .putBoolean("permitted",s.permitted).putBoolean("locked",s.locked)
            .putBoolean("deep",s.strict).putBoolean("paused",s.paused).commit();
    }
    void begin(int mode){
        if(s!=null)return;
        s=new Session();
        s.start=System.currentTimeMillis();
        s.mode=mode;
        s.minutes=mode==Session.BREAK?prefs.getInt("break",5):prefs.getInt("minutes",25);
        s.species=prefs.getInt("species",0);s.tag=tag();
        s.strict=mode!=Session.BREAK && prefs.getBoolean("strict",false);
        if(s.strict)s.allowed=new HashSet<>(allowedApps());
        s.supervise=s.strict && prefs.getBoolean("supervise",false)
            && UsageGate.granted(this) && Settings.canDrawOverlays(this);
        s.resume(now(),s.start,boot);
        prefs.edit().remove("result").apply();
        getSystemService(NotificationManager.class).cancel(2);
        changed();
    }
    void toggle(){
        if(s==null || s.strict || check())return;
        if(s.paused)s.resume(now(),System.currentTimeMillis(),boot);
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
            try{startForegroundService(i);}catch(IllegalStateException ignored){}
        }else stopService(i);
    }
    void foreground(boolean yes){
        if(yes)reminder.hide();
        if(s==null || check())return;
        if(s.strict && !s.paused){
            if(!yes)gate.enter(s,now());
            else{
                s.watching=false;s.permitted=false;s.locked=false;
                gate.reset();s.resetDeparture();
            }
            persist();
        }
        schedule();refreshService();
    }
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
        if(s.watching){
            long away=s.away;
            boolean locked=s.locked,supervised=s.supervise;
            gate.poll(s,now());
            if(supervised && !s.supervise)reminder.hide();
            if(s.away!=away || s.locked!=locked || s.supervise!=supervised){
                persist();schedule();
            }
        }
        if(now()<s.deadline())return false;
        finish(!s.failed(),true);
        return true;
    }
    void finish(boolean ok,boolean automatic){
        if(s==null)return;
        reminder.hide();
        gate.reset();
        boolean rest=s.mode==Session.BREAK;
        Entry e=s.record(automatic?s.deadline():now(),ok);
        if(!rest)records.put(e);
        s=null;
        String message=rest?"休息结束":ok?"种下了一棵"+TREES[e.species]:"树苗枯萎了";
        prefs.edit().putBoolean("active",false).remove("sessionApps").remove("watching").remove("sessionReminder")
            .remove("permitted").remove("locked").putString("result",rest&&!automatic?"":message)
            .putBoolean("won",!rest&&ok).putBoolean("rested",rest)
            .putLong("resultStart",e.start).putInt("last",e.seconds).putString("memo","").commit();
        schedule();
        stopService(new Intent(this,TimerService.class));
        if(automatic)TimerService.alert(this,message);
        notifyView();
    }
}
