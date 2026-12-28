package app.shiguanglin.local;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.Collator;
import java.util.*;

/** Local selection of launchable apps. Opening or searching the list needs no usage access. */
public final class AllowPicker extends Kit {
    static final String ACTIVATE="enableStrict";
    private final Set<String> chosen=new HashSet<>();
    private final List<App> installed=new ArrayList<>(),matches=new ArrayList<>();
    private final Rows rows=new Rows();
    private TextView save,access,empty,clear;
    private EditText search;
    private ListView list;
    private boolean permission,activate,loaded;
    static final class App {
        final String id,label;
        final ResolveInfo info;
        Drawable icon;
        App(ResolveInfo info,PackageManager pm){
            this.info=info;
            id=info.activityInfo.packageName;
            label=info.loadLabel(pm).toString().trim().replace('\n',' ');
        }
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        initRoot(true);
        activate=getIntent().getBooleanExtra(ACTIVATE,false);
        if(state==null)chosen.addAll(g.allowedApps());
        else chosen.addAll(state.getStringArrayList("chosen"));
        body=box(true);pad(body,17,0);
        add(root,body,width()>540?540:MATCH,MATCH);
        LinearLayout top=box(false);
        add(top,iconBtn("left","返回，不保存",GREEN,WHITE,this::finish),41,41);
        gap(top,10);weight(top,txt("应用白名单",22,INK,true),WRAP);
        clear=center("清空",15,GREEN,true);tap(clear,0,20,()->{chosen.clear();update();rows.notifyDataSetChanged();});
        add(top,clear,54,44);add(body,top,MATCH,66);
        access=txt("",14,INK,false);pad(access,13,12);access.setLineSpacing(dp(2),1);
        add(body,access,MATCH,WRAP);gap(body,10);
        search=new EditText(this);search.setHint("搜索应用名称或包名");search.setSingleLine();
        search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(GREY);
        search.setBackground(bg(WHITE,19));pad(search,15,0);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        add(body,search,MATCH,46);gap(body,9);
        body.setFocusableInTouchMode(true);body.requestFocus();
        list=new ListView(this);list.setAdapter(rows);list.setDivider(null);
        list.setSelector(android.R.color.transparent);list.setBackground(bg(WHITE,19));
        list.setClipToOutline(true);
        empty=center("正在读取可打开的应用…",15,GREY,false);
        LinearLayout.LayoutParams fill=size(MATCH,0);fill.weight=1;
        body.addView(list,fill);body.addView(empty,new LinearLayout.LayoutParams(fill));
        list.setEmptyView(empty);
        gap(body,10);save=button("",true,this::saveList);add(body,save,MATCH,52);gap(body,12);
        // Leave room for search results when the keyboard covers a compact display.
        body.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            access.setVisibility(b-t<dp(390)?View.GONE:View.VISIBLE);
            top.getLayoutParams().height=dp(b-t<dp(390)?48:66);
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){filter();}
            public void afterTextChanged(Editable t){}
        });
        if(state!=null)search.setText(state.getString("query",""));
        new Thread(this::load,"LaunchableApps").start();
    }
    private void load(){
        PackageManager pm=getPackageManager();
        Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String,App> apps=new LinkedHashMap<>();
        try{
            for(ResolveInfo info:pm.queryIntentActivities(i,0)){
                String id=info.activityInfo.packageName;
                if(!id.equals(getPackageName()) && info.activityInfo.exported && !apps.containsKey(id))
                    apps.put(id,new App(info,pm));
            }
        }catch(RuntimeException error){
            runOnUiThread(()->empty.setText("暂时无法读取应用，请返回后重试"));return;
        }
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            chosen.retainAll(apps.keySet());
            installed.addAll(apps.values());
            Collator order=Collator.getInstance(Locale.getDefault());
            installed.sort((a,b)->{
                int selected=Boolean.compare(chosen.contains(b.id),chosen.contains(a.id));
                return selected!=0?selected:order.compare(a.label,b.label);
            });
            loaded=true;filter();update();
        });
    }
    @Override public void onSaveInstanceState(Bundle state){
        state.putStringArrayList("chosen",new ArrayList<>(chosen));state.putString("query",search.getText().toString());
        super.onSaveInstanceState(state);
    }
    @Override public void onResume(){
        super.onResume();permission=UsageGate.granted(this);update();
    }
    private void filter(){
        String q=search.getText().toString().toLowerCase(Locale.ROOT).trim();
        matches.clear();
        for(App a:installed)if(a.label.toLowerCase(Locale.ROOT).contains(q)||a.id.toLowerCase(Locale.ROOT).contains(q))matches.add(a);
        if(loaded)empty.setText(installed.isEmpty()?"没有可选择的应用":"未找到匹配的应用");
        rows.notifyDataSetChanged();list.setSelection(0);
    }
    private void update(){
        boolean needsAccess=!permission && !chosen.isEmpty();
        if(needsAccess){
            access.setText("请在系统中允许「时光林」访问使用情况，用于识别前台应用。仅在严格专注切到后台时读取。");
            tap(access,0xffffedce,17,()->requestAccess(this));
        }else{
            access.setText("严格专注时可自由使用选中的应用。离开时光林和白名单应用满 10 秒，树苗会枯萎。");
            access.setOnClickListener(null);access.setClickable(false);access.setBackground(bg(SOFT,17));
        }
        clear.setEnabled(!chosen.isEmpty());clear.setAlpha(chosen.isEmpty()?.4f:1);
        save.setEnabled(loaded);save.setAlpha(loaded?1:.6f);
        String action=needsAccess?"去授权":activate?"保存并开启严格模式":"保存名单";
        save.setText(action+"  ·  "+chosen.size()+" 个");
    }
    private void saveList(){
        if(!chosen.isEmpty() && !UsageGate.granted(this)){requestAccess(this);return;}
        SharedPreferences.Editor editor=p.edit().putStringSet("allowedApps",new HashSet<>(chosen));
        if(activate)editor.putBoolean("strict",true);
        editor.apply();finish();
    }
    static void requestAccess(Kit host){
        Intent i=new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,Uri.parse("package:"+host.getPackageName()));
        try{host.startActivity(i);}
        catch(ActivityNotFoundException|SecurityException missing){
            try{host.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
            catch(ActivityNotFoundException|SecurityException unavailable){host.tell("请在系统设置的使用情况访问权限中允许时光林");}
        }
    }
    private class Rows extends BaseAdapter {
        public int getCount(){return matches.size();}
        public App getItem(int pos){return matches.get(pos);}
        public long getItemId(int pos){return pos;}
        public View getView(int pos,View recycled,ViewGroup parent){
            Holder h=recycled==null?new Holder():(Holder)recycled.getTag();
            App app=getItem(pos);h.bind(app);return h.row;
        }
    }
    private class Holder {
        final LinearLayout row=box(false);
        final TextView name=txt("",16,INK,true),id=txt("",11,GREY,false);
        final ImageView image=new ImageView(AllowPicker.this);
        final CheckBox check=new CheckBox(AllowPicker.this);
        Holder(){
            pad(row,13,10);row.setTag(this);add(row,image,39,39);gap(row,12);
            LinearLayout labels=box(true);
            for(TextView t:new TextView[]{name,id}){
                t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);add(labels,t,MATCH,WRAP);
                if(t==name)gap(labels,3);
            }
            weight(row,labels,WRAP);gap(row,5);
            check.setClickable(false);check.setFocusable(false);add(row,check,34,40);
        }
        void bind(App app){
            if(app.icon==null)app.icon=app.info.loadIcon(getPackageManager());
            image.setImageDrawable(app.icon);name.setText(app.label);id.setText(app.id);
            check.setChecked(chosen.contains(app.id));
            tap(row,check.isChecked()?SOFT:WHITE,15,()->{
                if(!chosen.remove(app.id))chosen.add(app.id);
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
                update();rows.notifyDataSetChanged();
            });
        }
    }
}
