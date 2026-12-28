package app.shiguanglin.local;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.function.*;

abstract class Kit extends Activity {
    static final int BG=0xfff7f8f2,INK=0xff173d30,GREEN=0xff217553,SOFT=0xffe5efe3,
      GREY=0xff64776b,WHITE=0xffffffff,RED=0xffa5543e,LINE=0xffe6ebe2;
    static final int MATCH=-1,WRAP=-2;
    Grove g;
    SharedPreferences p;
    Art art;
    LinearLayout root,body;
    ScrollView scroll;
    AlertDialog dialog;
    void initRoot(boolean resizeKeyboard){
        g=(Grove)getApplication();p=g.prefs;
        root=box(true);root.setBackgroundColor(BG);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|
            (Build.VERSION.SDK_INT>=27?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                int types=WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout();
                if(resizeKeyboard)types|=WindowInsets.Type.ime();
                Insets f=in.getInsets(types);
                v.setPadding(f.left,f.top,f.right,f.bottom);return in;
            });
        }
        setContentView(root);
    }
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    int width(){return getResources().getConfiguration().screenWidthDp;}
    LinearLayout.LayoutParams size(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    void add(LinearLayout host,View child,int w,int h){host.addView(child,size(w,h));}
    void weight(LinearLayout host,View child,int h){LinearLayout.LayoutParams lp=size(0,h);lp.weight=1;host.addView(child,lp);}
    void gap(LinearLayout host,int v){add(host,new Space(this),v,v);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    LinearLayout box(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(vertical?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);return l;
    }
    GradientDrawable bg(int color,int r){
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(r));return shape;
    }
    void tap(View v,int color,int r,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24153f2e),bg(color,r),bg(WHITE,r)));
        v.setOnClickListener(a->action.run());
    }
    TextView txt(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);
        t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setText(s);return t;
    }
    TextView center(String s,int sp,int color,boolean bold){TextView t=txt(s,sp,color,bold);t.setGravity(Gravity.CENTER);return t;}
    TextView button(String s,boolean main,Runnable action){
        TextView t=center(s,17,main?WHITE:GREEN,true);tap(t,main?GREEN:SOFT,30,action);return t;
    }
    Glyph icon(String key,int color){return new Glyph(this,key,color);}
    View iconBtn(String key,String label,int color,int fill,Runnable r){
        Glyph v=icon(key,color);v.setContentDescription(label);pad(v,10,10);tap(v,fill,30,r);return v;
    }
    void title(String s){
        gap(body,11);add(body,txt(s,29,INK,true),MATCH,46);gap(body,11);
    }
    void section(String s){
        gap(body,14);add(body,txt(s,15,GREY,true),MATCH,33);gap(body,4);
    }
    LinearLayout card(int pad){
        LinearLayout l=box(true);l.setBackground(bg(WHITE,22));pad(l,pad,pad);add(body,l,MATCH,WRAP);return l;
    }
    void item(LinearLayout parent,String title,String desc,String value,Runnable action){
        LinearLayout l=box(false),left=box(true);pad(l,15,13);
        add(left,txt(title,16,INK,true),MATCH,WRAP);
        if(!desc.isEmpty()){gap(left,4);add(left,txt(desc,13,GREY,false),MATCH,WRAP);}
        weight(l,left,WRAP);gap(l,8);
        if(!value.isEmpty())add(l,txt(value,14,GREEN,true),WRAP,WRAP);
        if(action!=null){gap(l,4);add(l,icon("right",GREY),16,16);tap(l,0,16,action);}
        add(parent,l,MATCH,WRAP);
    }
    LinearLayout segments(String[] titles,int selected,IntConsumer action){
        LinearLayout group=box(false);group.setBackground(bg(0xffe8eee5,26));pad(group,4,4);
        for(int i=0;i<titles.length;i++){
            int k=i;
            TextView l=center(titles[i],14,i==selected?GREEN:GREY,i==selected);
            tap(l,i==selected?WHITE:0,24,()->action.accept(k));weight(group,l,36);
        }return group;
    }
    void tell(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void close(){if(dialog!=null)dialog.dismiss();dialog=null;}
    LinearLayout sheet(String name){
        close();LinearLayout panel=box(true);pad(panel,18,20);
        add(panel,txt(name,21,INK,true),MATCH,38);gap(panel,9);return panel;
    }
    void show(LinearLayout panel){
        ScrollView sv=new ScrollView(this);sv.addView(panel);sv.setVerticalScrollBarEnabled(false);
        dialog=new AlertDialog.Builder(this).setView(sv).create();
        dialog.getWindow().setBackgroundDrawable(bg(BG,26));dialog.show();
        dialog.getWindow().setLayout(dp(Math.min(414,width()-30)),WRAP);
    }
    void confirm(String name,String desc,String yes,Runnable accept){
        LinearLayout l=sheet(name);add(l,txt(desc,15,GREY,false),MATCH,WRAP);gap(l,20);
        LinearLayout r=box(false);weight(r,button("取消",false,this::close),48);gap(r,10);
        weight(r,button(yes,true,()->{close();accept.run();}),48);add(l,r,MATCH,WRAP);show(l);
    }
    void input(String name,String initial,String hint,int max,Consumer<String> accept){
        LinearLayout l=sheet(name);EditText e=new EditText(this);
        e.setSingleLine(max<100);e.setMaxLines(max<100?1:6);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setText(initial);e.setSelection(e.length());e.setHint(hint);
        add(l,e,MATCH,WRAP);gap(l,15);
        add(l,button("保存",true,()->{String s=e.getText().toString().trim();close();accept.accept(s);}),MATCH,48);
        show(l);e.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    void number(String name,int value,int min,int max,IntConsumer accept){
        LinearLayout l=sheet(name);
        NumberPicker picker=new NumberPicker(this);picker.setMinValue(min);picker.setMaxValue(max);
        picker.setValue(value);picker.setWrapSelectorWheel(false);add(l,picker,MATCH,160);gap(l,12);
        add(l,button("确定",true,()->{picker.clearFocus();int n=picker.getValue();close();accept.accept(n);}),MATCH,48);show(l);
    }
    static String duration(long seconds){
        long m=seconds/60;
        if(seconds==0)return "0 分钟";
        if(m==0)return seconds+" 秒";
        if(m<60)return m+" 分钟";
        return m/60+" 小时"+(m%60==0?"":" "+m%60+" 分钟");
    }
    static String clock(long seconds){return String.format(java.util.Locale.US,"%02d:%02d",seconds/60,seconds%60);}
}
