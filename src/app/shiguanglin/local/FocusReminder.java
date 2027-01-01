package app.shiguanglin.local;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.view.*;
import android.widget.*;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** One visible, user-authorized overlay, scoped to the current focus session. */
final class FocusReminder {
    private final Grove app;
    private WindowManager manager;
    private View surface;
    private Runnable releaseBack;
    private boolean compact,shownOnce;

    FocusReminder(Grove app){this.app=app;}
    boolean visible(){
        // The first attach is asynchronous. A later system-hidden window stays
        // registered until Android makes it visible again or we dismiss it.
        return surface!=null && surface.getVisibility()==View.VISIBLE &&
            (!shownOnce || surface.getWindowVisibility()==View.VISIBLE);
    }

    void showFor(Session s){
        if(app.s!=s || !s.monitoring(Grove.now()) || !UsageGate.ready(app) || UsageGate.locked(app)){
            hide();return;
        }
        boolean shortScreen=app.getResources().getConfiguration().screenHeightDp<485;
        if(surface!=null && compact==shortScreen){
            if(surface.getVisibility()!=View.VISIBLE)surface.setVisibility(View.VISIBLE);
            return;
        }
        hide();
        compact=shortScreen;
        try{show(s);}
        catch(WindowManager.BadTokenException|WindowManager.InvalidDisplayException|SecurityException unavailable){
            app.health.windowRejected(Grove.now());hide();
        }
    }
    private static final class BackGesture {
        static Runnable consume(View view){
            android.window.OnBackInvokedDispatcher d=view.findOnBackInvokedDispatcher();
            if(d==null)return null;
            android.window.OnBackInvokedCallback cb=()->{};
            d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb);
            return ()->d.unregisterOnBackInvokedCallback(cb);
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
        shownOnce=false;
        ScrollView root=new ScrollView(c){
            @Override protected void onWindowVisibilityChanged(int visibility){
                super.onWindowVisibilityChanged(visibility);
                if(visibility==View.VISIBLE && (surface==null || surface==this))shownOnce=true;
            }
            @Override public void onWindowFocusChanged(boolean focused){
                super.onWindowFocusChanged(focused);
                if(focused && surface==this && app.s==s)app.health.windowFocused();
            }
            @Override protected void onDetachedFromWindow(){
                // A removed window must not suppress the next authorized reminder.
                // Let the next poll recheck the foreground, permissions and lock screen.
                if(surface==this)clearSurface();
                super.onDetachedFromWindow();
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                return event.getKeyCode()==KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event);
            }
        };
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xffe3f1e6,Kit.BG,0xffe6efe2}));
        root.setFillViewport(true);
        root.setVerticalScrollBarEnabled(false);
        LinearLayout center=new LinearLayout(c);center.setGravity(Gravity.CENTER);
        center.setPadding(dp(c,18),dp(c,14),dp(c,18),dp(c,14));
        root.addView(center,MATCH_PARENT,WRAP_CONTENT);
        LinearLayout panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);panel.setBackground(round(c,Kit.WHITE,28));
        panel.setPadding(dp(c,23),dp(c,23),dp(c,23),dp(c,23));
        int width=Math.min(354,Math.max(180,c.getResources().getConfiguration().screenWidthDp-36));
        center.addView(panel,dp(c,width),WRAP_CONTENT);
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
        row(panel,label(c,"专注计时仍在继续",15,Kit.GREY,false),WRAP_CONTENT,10);
        Button back=new Button(c);
        back.setText("返回时光林");back.setTextSize(17);back.setTextColor(Kit.WHITE);
        back.setBackground(round(c,Kit.GREEN,27));back.setStateListAnimator(null);
        back.setOnClickListener(v->{
            if(app.s!=s || s.paused || app.check() || !s.strict() || !UsageGate.ready(app) || UsageGate.locked(app)){
                hide();return;
            }
            // Launch only in response to this button, while the authorized window is visible.
            Intent i=new Intent(app,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|
                Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            try{app.startActivity(i);}
            catch(ActivityNotFoundException|SecurityException unavailable){
                Toast.makeText(c,"请从桌面打开时光林",Toast.LENGTH_SHORT).show();
            }
        });
        row(panel,back,54,22);
        // No dialog cancel listener, outside-dismiss action, keyboard, or system-bar overrides.
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(MATCH_PARENT,MATCH_PARENT,type,
            WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,PixelFormat.TRANSLUCENT);
        lp.setTitle("ShiguangLin Focus");
        manager.addView(root,lp);
        surface=root;
        if(Build.VERSION.SDK_INT>=33)releaseBack=BackGesture.consume(root);
    }
    private void clearSurface(){
        if(releaseBack!=null){releaseBack.run();releaseBack=null;}
        surface=null;manager=null;
    }
    void hide(){
        View old=surface;
        WindowManager owner=manager;
        clearSurface();
        if(old!=null){
            try{owner.removeViewImmediate(old);}catch(IllegalArgumentException alreadyRemoved){}
        }
    }
}
