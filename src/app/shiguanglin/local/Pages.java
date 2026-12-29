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
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy.MM.dd  HH:mm");
    void garden(){
        title("我的林地");
        List<Entry> all=g.records.all();
        int total=all.size(),n=Math.max(1,(total+14)/15),ok=0;
        for(Entry e:all)if(e.ok)ok++;
        page=Math.min(page,n-1);
        Art.Field field=art.new Field(this,all,page);
        field.onTree=this::edit;
        field.setContentDescription("已种下 "+ok+" 棵树");
        add(body,field,MATCH,(Math.min(width(),540)-42)*2/3);
        gap(body,8);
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
        for(int i=page*15;i<Math.min(total,page*15+15);i++){
            Entry e=all.get(i);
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
    void strictDialog(){
        boolean was=p.getBoolean("strict",false);
        LinearLayout l=sheet("严格模式");
        add(l,txt("严格专注时不能暂停。可以锁屏，也可以使用白名单里的应用。切到其他应用满 10 秒，树苗会枯萎。",15,GREY,false),MATCH,WRAP);
        gap(l,16);
        LinearLayout apps=box(true);apps.setBackground(bg(WHITE,18));
        item(apps,"应用白名单",was?"修改下次专注可用的应用":"选好应用，保存后开启严格模式",allowedCount(),()->pickApps(!was));
        item(apps,"专注监督","切到名单外应用时弹窗提醒",supervisionState(),()->supervision(0));
        add(l,apps,MATCH,WRAP);gap(l,18);
        add(l,button(was?"关闭严格模式":"开启严格模式",true,()->{
            close();p.edit().putBoolean("strict",!was).apply();redraw();
        }),MATCH,50);
        show(l);
    }
    String allowedCount(){
        int n=g.allowedApps().size();
        return n==0?"未选择":n+" 个";
    }
    void pickApps(boolean activate){
        close();startActivity(new Intent(this,AllowPicker.class).putExtra(AllowPicker.ACTIVATE,activate));
    }
    boolean canSupervise(){
        return UsageGate.granted(this) && Settings.canDrawOverlays(this);
    }
    String supervisionState(){
        if(!p.getBoolean("supervise",false))return "未开启";
        return canSupervise()?"已开启":"待授权";
    }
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
    // mode 0 edits preferences. Starting a session always requires a separate explicit tap.
    void supervision(int mode){
        boolean usage=UsageGate.granted(this),overlay=Settings.canDrawOverlays(this);
        boolean enabled=p.getBoolean("supervise",false);
        LinearLayout l=sheet("专注监督");
        add(l,txt("严格专注时，切到白名单外的应用会弹出提醒。请在 10 秒内返回时光林或切到白名单应用，避免树苗枯萎。",15,INK,false),MATCH,WRAP);
        gap(l,14);LinearLayout grants=box(true);grants.setBackground(bg(WHITE,18));
        item(grants,"使用情况访问权限","仅在后台识别前台应用",usage?"已允许":"去授权",usage?null:()->openAccess(mode,true));
        item(grants,"显示在其他应用上层","在系统列表里选择时光林",overlay?"已允许":"去授权",overlay?null:()->openAccess(mode,false));
        add(l,grants,MATCH,WRAP);gap(l,13);
        add(l,txt("弹窗只有“返回时光林”按钮。普通专注和休息不受影响。",13,GREY,false),MATCH,WRAP);gap(l,16);
        if(!usage || !overlay){
            add(l,button(!usage?"允许识别应用":"允许显示弹窗",true,()->openAccess(mode,!usage)),MATCH,49);
        }else{
            String action=mode!=0?"开启监督并开始专注":enabled?"保持开启":"开启专注监督";
            add(l,button(action,true,()->{
                close();p.edit().putBoolean("supervise",true).apply();
                if(mode!=0)startFocus(mode);
                else{redraw();tell("严格模式下已开启专注监督");}
            }),MATCH,49);
        }
        gap(l,9);
        add(l,button(mode!=0?"仅用倒计时，不弹窗":enabled?"关闭监督弹窗":"暂不开启",false,()->{
            close();p.edit().putBoolean("supervise",false).apply();
            if(mode!=0)startFocus(mode);else redraw();
        }),MATCH,49);
        show(l);
    }
    void startFocus(int mode){
        if(p.getBoolean("strict",false) && (!p.contains("supervise") ||
            (p.getBoolean("supervise",false) && !canSupervise()))){
            supervision(mode);return;
        }
        if(p.getBoolean("strict",false) && !g.allowedApps().isEmpty() && !UsageGate.granted(this)){
            LinearLayout l=sheet("白名单需要授权");
            add(l,txt("时光林需要使用情况访问权限来识别前台应用。授权后请重新开始专注，也可以清空名单继续。",15,GREY,false),MATCH,WRAP);
            gap(l,16);
            add(l,button("前往系统授权",true,()->{close();AllowPicker.requestAccess(this);}),MATCH,49);
            gap(l,9);add(l,button("编辑白名单",false,()->pickApps(false)),MATCH,49);show(l);
            return;
        }
        g.begin(mode);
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
                tap(row,WHITE,16,()->{
                    close();
                    try{startActivity(app);}catch(ActivityNotFoundException|SecurityException ex){tell("应用暂时无法打开");}
                });
                add(l,row,MATCH,WRAP);gap(l,6);
            }catch(android.content.pm.PackageManager.NameNotFoundException removed){}
        }
        add(l,center("本次名单已固定，结束专注后可编辑",13,GREY,false),MATCH,40);show(l);
    }
    void sounds(){
        LinearLayout l=sheet("专注环境音");
        for(int i=0;i<Grove.SOUNDS.length;i++){
            int k=i;
            item(l,Grove.SOUNDS[i],"",p.getInt("sound",0)==i?"已选":"",()->{
                close();p.edit().putInt("sound",k).apply();
                if(g.s!=null)g.refreshService();
                redraw();
            });
        }
        gap(l,10);add(l,center("专注时播放，音量跟随媒体音量",13,GREY,false),MATCH,30);show(l);
    }
    private static final String REPO="https://github.com/Napart7/ShiguangLin";
    private String installedVersion(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException impossible){return "未知版本";}
    }
    private void openProject(String path){
        String url=REPO+path;
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE));
        }catch(ActivityNotFoundException|SecurityException unavailable){
            confirm("未找到浏览器","可以复制以下地址，在其他设备中打开。\n\n"+url,"复制链接",()->{
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("时光林",url));
                tell("链接已复制");
            });
        }
    }
    private void updates(){
        LinearLayout l=sheet("检查软件更新");
        add(l,txt("当前版本  "+installedVersion(),16,GREEN,true),MATCH,28);
        gap(l,6);
        add(l,txt("点击后由浏览器打开 GitHub，核对版本号并选择 APK。时光林不会自动联网或安装更新。",14,GREY,false),MATCH,WRAP);
        gap(l,16);
        add(l,button("查看最新版本",true,()->openProject("/releases/latest")),MATCH,50);
        gap(l,17);add(l,txt("选择版本",15,INK,true),MATCH,30);gap(l,4);
        LinearLayout versions=box(true);versions.setBackground(bg(WHITE,18));
        item(versions,"1.3  ·  会动的森林","20 种树、专注完成后可取名","",()->openProject("/releases/tag/v1.3"));
        item(versions,"1.2  ·  专注监督","名单外应用弹窗和返回按钮","",()->openProject("/releases/tag/v1.2"));
        item(versions,"1.1  ·  应用白名单","仅倒计时，不显示悬浮窗","",()->openProject("/releases/tag/v1.1"));
        item(versions,"所有发布版本","含后续更新和版本说明","",()->openProject("/releases"));
        add(l,versions,MATCH,WRAP);gap(l,12);
        add(l,txt("Android 通常不允许直接降级。卸载前请先导出记录。",13,GREY,false),MATCH,WRAP);
        gap(l,9);add(l,button("GitHub 项目主页",false,()->openProject("")),MATCH,46);show(l);
    }
    void settings(){
        title("设置");
        LinearLayout version=card(3);
        item(version,"检查软件更新","选择版本或查看 GitHub 发布页","v"+installedVersion(),this::updates);
        gap(body,12);
        LinearLayout options=card(4);
        item(options,"每日目标","",p.getInt("goal",120)+" 分钟",()->number("每日专注目标（分钟）",p.getInt("goal",120),1,1440,n->{
            p.edit().putInt("goal",n).apply();redraw();
        }));
        item(options,"休息时长","",p.getInt("break",5)+" 分钟",()->number("休息时长（分钟）",p.getInt("break",5),1,60,n->{
            p.edit().putInt("break",n).apply();redraw();
        }));
        item(options,"严格模式","使用名单外应用满 10 秒则失败",p.getBoolean("strict",false)?"已开":"已关",this::strictDialog);
        item(options,"应用白名单","仅在严格模式下生效",allowedCount(),()->pickApps(false));
        item(options,"专注监督","在名单外应用上显示返回按钮",supervisionState(),()->supervision(0));
        item(options,"环境音","",Grove.SOUNDS[p.getInt("sound",0)],this::sounds);
        item(options,"树木动效","省电模式或系统关闭动画时自动静止",p.getBoolean("motion",true)?"已开":"已关",()->{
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
        gap(body,20);add(body,center("时光林  "+installedVersion()+"    ·    数据仅保存在本机",13,GREY,false),MATCH,32);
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
