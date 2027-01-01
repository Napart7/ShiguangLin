package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

abstract class Pages extends Kit {
    abstract void redraw();
    int page,period=1,offset;
    int permissionReturn=-1;
    long launchingUntil;
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy.MM.dd  HH:mm");
    void garden(){
        LinearLayout heading=box(false);
        gap(body,11);
        TextView title=txt("我的林地",27,INK,true);
        title.setSingleLine();
        title.setAutoSizeTextTypeUniformWithConfiguration(16,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        weight(heading,title,46);
        TextView seasonLabel=center("",13,GREEN,true);
        pad(seasonLabel,11,6);
        add(heading,seasonLabel,WRAP,WRAP);
        add(body,heading,MATCH,46);gap(body,11);
        List<Entry> all=g.records.all();
        int total=all.size(),capacity=GroveLayout.PAGE_SIZE,ok=0;
        int n=Math.max(1,(total+capacity-1)/capacity);
        for(Entry e:all)if(e.ok)ok++;
        page=Math.max(0,Math.min(page,n-1));
        int start=page*capacity;
        List<Entry> shown=all.subList(start,Math.min(total,start+capacity));
        String choice=p.getString(Season.KEY,Season.AUTO);
        Season current=Season.resolve(choice,LocalDate.now());
        Art.Field field=art.new Field(this,shown,current);
        field.onTree=this::edit;
        field.setContentDescription("已种下 "+ok+" 棵树");
        add(body,field,MATCH,(Math.min(width(),540)-42)*2/3);
        gap(body,10);
        LinearLayout seasons=box(false);
        seasons.setBackground(bg(0xffe8eee5,26));pad(seasons,4,4);
        add(body,seasons,MATCH,56);
        seasonPicker(seasons,seasonLabel,field,choice,current);
        gap(body,4);
        LinearLayout row=box(false);
        weight(row,txt("成活 "+ok+" 棵    枯萎 "+(total-ok)+" 棵",14,GREY,true),WRAP);
        if(n>1){
            add(row,iconBtn("left","上一片林地",GREEN,SOFT,()->{page=(page+n-1)%n;redraw();}),39,39);
            add(row,center((page+1)+" / "+n,13,INK,false),62,WRAP);
            add(row,iconBtn("right","下一片林地",GREEN,SOFT,()->{page=(page+1)%n;redraw();}),39,39);
        }
        add(body,row,MATCH,42);
        section(total==0?"种植记录":"种植记录  ·  点树或记录查看详情");
        LinearLayout list=card(6);
        if(total==0){
            gap(list,18);add(list,icon("sprout",GREEN),37,37);gap(list,12);
            add(list,center("完成一次专注，种下第一棵树",15,GREY,false),MATCH,30);gap(list,18);
        }
        for(Entry e:shown){
            LinearLayout line=box(false);pad(line,9,12);
            ImageView pic=new ImageView(this);pic.setImageBitmap(art.thumbnail(e.ok?e.species:Art.WITHERED));add(line,pic,43,47);gap(line,12);
            LinearLayout info=box(true);
            String species=e.tag+"  ·  "+Grove.TREES[e.species];
            TextView name=txt(e.name.isEmpty()?species:e.name,16,INK,true);
            name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            add(info,name,MATCH,WRAP);gap(info,4);
            if(!e.name.isEmpty()){add(info,txt(species,13,GREEN,false),MATCH,WRAP);gap(info,4);}
            add(info,txt(DATE.format(e.date()),12,GREY,false),MATCH,WRAP);
            if(!e.note.isEmpty()){
                TextView memo=txt(e.note,13,GREY,false);memo.setMaxLines(2);gap(info,5);add(info,memo,MATCH,WRAP);
            }
            weight(line,info,WRAP);gap(line,4);
            add(line,txt(e.ok?duration(e.seconds):"未完成",14,e.ok?GREEN:RED,true),WRAP,WRAP);
            tap(line,0,16,()->edit(e));add(list,line,MATCH,WRAP);
        }
    }
    private void seasonPicker(LinearLayout group,TextView label,Art.Field field,String mode,Season current){
        Season fixed=Season.fixed(mode);
        field.setSeason(current);
        group.removeAllViews();
        int[] inkColors={0xff884959,0xff196446,0xff925219,0xff2f5c7a};
        int[] washes={0xfff9e4e7,0xffd9efe3,0xfffaead0,0xffdfecf7};
        int tint=inkColors[current.ordinal()];
        label.setBackground(bg(washes[current.ordinal()],20));label.setTextColor(tint);
        label.setText((fixed==null?"自动":"手动")+" · "+current.label+"季");
        label.setContentDescription(label.getText()+(fixed==null?"，按手机本地日期切换":"，固定显示"));
        Season[] options=Season.values();
        for(int i=-1;i<options.length;i++){
            Season item=i<0?null:options[i];
            boolean active=item==fixed;
            TextView b=center(item==null?"自动":item.label,15,active?tint:INK,active);
            b.setSelected(active);
            b.setContentDescription(item==null?"自动，跟随手机日期，3 月春、6 月夏、9 月秋、12 月冬":item.label+"季");
            tap(b,active?WHITE:0,22,()->{
                if(active)return;
                String next=item==null?Season.AUTO:item.name();
                p.edit().putString(Season.KEY,next).apply();
                seasonPicker(group,label,field,next,Season.resolve(next,LocalDate.now()));
                label.announceForAccessibility(label.getContentDescription());
            });
            weight(group,b,48);
        }
    }
    void edit(Entry e){
        LinearLayout l=sheet(e.ok?"这棵树的故事":"专注记录");
        if(e.ok){
            add(l,art.new Portrait(this,e.species),152,158);gap(l,8);
            add(l,center(e.name.isEmpty()?Grove.TREES[e.species]:e.name,21,INK,true),MATCH,WRAP);
            gap(l,6);
        }
        add(l,txt(e.ok && e.name.isEmpty()?e.tag:e.tag+"  ·  "+Grove.TREES[e.species],15,GREEN,true),MATCH,WRAP);gap(l,6);
        add(l,txt(DATE.format(e.date())+"   "+(e.ok?clock(e.seconds):"未完成"),14,GREY,false),MATCH,WRAP);
        gap(l,17);add(l,txt(e.note.isEmpty()?"还没有笔记":e.note,16,INK,false),MATCH,WRAP);gap(l,22);
        if(e.ok){add(l,nameButton(e,()->edit(e)),MATCH,48);gap(l,9);}
        add(l,button("编辑笔记",true,()->input("专注笔记",e.note,"写下专注内容",500,note->{e.note=note;g.records.put(e);redraw();})),MATCH,48);
        gap(l,8);TextView del=center("删除记录",15,RED,false);
        tap(del,0,22,()->confirm("删除这次记录？","相应的树和统计也会移除。","删除",()->{g.records.delete(e.start);redraw();}));
        add(l,del,MATCH,42);show(l);
    }
    View nameButton(Entry e,Runnable back){
        LinearLayout line=box(false);line.setGravity(Gravity.CENTER);
        add(line,icon("edit",GREEN),20,20);gap(line,7);
        add(line,center(e.name.isEmpty()?"给树取名":"修改树名",16,GREEN,true),WRAP,WRAP);
        tap(line,WHITE,24,()->nameTree(e,back));
        return line;
    }
    private void nameTree(Entry e,Runnable back){
        if(!e.ok)return;
        LinearLayout l=sheet(e.name.isEmpty()?"给树取名":"修改树名");
        String original=Grove.TREES[e.species];
        add(l,txt("只给这棵"+original+"取名，留空可恢复树种名。",14,GREY,false),MATCH,WRAP);
        gap(l,15);
        EditText input=new EditText(this);input.setSingleLine(true);
        input.setTextSize(18);input.setTextColor(INK);input.setHintTextColor(GREY);input.setBackground(bg(WHITE,16));
        pad(input,14,12);input.setHint(original);input.setText(e.name);input.setSelection(input.length());
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        add(l,input,MATCH,WRAP);gap(l,6);
        TextView count=txt("",13,GREY,false);count.setGravity(Gravity.END);
        add(l,count,MATCH,WRAP);gap(l,12);
        LinearLayout buttons=box(false);
        weight(buttons,button("取消",false,()->{close();back.run();}),48);gap(buttons,10);
        TextView save=button("保存",true,()->{
            String name=Entry.cleanName(input.getText().toString());
            if(!g.records.rename(e.start,name)){close();redraw();tell("这条记录已不存在");return;}
            e.name=name;
            close();
            int pos=scroll.getScrollY();
            redraw();
            ScrollView list=scroll;list.post(()->list.scrollTo(0,pos));
            back.run();
        });
        weight(buttons,save,48);add(l,buttons,MATCH,WRAP);
        Runnable update=()->{
            String value=input.getText().toString();
            int n=value.codePointCount(0,value.length());
            boolean valid=n<=Entry.NAME_LIMIT;
            count.setText((valid?"":"最多 16 个字符    ")+n+" / "+Entry.NAME_LIMIT);
            count.setTextColor(valid?GREY:RED);save.setEnabled(valid);save.setAlpha(valid?1f:.45f);
            save.setText(Entry.cleanName(value).isEmpty()?(e.name.isEmpty()?"保留原名":"恢复原名"):"保存");
        };
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){update.run();}
        });
        update.run();
        input.setOnEditorActionListener((v,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE)return false;
            if(save.isEnabled())save.performClick();
            return true;
        });
        show(l);
        dialog.setOnCancelListener(d->{if(!isFinishing() && !isDestroyed())back.run();});
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    void progress(LinearLayout host,String name,long seconds,long goal,int col){
        LinearLayout line=box(false);
        weight(line,txt(name,14,INK,true),WRAP);add(line,txt(duration(seconds),14,GREY,false),WRAP,WRAP);
        add(host,line,MATCH,WRAP);gap(host,7);
        LinearLayout bar=box(false);bar.setBackground(bg(LINE,6));bar.setWeightSum(1);
        View fill=new View(this);fill.setBackground(bg(col,6));
        LinearLayout.LayoutParams lp=size(0,9);lp.weight=Math.min(1f,seconds/(float)Math.max(goal,1));bar.addView(fill,lp);
        add(host,bar,MATCH,9);
    }
    void stats(){
        title("专注统计");
        LinearLayout cloud=card(2);
        item(cloud,"云端排行榜","树木数量 · 专注时长 · 持之以恒","GitHub",()->startActivity(new Intent(this,BoardActivity.class)));
        gap(body,14);
        LocalDate today=LocalDate.now();
        LocalDate from,to;
        int slots;
        String range;
        if(period==0){from=today.minusDays(offset);to=from.plusDays(1);slots=12;range=from.toString();}
        else if(period==1){
            from=today.minusDays(today.getDayOfWeek().getValue()-1).minusWeeks(offset);
            to=from.plusDays(7);slots=7;range=from.toString()+"  –  "+to.minusDays(1).toString().substring(5);
        }else if(period==2){
            from=today.withDayOfMonth(1).minusMonths(offset);to=from.plusMonths(1);slots=from.lengthOfMonth();
            range=from.getYear()+" 年 "+from.getMonthValue()+" 月";
        }else{
            from=today.withDayOfYear(1).minusYears(offset);to=from.plusYears(1);slots=12;range=from.getYear()+" 年";
        }
        add(body,segments(new String[]{"日","周","月","年"},period,i->{period=i;offset=0;redraw();}),MATCH,44);
        gap(body,8);
        LinearLayout row=box(false);
        add(row,iconBtn("left","前一期",GREEN,0,()->{offset++;redraw();}),42,42);
        TextView title=center(range,15,INK,true);tap(title,0,20,()->{offset=0;redraw();});weight(row,title,42);
        add(row,iconBtn("right","后一期",offset==0?0xffb9c5ba:GREEN,0,()->{if(offset>0){offset--;redraw();}}),42,42);
        add(body,row,MATCH,42);gap(body,7);
        long[] bars=new long[slots];long peak=1,sum=0,daily=0;int good=0,bad=0;
        Set<LocalDate> days=new HashSet<>();
        Map<String,Long> tags=new LinkedHashMap<>();
        for(Entry e:g.records.all()){
            LocalDateTime dt=e.date();LocalDate day=dt.toLocalDate();
            if(e.ok){days.add(day);if(day.equals(today))daily+=e.seconds;}
            if(day.isBefore(from)||!day.isBefore(to))continue;
            if(!e.ok){bad++;continue;}
            good++;sum+=e.seconds;
            int index=period==0?dt.getHour()/2:period==1?day.getDayOfWeek().getValue()-1:
                period==2?day.getDayOfMonth()-1:day.getMonthValue()-1;
            bars[index]+=e.seconds;peak=Math.max(peak,bars[index]);
            tags.put(e.tag,tags.getOrDefault(e.tag,0L)+e.seconds);
        }
        int streak=0;LocalDate date=days.contains(today)?today:today.minusDays(1);
        while(days.contains(date)){streak++;date=date.minusDays(1);}
        LinearLayout chart=card(17);
        add(chart,txt(duration(sum),27,INK,true),MATCH,39);
        add(chart,txt("完成 "+good+" 次     未完成 "+bad+" 次",14,GREY,false),MATCH,26);gap(chart,11);
        LinearLayout columns=box(false);columns.setGravity(Gravity.BOTTOM);
        for(int i=0;i<slots;i++){
            LinearLayout col=box(true);col.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            View bar=new View(this);bar.setBackground(bg(bars[i]==0?LINE:GREEN,5));
            add(col,bar,slots>20?5:slots>7?12:19,bars[i]==0?3:Math.max(5,Math.round(bars[i]*89f/peak)));gap(col,5);
            String label=period==0?String.valueOf(i*2):period==1?"一二三四五六日".substring(i,i+1):
                period==2?"":String.valueOf(i+1);
            add(col,center(label,11,GREY,false),MATCH,16);
            String detail=(period==0?(i*2)+"–"+(i*2+2)+" 时":period==1?"周"+label:period==2?(i+1)+" 日":label+" 月")+"  "+duration(bars[i]);
            tap(col,0,5,()->tell(detail));weight(columns,col,112);
        }
        add(chart,columns,MATCH,112);
        if(period==2){
            LinearLayout axis=box(false);
            weight(axis,txt("1 日",11,GREY,false),16);
            weight(axis,center("15 日",11,GREY,false),16);
            TextView end=txt(slots+" 日",11,GREY,false);
            end.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);weight(axis,end,16);
            add(chart,axis,MATCH,16);
        }
        gap(body,13);
        LinearLayout target=card(16);long goal=p.getInt("goal",120)*60L;
        progress(target,"今日目标  "+goal/60+" 分钟",daily,goal,0xffd69e49);gap(target,10);
        add(target,txt("已连续专注 "+streak+" 天",14,GREY,false),MATCH,22);
        section("标签分布");
        LinearLayout labels=card(16);
        if(tags.isEmpty())add(labels,center("这段时间还没有完成的专注",14,GREY,false),MATCH,40);
        List<String> names=new ArrayList<>(tags.keySet());names.sort((a,b)->Long.compare(tags.get(b),tags.get(a)));
        int[] palette={GREEN,0xffd39949,0xff609989,0xffb4817d};
        int index=0;
        for(String tag:names){if(index>0)gap(labels,16);progress(labels,tag,tags.get(tag),sum,palette[index++%4]);}
    }
    String allowedCount(){
        int n=g.allowedApps().size();
        return n==0?"未选择":n+" 个";
    }
    void pickApps(){
        close();startActivity(new Intent(this,AllowPicker.class));
    }
    String supervisionState(){return UsageGate.ready(this)?"已就绪":"待授权";}
    private void openAccess(int mode,boolean usage){
        permissionReturn=mode;close();
        if(usage){AllowPicker.requestAccess(this);return;}
        Intent i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:"+getPackageName()));
        try{startActivity(i);}
        catch(ActivityNotFoundException|SecurityException missing){
            try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));}
            catch(ActivityNotFoundException|SecurityException unavailable){
                permissionReturn=-1;tell("请在系统设置中允许时光林显示在其他应用上层");
                supervision(mode);
            }
        }
    }
    // mode 0 is a permission check only. Returning from Settings never starts a timer.
    void supervision(int mode){
        boolean usage=UsageGate.granted(this),overlay=Settings.canDrawOverlays(this);
        LinearLayout l=sheet("严格模式权限");
        add(l,txt("专注时，打开白名单外的普通应用会出现全屏拦截。点「返回时光林」回到计时页。拦截期间继续计时。",15,INK,false),MATCH,WRAP);
        gap(l,14);LinearLayout grants=box(true);grants.setBackground(bg(WHITE,18));
        item(grants,"使用情况访问权限","严格专注且屏幕解锁时识别应用",usage?"已允许":"去授权",usage?null:()->openAccess(mode,true));
        item(grants,"显示在其他应用上层","在系统列表里选择时光林",overlay?"已允许":"去授权",overlay?null:()->openAccess(mode,false));
        item(grants,"增强识别","可选 · 补充系统切换事件",signalState(),this::signalGuide);
        add(l,grants,MATCH,WRAP);gap(l,13);
        add(l,txt("两项权限都允许后才能启动严格模式。锁屏、休息、系统设置和紧急通话不拦截。可在系统设置中撤销授权。",13,GREY,false),MATCH,WRAP);gap(l,16);
        if(!usage || !overlay){
            add(l,button(!usage?"允许识别应用":"允许显示弹窗",true,()->openAccess(mode,!usage)),MATCH,49);
            gap(l,9);add(l,button("返回",false,this::close),MATCH,49);
        }else{
            add(l,button(mode==0?"完成":g.s==null?"严格模式":"继续严格专注",true,()->{
                close();
                if(mode!=0)startFocus(mode);else redraw();
            }),MATCH,49);
        }
        show(l);
    }
    void startFocus(int mode){
        if(g.s!=null && !(g.s.paused && g.s.strict() && g.s.mode==mode))return;
        if(!UsageGate.ready(this)){supervision(mode);return;}
        if(g.s==null)g.begin(mode);else g.toggle();
    }
    private String signalState(){
        if(g.signals==null)return "未连接";
        return g.signals.listening()?"监听中":"已连接";
    }
    private void signalGuide(){
        LinearLayout panel=sheet("增强识别");
        boolean enabled=g.signals!=null;
        add(panel,txt("如果从白名单切到其他应用时偶尔没有提示，可选择开启第二种识别方式。关闭它也能使用前台监管。",15,INK,false),MATCH,WRAP);
        gap(panel,14);
        LinearLayout card=box(true);card.setBackground(bg(WHITE,18));pad(card,15,14);
        add(card,txt("系统无障碍服务  ·  "+signalState(),16,GREEN,true),MATCH,WRAP);gap(card,9);
        add(card,txt("仅在严格专注且屏幕解锁时，核对窗口切换事件中的应用和页面标识。信息仅用于本机白名单判断，不保存或上传。",14,INK,false),MATCH,WRAP);
        gap(card,9);add(card,txt("不读取屏幕文字，不截图，不模拟点击。锁屏、结束专注或撤销授权后停止识别。",14,GREY,false),MATCH,WRAP);
        add(panel,card,MATCH,WRAP);gap(panel,14);
        add(panel,txt("Android 会提示无障碍服务具有较高权限。请在系统设置中找到「时光林 · 增强识别」，自行决定是否开启。可随时在同一位置关闭。",14,INK,false),MATCH,WRAP);
        gap(panel,16);
        add(panel,button(enabled?"管理无障碍服务":"前往无障碍设置",true,()->openFocusSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),MATCH,48);
        gap(panel,8);add(panel,button(enabled?"返回":"暂不开启",false,this::close),MATCH,48);
        show(panel);
    }
    private void openFocusSettings(Intent intent){
        close();
        try{startActivity(intent);}
        catch(ActivityNotFoundException|SecurityException unavailable){tell("请从手机的系统设置中打开此页面");}
    }
    private boolean vivo(){
        return "vivo".equalsIgnoreCase(Build.MANUFACTURER) || "vivo".equalsIgnoreCase(Build.BRAND)
            || "iQOO".equalsIgnoreCase(Build.BRAND);
    }
    private void backgroundGuide(){
        LinearLayout panel=sheet("后台运行检查");
        LinearLayout options=box(true);options.setBackground(bg(WHITE,18));
        boolean notifications=getSystemService(NotificationManager.class).areNotificationsEnabled();
        item(options,"计时通知","查看前台监管和剩余时间",notifications?"已开启":"未开启",()->
            openFocusSettings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        item(options,"应用信息","检查系统后台运行限制","打开",()->
            openFocusSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()))));
        add(panel,options,MATCH,WRAP);gap(panel,13);
        String hint=vivo()?"在 vivo 或 iQOO 的系统设置中搜索「后台耗电管理」，找到时光林，检查是否允许后台运行。也请检查「自启动」与「悬浮窗」。不同系统的选项名称可能有差异。":
            "在系统的应用信息中检查时光林能否在后台运行，以及电池管理是否限制了它。系统敏感页面可能禁止悬浮窗。";
        add(panel,txt(hint,14,INK,false),MATCH,WRAP);gap(panel,12);
        add(panel,txt("允许后台运行可能增加耗电。计时通知便于确认运行状态，关闭通知仍可计时。",13,GREY,false),MATCH,WRAP);
        gap(panel,16);add(panel,button("返回",false,this::close),MATCH,48);show(panel);
    }
    void showFocusHealth(){
        if(g.s==null || !g.s.strict())return;
        FocusHealth health=g.health;
        boolean active=g.timerRunning && g.monitor!=null;
        boolean stalled=active && health.stale(Grove.now());
        LinearLayout panel=sheet("拦截自检");
        LinearLayout checks=box(true);checks.setBackground(bg(WHITE,18));
        String reads=(health.restored?"恢复后":"本次")+"已读到 "+health.usageChanges+" 次前台变化";
        item(checks,"计时服务",reads,stalled?"检查超时":active?"运行中":"未运行",null);
        item(checks,"严格模式权限","使用情况访问和悬浮窗",supervisionState(),()->supervision(0));
        item(checks,"增强识别",g.signals==null?"可选 · 应用切换漏报时使用":"已收到 "+health.windowEvents+" 次窗口切换",signalState(),this::signalGuide);
        item(checks,"后台运行检查",vivo()?"vivo / iQOO 后台耗电管理":"查看通知和电池限制",health.backgroundRestricted?"受限":"查看",this::backgroundGuide);
        add(panel,checks,MATCH,WRAP);gap(panel,10);
        LinearLayout counts=box(false);pad(counts,10,12);counts.setBackground(bg(SOFT,16));
        String[] titles={"前台检查","识别到名单外应用","提示窗获得焦点"};
        int[] values={health.samples,health.attempts,health.focused};
        for(int i=0;i<3;i++){
            LinearLayout cell=box(true);
            TextView count=center(values[i]+" 次",17,GREEN,true);
            count.setSingleLine();count.setAutoSizeTextTypeUniformWithConfiguration(11,17,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            add(cell,count,MATCH,25);gap(cell,5);
            add(cell,center(titles[i],12,INK,false),MATCH,WRAP);
            weight(counts,cell,WRAP);
        }
        add(panel,counts,MATCH,WRAP);gap(panel,12);
        String advice;
        if(g.s.paused)advice="计时已暂停。继续严格专注后将恢复前台监管。";
        else if(!active)advice="计时服务未运行，请点下方按钮恢复监督。";
        else if(stalled)advice="已超过 5 秒没有收到检查结果，可尝试恢复监督并检查后台运行限制。";
        else if(!UsageGate.ready(this))advice="权限已失效，请点「严格模式权限」检查授权。";
        else if(health.backgroundRestricted)advice="系统正在限制后台运行，请点「后台运行检查」查看应用信息。";
        else if(health.longestGap>=5000)
            advice="检查最长间隔 "+health.longestGap/1000+" 秒。请点「后台运行检查」核对电池限制。";
        else if(health.attempts>health.focused || health.rejected>0)
            advice="有提示未获得焦点，请核对悬浮窗权限。部分敏感页面会隐藏悬浮窗。";
        else if(health.limitedVisibility)
            advice="部分应用信息查询受限，请检查系统是否允许时光林读取应用列表。";
        else if(health.queryErrors>0)
            advice="系统有 "+health.queryErrors+" 段时间未能确认前台应用。"+
                (g.signals==null?"可试试增强识别。":"请核对窗口切换次数和后台运行限制。");
        else if(health.windowAssisted)advice="本次已使用增强识别补充判断。桌面、设置、通话和锁屏会放行。";
        else advice="切到名单外的普通应用再返回，对比识别和焦点次数。"+
            (g.signals==null?"若识别次数未变，可试试增强识别。":"若两者都未变化，请检查窗口切换次数。");
        add(panel,txt(advice,14,INK,false),MATCH,WRAP);gap(panel,8);
        add(panel,txt("显示打开时的数值。仅在本次运行中计数，不记录应用名称。",13,GREY,false),MATCH,WRAP);gap(panel,14);
        if((!active || stalled) && !g.s.paused){
            add(panel,button("恢复监督",true,()->{close();g.recoverMonitor();}),MATCH,48);gap(panel,8);
        }
        add(panel,button("返回计时",active && !stalled,this::close),MATCH,48);show(panel);
    }
    void launchAllowed(){
        LinearLayout l=sheet("专注期间可用");
        android.content.pm.PackageManager pm=getPackageManager();
        for(String pkg:g.s.allowed){
            Intent app=pm.getLaunchIntentForPackage(pkg);
            if(app==null)continue;
            try{
                android.content.pm.ApplicationInfo info=pm.getApplicationInfo(pkg,0);
                LinearLayout row=box(false);pad(row,12,8);
                ImageView icon=new ImageView(this);icon.setImageDrawable(info.loadIcon(pm));
                add(row,icon,36,36);gap(row,13);weight(row,txt(info.loadLabel(pm).toString(),16,INK,true),WRAP);
                add(row,icon("right",GREEN),17,17);
                tap(row,WHITE,16,()->openAllowed(app));
                add(l,row,MATCH,WRAP);gap(l,6);
            }catch(android.content.pm.PackageManager.NameNotFoundException removed){}
        }
        add(l,center("本次名单已固定，结束专注后可编辑",13,GREY,false),MATCH,40);show(l);
    }
    void openAllowed(Intent app){
        // Dismissing this sheet may restore the timer's window focus during
        // the handoff, even after a second app has already resumed.
        launchingUntil=Grove.now()+1500;
        close();
        try{startActivity(app);}
        catch(ActivityNotFoundException|SecurityException ex){
            launchingUntil=0;tell("应用暂时无法打开");
        }
    }
    void sounds(){
        LinearLayout l=sheet("专注环境音");
        String[] credits={"","乡间实录 · jmbphilmes · CC0","松林实录 · nicotep · CC0","海滩实录 · jackmichaelking · CC0"};
        for(int i=0;i<Grove.SOUNDS.length;i++){
            int k=i;
            item(l,Grove.SOUNDS[i],credits[i],p.getInt("sound",0)==i?"已选":"",()->{
                close();p.edit().putInt("sound",k).apply();
                if(g.s!=null)g.refreshService();
                redraw();
            });
        }
        gap(l,10);add(l,center("专注时离线循环播放，音量跟随媒体音量",13,GREY,false),MATCH,WRAP);show(l);
    }
    private String installedVersion(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException impossible){return "未知版本";}
    }
    private void updates(){
        startActivity(new Intent(this,UpdateActivity.class));
    }
    void settings(){
        title("设置");
        LinearLayout version=card(3);
        item(version,"检查软件更新","多线路中转下载，异常时自动换线","v"+installedVersion(),this::updates);
        gap(body,12);
        LinearLayout options=card(4);
        item(options,"每日目标","",p.getInt("goal",120)+" 分钟",()->number("每日专注目标（分钟）",p.getInt("goal",120),1,1440,n->{
            p.edit().putInt("goal",n).apply();redraw();
        }));
        item(options,"休息时长","",p.getInt("break",5)+" 分钟",()->number("休息时长（分钟）",p.getInt("break",5),1,60,n->{
            p.edit().putInt("break",n).apply();redraw();
        }));
        item(options,"应用白名单","专注期间可使用的应用",allowedCount(),this::pickApps);
        item(options,"严格模式权限","白名单外的应用会被全屏拦截",supervisionState(),()->supervision(0));
        item(options,"增强识别","可选 · 应用切换漏报时使用",signalState(),this::signalGuide);
        item(options,"后台运行检查",vivo()?"vivo / iQOO 后台耗电管理":"计时通知和后台耗电管理","",this::backgroundGuide);
        item(options,"环境音","",Grove.SOUNDS[p.getInt("sound",0)],this::sounds);
        item(options,"树木动效","含四季景物，省电或系统关闭动画时静止",p.getBoolean("motion",true)?"已开":"已关",()->{
            p.edit().putBoolean("motion",!p.getBoolean("motion",true)).apply();
            int pos=scroll.getScrollY();redraw();ScrollView view=scroll;view.post(()->view.scrollTo(0,pos));
        });
        item(options,"专注时屏幕常亮","",p.getBoolean("awake",false)?"已开":"已关",()->{
            p.edit().putBoolean("awake",!p.getBoolean("awake",false)).apply();redraw();
        });
        boolean enabled=getSystemService(NotificationManager.class).areNotificationsEnabled();
        item(options,"计时通知","显示后台进度和结束提醒",enabled?"已开":"已关",()->{
            if(!enabled && Build.VERSION.SDK_INT>=33 && !p.getBoolean("asked",false)){
                p.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},3);
            }else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        });
        if(!enabled)item(options,"结束振动","未启用通知时使用",p.getBoolean("haptic",true)?"已开":"已关",()->{
            p.edit().putBoolean("haptic",!p.getBoolean("haptic",true)).apply();redraw();
        });
        section("本地数据");
        LinearLayout backups=card(4);
        item(backups,"导出记录","含树名和笔记，请选择本机存储位置","",()->document(true));
        item(backups,"导入记录","仅支持时光林备份，自动跳过重复项","",()->document(false));
        gap(body,20);add(body,center("时光林  "+installedVersion()+"    ·    参榜需手动确认",13,GREY,false),MATCH,32);
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] grants){
        super.onRequestPermissionsResult(code,perms,grants);redraw();
    }
    void document(boolean save){
        Intent i=new Intent(save?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(save?"text/plain":"*/*");i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        if(save)i.putExtra(Intent.EXTRA_TITLE,"ShiguangLin-"+LocalDate.now()+".txt");
        try{startActivityForResult(i,save?1:2);}catch(ActivityNotFoundException ex){tell("系统文件管理器不可用");}
    }
    @Override public void onActivityResult(int request,int status,Intent data){
        super.onActivityResult(request,status,data);
        if(status!=RESULT_OK||data==null||data.getData()==null)return;
        new Thread(()->{
            try{
                if(request==1){
                    try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                        g.records.exportTo(out);
                    }
                    runOnUiThread(()->tell("记录已导出"));
                }else{
                    try(InputStream in=getContentResolver().openInputStream(data.getData())){
                        int count=g.records.merge(in);
                        runOnUiThread(()->{tell("已导入 "+count+" 条记录");redraw();});
                    }
                }
            }catch(Exception ex){runOnUiThread(()->tell(request==1?"导出失败，请检查存储位置":"导入失败，请检查备份文件"));}
        },"LocalBackup").start();
    }
}
