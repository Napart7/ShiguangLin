package app.shiguanglin.local;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** A short-lived, user-enabled reminder during the existing strict-mode grace period. */
final class FocusReminder {
    private final Grove app;
    private WindowManager manager;
    private View surface;
    private TextView countdown;
    private int lastSecond=-1;
    private long failedAt=-1;

    FocusReminder(Grove app){this.app=app;}

    void update(Session s){
        long now=Grove.now();
        if(!s.showReminder(now) || failedAt==s.away || !Settings.canDrawOverlays(app) || app.gate.asleep()){
            hide();return;
        }
        if(surface==null){
            try{
                show(s);
            }catch(WindowManager.BadTokenException|WindowManager.InvalidDisplayException|SecurityException ex){
                // Respect system restrictions. The timer and progress notification still work.
                failedAt=s.away;hide();return;
            }
        }
        int seconds=(int)Math.max(1,(s.deadline()-now+999)/1000);
        if(seconds!=lastSecond){
            countdown.setText(s.failed()?seconds+" 秒后树苗将枯萎":"本次专注还剩 "+seconds+" 秒");
            lastSecond=seconds;
        }
    }

    private int dp(Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    private GradientDrawable round(Context c,int color,int corner){
        GradientDrawable result=new GradientDrawable();
        result.setCornerRadius(dp(c,corner));result.setColor(color);return result;
    }
    private TextView label(Context c,String value,int size,int color,boolean bold){
        TextView t=new TextView(c);
        t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return t;
    }
    private void row(LinearLayout parent,View child,int height,int margin){
        Context c=parent.getContext();
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,height==WRAP_CONTENT?height:dp(c,height));
        lp.topMargin=dp(c,margin);parent.addView(child,lp);
    }
    private void show(Session s){
        int type=WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        Context base=app;
        if(Build.VERSION.SDK_INT>=30){
            Display display=app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if(display==null)throw new WindowManager.InvalidDisplayException();
            base=app.createDisplayContext(display).createWindowContext(type,null);
        }
        Context c=new ContextThemeWrapper(base,R.style.AppTheme);
        manager=base.getSystemService(WindowManager.class);
        ScrollView root=new ScrollView(c);
        root.setBackgroundColor(0xc9163029);root.setFillViewport(true);
        root.setVerticalScrollBarEnabled(false);
        LinearLayout center=new LinearLayout(c);center.setGravity(Gravity.CENTER);
        center.setPadding(dp(c,18),dp(c,14),dp(c,18),dp(c,14));
        root.addView(center,MATCH_PARENT,WRAP_CONTENT);
        LinearLayout panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);panel.setBackground(round(c,Kit.BG,28));
        panel.setPadding(dp(c,23),dp(c,23),dp(c,23),dp(c,23));
        int width=Math.min(354,Math.max(180,c.getResources().getConfiguration().screenWidthDp-36));
        center.addView(panel,dp(c,width),WRAP_CONTENT);
        boolean compact=c.getResources().getConfiguration().screenHeightDp<485;
        TextView mark=label(c,"时光林  ·  严格专注",14,Kit.GREEN,true);
        mark.setPadding(dp(c,14),dp(c,7),dp(c,14),dp(c,7));
        mark.setBackground(round(c,Kit.SOFT,22));
        panel.addView(mark,WRAP_CONTENT,WRAP_CONTENT);
        if(!compact){
            ImageView tree=new ImageView(c);
            if(app.art==null)app.art=new Art(app);
            tree.setImageBitmap(app.art.thumbnail(s.species));
            tree.setScaleType(ImageView.ScaleType.FIT_CENTER);row(panel,tree,116,14);
        }
        row(panel,label(c,"当前应用不在白名单",21,Kit.INK,true),WRAP_CONTENT,16);
        countdown=label(c,"",16,Kit.RED,true);row(panel,countdown,WRAP_CONTENT,10);
        Button back=new Button(c);
        back.setText("返回时光林");back.setTextSize(17);back.setTextColor(Kit.WHITE);
        back.setBackground(round(c,Kit.GREEN,27));back.setStateListAnimator(null);
        back.setOnClickListener(v->{
            long tap=Grove.now();
            if(app.s!=s || !s.showReminder(tap)){hide();return;}
            // Launch only in response to this button, while the authorized window is visible.
            Intent i=new Intent(app,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|
                Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            try{app.startActivity(i);s.requestingReturn(tap);}
            catch(ActivityNotFoundException|SecurityException unavailable){hide();failedAt=s.away;}
        });
        row(panel,back,54,22);
        // No dialog cancel listener, outside-dismiss action, keyboard, or system-bar overrides.
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(MATCH_PARENT,MATCH_PARENT,type,
            WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT);
        lp.setTitle("ShiguangLin Focus");
        manager.addView(root,lp);
        surface=root;
    }
    void hide(){
        if(surface!=null){
            try{manager.removeViewImmediate(surface);}catch(IllegalArgumentException alreadyRemoved){}
        }
        surface=null;manager=null;countdown=null;lastSecond=-1;
    }
}
