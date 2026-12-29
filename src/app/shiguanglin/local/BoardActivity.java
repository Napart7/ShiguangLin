package app.shiguanglin.local;

import android.content.*;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import java.io.UnsupportedEncodingException;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import static app.shiguanglin.local.ForestBoard.*;

/** Browsing the board never posts data. Only GitHub's signed-in author can publish an issue. */
public final class BoardActivity extends Kit {
    private static final String PREF="boardLogin";
    private ForestScore local;
    private LocalDate today;
    private int tab,limit=30;
    private String lookup,problem;
    private Table table;
    private boolean waitingForGitHub;
    private Thread request;
    private final Runnable midnight=()->{if(!isFinishing()){measure();paint();planMidnight();}};

    @Override public void onCreate(Bundle state){
        super.onCreate(state);initRoot(false);
        if(g.art==null)g.art=new Art(this);
        art=g.art;
        lookup=p.getString(PREF,"");
        if(state!=null)tab=state.getInt("tab");
        refresh();
    }
    private void measure(){
        Instant now=Instant.now();today=now.atZone(ForestScore.ZONE).toLocalDate();
        local=ForestScore.from(g.records.all(),now);
    }
    private void planMidnight(){
        g.handler.removeCallbacks(midnight);
        long next=today.plusDays(1).atStartOfDay(ForestScore.ZONE).toInstant().toEpochMilli();
        g.handler.postDelayed(midnight,Math.max(500,next-System.currentTimeMillis()+200));
    }
    @Override protected void onResume(){
        super.onResume();
        if(!LocalDate.now(ForestScore.ZONE).equals(today)){measure();paint();}
        planMidnight();
        if(waitingForGitHub){waitingForGitHub=false;refresh();}
    }
    @Override protected void onPause(){g.handler.removeCallbacks(midnight);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("tab",tab);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){
        if(request!=null)request.interrupt();
        close();super.onDestroy();
    }
    private void refresh(){
        if(request!=null)return;
        measure();problem=null;
        request=new Thread(()->{
            try{
                Table list=ForestBoard.fetch(ForestBoard::page);
                runOnUiThread(()->complete(list,null));
            }catch(Exception error){
                String message=error instanceof Limited?"GitHub 请求次数已达上限，请稍后刷新":"暂时无法读取 GitHub 榜单，请检查网络后刷新";
                runOnUiThread(()->complete(null,message));
            }
        },"ForestLeaderboard");
        paint();request.start();
    }
    private void complete(Table next,String message){
        if(isFinishing() || isDestroyed())return;
        request=null;problem=message;
        if(next!=null)table=next;
        paint();
    }
    private void paint(){
        root.removeAllViews();
        LinearLayout header=box(false);pad(header,14,0);
        add(header,iconBtn("left","返回统计",GREEN,WHITE,this::finish),42,42);
        weight(header,center("云端排行榜",20,INK,true),WRAP);
        TextView reload=center(request!=null?"读取中":"刷新",14,GREEN,true);
        if(request==null)tap(reload,SOFT,19,this::refresh);
        add(header,reload,58,38);add(root,header,width()>540?540:MATCH,65);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        body=box(true);pad(body,17,0);scroll.addView(body);
        add(root,scroll,width()>540?540:MATCH,MATCH);
        gap(body,5);
        LinearLayout mine=card(17);
        LinearLayout top=box(false);
        add(top,icon("sprout",GREEN),23,23);gap(top,8);
        weight(top,txt("我的林地",17,INK,true),WRAP);
        add(top,txt("本机成绩",12,GREY,false),WRAP,WRAP);
        add(mine,top,MATCH,28);gap(mine,13);
        LinearLayout data=box(false);
        for(int k=0;k<3;k++){
            LinearLayout col=box(true);
            String label=k==0?local.trees+" 棵":k==1?time(local.seconds):local.streak+" 天";
            TextView v=center(label,19,GREEN,true);v.setTypeface(Typeface.DEFAULT_BOLD);v.setMaxLines(1);
            v.setAutoSizeTextTypeUniformWithConfiguration(10,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            add(col,v,MATCH,29);add(col,center(k==0?"成活树木":k==1?"累计时长":"连续达标",12,GREY,false),MATCH,22);
            weight(data,col,WRAP);
        }
        add(mine,data,MATCH,WRAP);gap(mine,10);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(ForestScore.GOAL_MINUTES*60);bar.setProgress(local.todaySeconds);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        add(mine,bar,MATCH,9);gap(mine,5);
        add(mine,txt("今日 "+(local.todaySeconds/60)+" / "+ForestScore.GOAL_MINUTES+" 分钟  ·  "+
            (local.todaySeconds>=bar.getMax()?"已达标":"还需 "+((bar.getMax()-local.todaySeconds+59)/60)+" 分钟"),13,GREY,false),MATCH,WRAP);
        gap(mine,13);
        Row account=table==null?null:table.byName(lookup);
        boolean same=account!=null && account.matches(local,today);
        TextView post=button(local.trees==0?"种下第一棵树后可参榜":same?"管理公开成绩":account==null?"提交成绩":"更新公开成绩",true,same?this::manage:this::submit);
        if(local.trees==0 && account==null){post.setEnabled(false);post.setAlpha(.56f);}
        if(account!=null && local.trees==0)post.setText("管理公开成绩");
        add(mine,post,MATCH,46);
        if(!lookup.isEmpty()){
            gap(mine,7);
            String status=table==null?"等待核对":account==null?"未找到公开成绩":same?"已与本机一致":"与本机成绩不同";
            TextView selected=center("@"+lookup+" · "+status+"  ›",13,GREEN,false);
            tap(selected,0,12,this::manage);add(mine,selected,MATCH,40);
        }
        gap(body,16);
        add(body,segments(TABS,tab,k->{tab=k;limit=30;paint();}),MATCH,44);
        gap(body,10);
        String desc=tab==0?"只统计成活的树，点选参榜者可查看树种。":tab==1?"按有效专注秒数排名，时长显示为时、分、秒。":
            "北京时间每天满 60 分钟算达标。今天尚未达标时保留昨日连续天数，漏掉整天后归零。";
        add(body,txt(desc,13,GREY,false),MATCH,WRAP);gap(body,10);
        LinearLayout rows=card(12);
        if(problem!=null)add(rows,center(problem+(table!=null?"，下方保留上次结果":""),14,RED,false),MATCH,WRAP);
        if(table!=null){
            List<Row> ordered=table.sorted(tab,today);
            if(ordered.isEmpty()){
                gap(rows,10);add(rows,icon("trees",GREEN),38,38);gap(rows,7);
                add(rows,center(table.count()==0?"还没有公开成绩":"本榜暂时无人达标",16,INK,true),MATCH,30);
                add(rows,center(table.count()==0?"成为第一位种树的人吧":"完成每日目标后，记得更新成绩",13,GREY,false),MATCH,25);
                gap(rows,10);
            }else{
                int rank=0;long before=-1;
                for(int i=0;i<ordered.size();i++){
                    Row r=ordered.get(i);
                    long metric=r.metric(tab,today);
                    rank=ForestBoard.rank(i,metric,before,rank);before=metric;
                    if(i<limit || r==account)addRow(rows,r,rank,metric,r==account);
                }
                if(limit<ordered.size())add(rows,button("查看更多",false,()->{
                    int y=scroll.getScrollY();limit+=30;paint();scroll.post(()->scroll.scrollTo(0,y));
                }),MATCH,43);
            }
        }else if(request!=null)add(rows,center("正在读取公开成绩…",14,GREY,false),MATCH,50);
        else add(rows,button("重新加载",false,this::refresh),MATCH,44);
        gap(body,11);
        add(body,txt("GitHub 公开榜 · 成绩由参与者自行提交。每个账号取最新有效帖，同分并列。",12,GREY,false),MATCH,WRAP);
        gap(body,5);
        TextView details=center("参榜规则与退出方式  ›",14,GREEN,true);
        tap(details,0,14,this::rules);add(body,details,MATCH,44);gap(body,26);
    }
    private void addRow(LinearLayout rows,Row r,int rank,long amount,boolean selected){
        LinearLayout line=box(false);pad(line,5,5);
        TextView badge=center(Integer.toString(rank),14,rank<4?0xff905915:GREY,true);
        if(rank<4)badge.setBackground(bg(0xffffefcd,16));
        add(line,badge,32,32);gap(line,6);
        ImageView tree=new ImageView(this);tree.setImageBitmap(art.thumbnail(r.favorite()));
        tree.setScaleType(ImageView.ScaleType.FIT_CENTER);add(line,tree,33,39);gap(line,7);
        TextView login=txt(r.login,15,INK,true);login.setSingleLine();login.setEllipsize(TextUtils.TruncateAt.END);
        weight(line,login,WRAP);gap(line,4);
        add(line,txt(value(tab,amount),15,GREEN,true),WRAP,WRAP);
        tap(line,selected?SOFT:0,15,()->profile(r));add(rows,line,MATCH,57);
    }
    private void profile(Row r){
        LinearLayout panel=sheet("@"+r.login);
        add(panel,txt(r.trees+" 棵  ·  "+time(r.seconds)+"  ·  连续达标 "+r.metric(2,today)+" 天",14,GREEN,true),MATCH,WRAP);
        gap(panel,15);
        LinearLayout line=null;int n=0;
        for(int i=0;i<r.species.length;i++)if(r.species[i]>0){
            if(n%3==0){line=box(false);add(panel,line,MATCH,102);}
            LinearLayout tile=box(true);ImageView image=new ImageView(this);
            image.setImageBitmap(art.thumbnail(i));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            add(tile,image,MATCH,62);
            add(tile,center(Grove.TREES[i]+" × "+r.species[i],12,INK,false),MATCH,36);
            weight(line,tile,WRAP);n++;
        }
        while(n%3!=0){weight(line,new Space(this),1);n++;}
        gap(panel,10);add(panel,button("查看公开成绩帖",false,()->openPage(WEB+"/"+r.number)),MATCH,46);show(panel);
    }
    private void rules(){
        LinearLayout l=sheet("参榜规则");
        add(l,txt("成活的树和对应专注时长计入总榜。每天按北京时间累计 60 分钟算达标，跨午夜按两天拆分。个人目标不影响榜单。时间榜按秒排名，未达标者不进入持之以恒榜。",15,INK,false),MATCH,WRAP);
        gap(l,13);
        add(l,txt("浏览只读取公开成绩。参榜时，GitHub 会公开发帖账号、各树种数量、总棵数、专注总秒数、连续天数及末次达标日期。每次更新都要在 GitHub 确认。请勿填写笔记或隐私信息。",14,GREY,false),MATCH,WRAP);
        gap(l,12);
        add(l,txt("关闭自己的全部成绩帖后，刷新即可下榜。关闭不会删除公开历史。修改本地记录后需要重新提交。",14,GREY,false),MATCH,WRAP);
        gap(l,15);add(l,button("知道了",true,this::close),MATCH,46);show(l);
    }
    private void manage(){
        LinearLayout l=sheet("管理参榜账号");
        add(l,txt("本机只记住你输入的公开用户名。可在 GitHub 关闭自己所有成绩帖后刷新下榜，已公开内容可能仍可查看。",14,INK,false),MATCH,WRAP);
        Row r=table==null?null:table.byName(lookup);
        gap(l,14);
        add(l,button("前往 GitHub 管理",true,()->openPage(r==null?WEB:WEB+"/"+r.number)),MATCH,46);
        gap(l,8);add(l,button("清除本机账号标记",false,()->{
            close();lookup="";p.edit().remove(PREF).apply();paint();
        }),MATCH,46);show(l);
    }
    private void submit(){
        if(table==null || problem!=null || request!=null){
            tell("请先刷新并读取公开成绩，避免重复发帖");if(request==null)refresh();return;
        }
        if(local.trees==0){manage();return;}
        LinearLayout l=sheet("确认公开成绩");
        add(l,txt("打开预填页时，以下汇总将随网址发往 GitHub。确认发布后，账号及成绩会在 "+REPO+" 的 Issues 中公开。",14,INK,false),MATCH,WRAP);
        gap(l,10);
        add(l,txt("成活 "+local.trees+" 棵  ·  "+time(local.seconds)+"  ·  连续 "+local.streak+" 天",16,GREEN,true),MATCH,WRAP);gap(l,6);
        final String payload=report(local);
        StringJoiner distribution=new StringJoiner("、");
        for(int i=0;i<local.species.length;i++)if(local.species[i]!=0)distribution.add(Grove.TREES[i]+" × "+local.species[i]);
        add(l,txt(distribution.toString(),13,GREY,false),MATCH,WRAP);gap(l,5);
        add(l,txt("末次达标日期  "+(local.lastDay==null?"无":local.lastDay)+"。不含笔记、树名、标签、白名单或具体专注时段。",13,GREY,false),MATCH,WRAP);
        gap(l,14);
        EditText name=new EditText(this);name.setSingleLine();name.setHint("你的 GitHub 用户名");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(39)});
        name.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_FORCE_ASCII|
            android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        name.setImeHintLocales(android.os.LocaleList.forLanguageTags("en-US"));
        name.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        name.setText(lookup);name.setSelection(name.length());add(l,name,MATCH,50);
        TextView hint=txt("",13,GREY,false);gap(l,6);add(l,hint,MATCH,WRAP);gap(l,14);
        TextView go=button("",true,()->{
            String login=name.getText().toString().trim();
            if(!validLogin(login))return;
            if(!payload.equals(report(local))){close();tell("成绩已更新，请重新确认");return;}
            Row old=table.byName(login);
            String url;
            try{url=old==null?submitUrl(payload):WEB+"/"+old.number;}
            catch(UnsupportedEncodingException impossible){return;}
            if(old!=null){
                copyReport(payload);
                tell("已复制，请编辑原帖并替换正文");
            }
            if(openPage(url)){lookup=login;p.edit().putString(PREF,login).apply();}
        });
        Runnable validate=()->{
            String login=name.getText().toString().trim();
            boolean valid=validLogin(login);
            Row old=valid?table.byName(login):null;
            go.setEnabled(valid);go.setAlpha(valid?1f:.45f);
            go.setText(old==null?"前往 GitHub 确认发布":"复制成绩并打开原帖");
            hint.setText(!valid?"请输入公开用户名，用来查找已有成绩。无需密码或令牌。":
                old==null?"发布时保留标题「"+TITLE+"」。若未自动填入正文，可先复制再粘贴。":
                "已有成绩帖 #"+old.number+"。打开原帖的「…」菜单，选 Edit，替换全部正文并保存。请勿追加评论。");
        };
        name.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){validate.run();}
        });
        validate.run();add(l,go,MATCH,48);gap(l,8);
        LinearLayout row=box(false);
        weight(row,button("复制成绩正文",false,()->{copyReport(payload);tell("已复制，标题请填写「"+TITLE+"」");}),44);
        gap(row,8);weight(row,button("取消",false,this::close),44);
        add(l,row,MATCH,44);show(l);
    }
    private void copyReport(String payload){
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("时光林公开成绩",payload));
    }
    private boolean openPage(String url){
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
            waitingForGitHub=true;close();return true;
        }catch(ActivityNotFoundException|SecurityException e){
            tell("无法打开 GitHub，请检查浏览器");return false;
        }
    }
}
