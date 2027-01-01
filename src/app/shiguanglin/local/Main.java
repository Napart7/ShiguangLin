package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.JSONArray;

public final class Main extends Pages {
    Art.Dial dial;
    TextView timer,watchState;
    int minutes,tab;
    boolean up,visible;
    private boolean resumed;
    private long pausedAt;
    private final Runnable refreshListener=this::refresh;
    long lastDay;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        initRoot(false);
        if(g.art==null)g.art=new Art(this);art=g.art;
        minutes=p.getInt("minutes",25);up=p.getBoolean("up",false);
        if(saved!=null){tab=saved.getInt("tab");period=saved.getInt("period");offset=saved.getInt("offset");page=saved.getInt("page");}
        if(saved!=null)permissionReturn=saved.getInt("permissionReturn",-1);
    }
    @Override public void onSaveInstanceState(Bundle b){
        b.putInt("permissionReturn",permissionReturn);
        b.putInt("page",page);
        b.putInt("tab",tab);b.putInt("period",period);b.putInt("offset",offset);super.onSaveInstanceState(b);
    }
    @Override protected void onStart(){
        super.onStart();visible=true;
        // Re-arm the deadline on return, but leave a running reader alone.
        if(g.s!=null && !g.check()){
            g.schedule();
            if(!g.timerRunning || (g.s.strict() && g.monitor==null))g.refreshService();
        }
        g.listener=refreshListener;refresh();g.handler.post(tick);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;launchingUntil=pausedAt=0;
        if(Build.VERSION.SDK_INT<29 || hasWindowFocus())g.topHint();
        else g.windowChanged(false);
        if(visible && g.s!=null && g.s.strict()){g.syncSignals();refresh();}
        else if(visible && tab==3)refresh();
        if(permissionReturn>=0){
            int mode=permissionReturn;permissionReturn=-1;supervision(mode);
        }
    }
    @Override public void onTopResumedActivityChanged(boolean isTop){
        if(Build.VERSION.SDK_INT>=29)super.onTopResumedActivityChanged(isTop);
        if(resumed){
            if(isTop)g.topHint();
            else g.windowChanged(false);
        }
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!resumed || (!focused && dialog!=null && dialog.isShowing()))return;
        if(focused && Grove.now()<launchingUntil){g.topHint();return;}
        g.windowChanged(focused);
    }
    @Override protected void onPause(){
        resumed=false;pausedAt=g.wallTime();
        g.windowChanged(false);
        super.onPause();
    }
    @Override protected void onStop(){
        visible=false;g.handler.removeCallbacks(tick);
        // A singleTop intent can pause/resume the timer without a real app
        // change. Only diagnose a missing transition after the page leaves.
        if(pausedAt>0 && g.monitor!=null && !isChangingConfigurations())g.monitor.departed(pausedAt);
        pausedAt=0;
        if(g.listener==refreshListener)g.listener=null;
        g.windowChanged(false);
        super.onStop();
    }
    @Override protected void onDestroy(){close();super.onDestroy();}
    @Override public void onBackPressed(){
        if(g.s!=null){
            if(g.s.strict())giveUp();else moveTaskToBack(true);
        }else if(tab!=0){tab=0;refresh();}else super.onBackPressed();
    }
    final Runnable tick=new Runnable(){
        public void run(){
            if(!visible)return;
            if(!g.check() && g.s!=null)updateTime();
            if(g.s==null && lastDay!=LocalDate.now().toEpochDay())refresh();
            g.handler.postDelayed(this,g.s!=null?250:1500);
        }
    };
    void refresh(){
        if(!visible || isFinishing())return;
        boolean running=g.s!=null;
        lastDay=LocalDate.now().toEpochDay();
        root.removeAllViews();
        if(running && p.getBoolean("awake",false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean timerPage=running || tab==0;
        int height=getResources().getConfiguration().screenHeightDp;
        boolean split=timerPage && width()>=480 && width()>height && height<520;
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        body=box(true);pad(body,split?10:21,0);
        scroll.addView(body,new FrameLayout.LayoutParams(MATCH,WRAP));
        int cap=split?820:540;
        LinearLayout.LayoutParams lp=size(width()>cap?cap:MATCH,0);lp.weight=1;
        LinearLayout side=null;
        if(split){
            LinearLayout row=box(false);
            root.addView(row,lp);
            weight(row,scroll,MATCH);
            side=box(true);pad(side,12,0);weight(row,side,MATCH);
        }else root.addView(scroll,lp);
        if(timerPage)focus(side);else if(tab==1)garden();else if(tab==2)stats();else settings();
        if(!running){
            if(tab>0)gap(body,24);
            LinearLayout nav=box(false);nav.setBackgroundColor(WHITE);pad(nav,8,5);
            String[] names={"专注","林地","统计","设置"},keys={"clock","trees","stats","settings"};
            for(int i=0;i<4;i++){
                int k=i,col=tab==i?GREEN:GREY;
                LinearLayout l=box(true);l.setGravity(Gravity.CENTER);
                add(l,icon(keys[i],col),23,23);gap(l,4);
                add(l,center(names[i],12,col,tab==i),MATCH,17);
                tap(l,0,20,()->{tab=k;refresh();});weight(nav,l,54);
            }
            add(root,nav,MATCH,WRAP);
            if(!p.getString("result","").isEmpty())result();
        }
    }
    @Override void redraw(){refresh();}
    void result(){
        String msg=p.getString("result","");
        boolean won=p.getBoolean("won",false),rested=p.getBoolean("rested",false);
        p.edit().remove("result").apply();
        if(won){
            Entry planted=g.records.find(p.getLong("resultStart",p.getLong("start",0)));
            if(planted!=null && planted.ok){celebrate(planted);return;}
        }
        LinearLayout l=sheet(msg);
        if(!rested){
            Art.Portrait pic=art.new Portrait(this,won?p.getInt("type",0):Art.WITHERED);
            add(l,pic,145,152);gap(l,12);
            String d=duration(p.getInt("last",0));
            add(l,center(won?"本次专注 "+d:"本次未完成，未计入专注时长",16,GREY,false),MATCH,WRAP);gap(l,15);
        }
        add(l,button(won?"查看林地":rested?"继续专注":"重新准备",true,()->{close();tab=won?1:0;page=0;refresh();}),MATCH,48);show(l);
    }
    void celebrate(Entry e){
        LinearLayout l=box(true);close();pad(l,20,21);
        TextView status=center("专注完成  ·  "+duration(e.seconds),14,GREEN,true);
        pad(status,16,8);status.setBackground(bg(SOFT,22));add(l,status,WRAP,WRAP);
        gap(l,10);add(l,art.new Portrait(this,e.species),198,207);gap(l,8);
        add(l,center(e.name.isEmpty()?"种下了一棵"+Grove.TREES[e.species]:e.name,23,INK,true),MATCH,WRAP);
        gap(l,6);
        add(l,center(e.name.isEmpty()?"取名可选，之后也能在林地里修改":e.tag+"  ·  "+Grove.TREES[e.species],14,GREY,false),MATCH,WRAP);
        gap(l,10);add(l,nameButton(e,()->celebrate(e)),MATCH,48);
        gap(l,19);
        add(l,button("休息 "+p.getInt("break",5)+" 分钟",true,()->{close();g.begin(Session.BREAK);}),MATCH,50);
        gap(l,8);add(l,button("查看林地",false,()->{close();tab=1;page=0;refresh();}),MATCH,48);
        show(l);
    }
    void stretch(LinearLayout column){
        LinearLayout.LayoutParams lp=size(1,3);lp.weight=1;column.addView(new Space(this),lp);
    }
    void focus(LinearLayout side){
        watchState=null;
        Session s=g.s;
        boolean running=s!=null,rest=running && s.mode==Session.BREAK;
        int avail=getResources().getConfiguration().screenHeightDp;
        boolean compact=avail<670,split=side!=null;
        // In short landscape windows the dial and its options scroll separately
        // from the timer. The strict action always stays inside the visible area.
        LinearLayout controls=body;
        if(split){
            ScrollView pane=new ScrollView(this);pane.setFillViewport(true);
            controls=box(true);controls.setGravity(Gravity.CENTER);
            pane.addView(controls,new FrameLayout.LayoutParams(MATCH,WRAP));
            LinearLayout.LayoutParams lp=size(MATCH,0);lp.weight=1;side.addView(pane,lp);
            stretch(controls);
        }
        body.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);
        LinearLayout head=box(false);gap(body,compact?3:6);
        if(!running && !split){add(head,icon("sprout",GREEN),26,26);gap(head,8);}
        weight(head,txt(running?(s.paused?"已暂停":rest?"休息中":"严格专注"):"时光林",split?19:23,INK,true),WRAP);
        if(!running){
            long today=0;
            for(Entry e:g.records.all())if(e.ok && e.date().toLocalDate().equals(LocalDate.now()))today+=e.seconds;
            TextView summary=center("今日 "+duration(today),13,GREEN,true);pad(summary,13,0);
            if(split){summary.setSingleLine();summary.setMaxWidth(dp(104));pad(summary,6,0);
                summary.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);}
            tap(summary,SOFT,20,()->{tab=2;offset=0;redraw();});add(head,summary,WRAP,34);gap(head,7);
        }
        if(!rest)add(head,iconBtn(p.getInt("sound",0)==0?"mute":"sound","环境音",GREEN,WHITE,this::sounds),42,42);
        add(body,head,MATCH,compact?44:52);
        stretch(body);
        if(!running){
            add(controls,segments(new String[]{"倒计时","正计时"},up?1:0,k->{up=k==1;p.edit().putBoolean("up",up).apply();refresh();}),206,44);
        }else{
            TextView tag=center(rest?"放松一下":s.tag+"  ·  "+Grove.TREES[s.species],15,GREEN,true);
            if(split){tag.setSingleLine();tag.setEllipsize(android.text.TextUtils.TruncateAt.END);}
            tag.setBackground(bg(SOFT,22));pad(tag,20,0);add(body,tag,WRAP,40);
        }
        stretch(split && !running?controls:body);
        dial=art.new Dial(this);
        dial.minutes=minutes;dial.editable=!running&&!up;dial.active=running;dial.rest=rest;
        dial.type=running?s.species:p.getInt("species",0);
        dial.update=()->change(dial.minutes);
        if(!running){dial.setOnClickListener(v->chooseTree());dial.setContentDescription(up?"选择树种":"选择树种，拖动外环调整专注时长");}
        int reserve=split?(running?110:220):running?375:(compact?422:458)+(up?22:0)+40;
        int dimension=Math.min(Math.min(width()-37,346),Math.max(135,avail-reserve));
        add(body,dial,MATCH,dimension);
        // On window resize Android can report the old configuration for one layout pass.
        // Reserve space for controls using the measured viewport, excluding the bottom bar.
        Art.Dial face=dial;
        int fixedHeight=split?(running?105:153):running?(rest?247:321):(compact?262:296)+(up?22:0);
        scroll.addOnLayoutChangeListener((v,left,top,right,bottom,oldL,oldT,oldR,oldB)->{
            int h=Math.min(dp(346),Math.min(right-left-dp(split?20:42),bottom-top-dp(fixedHeight)));
            int fit=Math.max(dp(split?94:compact && !running?106:126),h);
            if(face.getLayoutParams().height!=fit)face.post(()->{
                if(!face.isAttachedToWindow())return;
                ViewGroup.LayoutParams params=face.getLayoutParams();
                params.height=fit;
                face.setLayoutParams(params);
            });
        });
        LinearLayout time=box(false);time.setGravity(Gravity.CENTER);
        int textSize=running?54:compact?42:49;
        timer=center("",textSize,INK,true);timer.setLetterSpacing(.012f);
        timer.setMaxLines(1);
        timer.setAutoSizeTextTypeUniformWithConfiguration(24,textSize,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        if(!running&&!up)add(time,iconBtn("minus","减少五分钟",GREEN,SOFT,()->change(minutes==5?1:minutes-5)),42,42);
        if(!running&&!up)tap(timer,0,20,()->number("专注时长（分钟）",minutes,1,180,this::change));
        if(split)weight(time,timer,58);
        else add(time,timer,running||up?MATCH:Math.min(192,width()-138),compact?60:78);
        if(!running&&!up)add(time,iconBtn("add","增加五分钟",GREEN,SOFT,()->change(minutes==1?5:minutes+5)),42,42);
        add(controls,time,MATCH,WRAP);
        updateTime();
        if(!running){
            boolean hintBelow=up && split && avail<340;
            if(up && !hintBelow)add(controls,center("满 1 分钟即可种下一棵树",13,GREY,false),MATCH,22);
            if(split)stretch(controls);
            gap(body,5);
            LinearLayout chips=box(false);chips.setGravity(Gravity.CENTER);
            View tagChoice=chip("#  "+g.tag(),this::chooseTag,split),treeChoice=chip(Grove.TREES[dial.type],this::chooseTree,split);
            if(split){weight(chips,tagChoice,42);gap(chips,6);weight(chips,treeChoice,42);}
            else{add(chips,tagChoice,WRAP,42);gap(chips,10);add(chips,treeChoice,WRAP,42);}
            add(body,chips,MATCH,WRAP);
            TextView chosen=center("应用白名单  ·  "+allowedCount()+"   ›",14,GREEN,true);
            pad(chosen,12,0);tap(chosen,0,18,this::pickApps);add(body,chosen,WRAP,44);
            if(hintBelow)add(body,center("满 1 分钟即可种下一棵树",13,GREY,false),MATCH,22);
            stretch(body);
            // Keep the single action above the navigation bar, even in a short viewport.
            LinearLayout dock=box(true);pad(dock,split?0:21,compact?7:12);
            LinearLayout action=box(false);action.setGravity(Gravity.CENTER);
            add(action,icon("shield",WHITE),26,26);gap(action,10);
            TextView label=center("严格模式",20,WHITE,true);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            add(action,label,WRAP,WRAP);
            tap(action,GREEN,32,()->startFocus(up?Session.UP:Session.DOWN));
            action.setContentDescription("严格模式，点击立即计时，专注期间不能暂停");
            action.setElevation(dp(3));
            add(dock,action,MATCH,compact?56:62);
            gap(dock,7);
            TextView rule=center(split?"不可暂停 · 名单外全屏拦截":"点击即计时 · 不可暂停 · 名单外应用全屏拦截",12,GREY,false);
            rule.setMaxLines(2);
            add(dock,rule,MATCH,WRAP);
            add(split?side:root,dock,!split && width()>540?540:MATCH,WRAP);
        }else{
            if(!rest){
                TextView memo=center(s.note.isEmpty()?"＋  写下专注笔记":s.note,15,GREEN,false);
                memo.setSingleLine(true);memo.setEllipsize(android.text.TextUtils.TruncateAt.END);
                pad(memo,14,0);tap(memo,WHITE,22,()->input("专注笔记",s.note,"记录这段时间做了什么",500,v->{
                    if(s==g.s){s.note=v;g.persist();refresh();}
                }));add(controls,memo,WRAP,44);
            }
            stretch(controls);
            if(!rest){
                if(!s.allowed.isEmpty()){
                    TextView allowed=center("打开白名单应用  ·  "+s.allowed.size()+" 个   ›",15,GREEN,true);
                    tap(allowed,SOFT,25,this::launchAllowed);
                    add(controls,allowed,MATCH,46);gap(controls,6);
                }
                watchState=center("",13,GREEN,false);
                tap(watchState,0,18,()->{if(UsageGate.ready(this))showFocusHealth();else supervision(0);});
                add(controls,watchState,MATCH,40);
                updateWatchState();
            }
            LinearLayout buttons=box(false);
            if(rest || s.paused){weight(buttons,button(s.paused?(rest?"继续":"继续严格专注"):"暂停",true,()->{if(rest)g.toggle();else startFocus(s.mode);}),54);gap(buttons,12);}
            weight(buttons,button(rest?"结束休息":s.mode==Session.UP?"结束专注":"放弃",false,this::giveUp),54);
            add(controls,buttons,MATCH,54);gap(controls,split?10:28);
        }
    }
    private void updateWatchState(){
        if(watchState==null || g.s==null)return;
        String text;
        boolean warning=true;
        FocusHealth.Status state=g.health.display(Grove.now());
        if(g.s.paused){text="监管已暂停  ·  拦截自检  ›";warning=false;}
        else if(!g.timerRunning || g.monitor==null)text="监管未运行  ·  拦截自检  ›";
        else if(state==FocusHealth.Status.STALLED)text="前台检查超时  ·  拦截自检  ›";
        else if(state==FocusHealth.Status.PERMISSION)text="拦截权限已失效，点此重新授权";
        else if(state==FocusHealth.Status.UNAVAILABLE)text="暂未获取切换信息  ·  拦截自检  ›";
        else{
            warning=false;
            text=state==FocusHealth.Status.RUNNING?"前台监管中  ·  拦截自检  ›":"等待前台检查  ·  拦截自检  ›";
        }
        if(!text.contentEquals(watchState.getText())){
            watchState.setText(text);watchState.setTextColor(warning?RED:GREEN);
        }
    }
    void updateTime(){
        Session s=g.s;
        if(s==null){
            timer.setText(clock(up?0:minutes*60));return;
        }
        long now=Grove.now();
        boolean countUp=s.mode==Session.UP;
        String display=clock(countUp?s.elapsed(now)/1000:(s.left(now)+999)/1000);
        if(!display.contentEquals(timer.getText()))timer.setText(display);
        float progress=Math.min(1f,s.elapsed(now)/(float)(countUp?60000:s.limit()));
        dial.progress(progress,s.paused);
        updateWatchState();
    }
    void change(int m){
        minutes=Math.max(1,Math.min(180,m));p.edit().putInt("minutes",minutes).apply();
        dial.minutes=minutes;dial.invalidate();updateTime();
    }
    void giveUp(){
        Session s=g.s;
        if(s==null || g.check())return;
        if(s.mode==Session.BREAK){g.finish(false,false);return;}
        boolean ok=s.mode==Session.UP && s.elapsed(Grove.now())>=60000;
        confirm(ok?"结束专注？":"要放弃这棵树吗？",ok?"已专注 "+duration(s.elapsed(Grove.now())/1000)+"，可以种树了。":
            s.mode==Session.UP?"还不到 1 分钟，现在放弃会留下枯树。":"放弃会留下枯树，本次时长不会计入统计。",
            ok?"种下":"放弃",()->{if(g.s==s&&!g.check())g.finish(ok,false);});
    }
    View chip(String title,Runnable click,boolean split){
        LinearLayout l=box(false);l.setGravity(Gravity.CENTER);pad(l,split?9:15,0);
        TextView label=center(title,15,INK,true);label.setSingleLine();
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(split)weight(l,label,WRAP);
        else{
            label.setMaxWidth(dp(Math.max(62,Math.min(155,(width()-154)/2))));
            add(l,label,WRAP,WRAP);
        }
        gap(l,7);
        add(l,icon("down",GREY),15,15);tap(l,WHITE,24,click);return l;
    }
    void chooseTree(){
        showTrees(p.getInt("species",0)>=8 || !p.getBoolean("newTreesSeen",false));
    }
    private void showTrees(boolean recent){
        LinearLayout l=sheet("选择树种");
        int selected=p.getInt("species",0);
        add(l,segments(new String[]{"新树  ·  12","经典  ·  8"},recent?0:1,
            k->{if((k==0)!=recent)showTrees(k==0);}),MATCH,44);
        gap(l,14);
        int end=recent?Grove.TREES.length:8;
        boolean compact=getResources().getConfiguration().screenHeightDp<710;
        int available=getResources().getConfiguration().screenHeightDp;
        int ht=compact?Math.max(44,Math.min(68,(available-365)/4)):86;
        for(int i=recent?8:0;i<end;i+=3){
            LinearLayout row=box(false);
            for(int j=i;j<i+3;j++){
                int k=j;
                if(i!=j)gap(row,7);
                if(j>=end){weight(row,new Space(this),1);continue;}
                LinearLayout cell=box(true);pad(cell,3,compact?6:9);
                if(j==selected)add(cell,art.new Portrait(this,j),MATCH,ht);
                else{
                    ImageView t=new ImageView(this);t.setImageBitmap(art.thumbnail(j));
                    t.setScaleType(ImageView.ScaleType.FIT_CENTER);pad(t,3,3);add(cell,t,MATCH,ht);
                }
                gap(cell,4);
                TextView label=center(Grove.TREES[k],14,j==selected?GREEN:INK,true);
                label.setMaxLines(1);label.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                add(cell,label,MATCH,22);
                cell.setSelected(j==selected);
                tap(cell,j==selected?0xffd8ecdb:WHITE,18,()->{
                    p.edit().putInt("species",k).putBoolean("newTreesSeen",true).apply();close();refresh();
                });
                weight(row,cell,WRAP);
            }
            add(l,row,MATCH,WRAP);if(i+3<end)gap(l,7);
        }
        show(l);
    }
    void chooseTag(){
        List<String> tags=g.tags();LinearLayout l=sheet("选择标签");
        for(String t:tags){
            LinearLayout row=box(false);TextView name=txt(t,16,INK,true);pad(name,14,0);
            tap(name,t.equals(g.tag())?SOFT:0,18,()->{p.edit().putString("tag",t).apply();close();refresh();});
            weight(row,name,46);
            if(tags.size()>1)add(row,iconBtn("minus","移除标签 "+t,GREY,0,()->confirm("移除「"+t+"」？","已有记录仍会保留这个标签。","移除",()->{
                tags.remove(t);saveTags(tags,t.equals(g.tag())?tags.get(0):g.tag());chooseTag();
            })),42,42);
            add(l,row,MATCH,WRAP);
        }
        gap(l,10);add(l,button("＋  新建标签",true,()->input("新建标签","","最多 16 个字符",16,t->{
            if(t.isEmpty())return;if(!tags.contains(t))tags.add(t);saveTags(tags,t);
        })),MATCH,48);show(l);
    }
    void saveTags(List<String> tags,String selected){
        p.edit().putString("tags",new JSONArray(tags).toString()).putString("tag",selected).apply();refresh();
    }
}
