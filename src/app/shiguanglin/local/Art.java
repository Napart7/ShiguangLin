package app.shiguanglin.local;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.*;
import java.util.List;
import java.util.function.Consumer;

/** All illustrations share a 960 x 1050 drawing space with the root at (480, 990). */
final class Art {
    static final int WITHERED=20, SPROUT=21;
    private static final int[] IDS={
        R.drawable.tree0,R.drawable.tree1,R.drawable.tree2,R.drawable.tree3,
        R.drawable.tree4,R.drawable.tree5,R.drawable.tree6,R.drawable.tree7,
        R.drawable.tree10,R.drawable.tree11,R.drawable.tree12,R.drawable.tree13,
        R.drawable.tree14,R.drawable.tree15,R.drawable.tree16,R.drawable.tree17,
        R.drawable.tree18,R.drawable.tree19,R.drawable.tree20,R.drawable.tree21,
        R.drawable.tree8,R.drawable.tree9
    };
    private final Grove app;
    private final PowerManager power;
    private final Bitmap valley;
    private final LruCache<Season,Bitmap> meadows=new LruCache<>(2);
    private final SeasonMotion weather=new SeasonMotion();
    private Bitmap night,dusk;
    private final LruCache<Integer,Bitmap> large=new LruCache<>(4);
    private final Bitmap[] small=new Bitmap[IDS.length];
    private final Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF sprite=new RectF(0,0,960,1050);
    private final TreeMotion wind=new TreeMotion();
    private DreamMotion dream;

    Art(Context context){
        app=(Grove)context.getApplicationContext();
        power=app.getSystemService(PowerManager.class);
        valley=BitmapFactory.decodeResource(app.getResources(),R.drawable.valley);
    }
    private Bitmap meadow(Season season){
        Bitmap image=meadows.get(season);
        if(image==null){
            int resource;
            switch(season){
                case SPRING:resource=R.drawable.grove_spring;break;
                case SUMMER:resource=R.drawable.grove_summer;break;
                case AUTUMN:resource=R.drawable.grove_autumn;break;
                default:resource=R.drawable.grove_winter;
            }
            image=BitmapFactory.decodeResource(app.getResources(),resource);
            image.prepareToDraw();
            meadows.put(season,image);
        }
        return image;
    }
    private Bitmap background(int id){
        if(id==17){
            if(night==null)night=BitmapFactory.decodeResource(app.getResources(),R.drawable.starlight);
            return night;
        }
        if(id==18){
            if(dusk==null)dusk=BitmapFactory.decodeResource(app.getResources(),R.drawable.sunset);
            return dusk;
        }
        return valley;
    }
    private Bitmap bitmap(int id){
        Bitmap image=large.get(id);
        if(image==null){
            image=BitmapFactory.decodeResource(app.getResources(),IDS[id]);
            large.put(id,image);
        }
        return image;
    }
    Bitmap thumbnail(int id){
        // Field never competes with the dial in the full-size cache, even with fifteen species.
        if(small[id]==null){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=2;
            small[id]=BitmapFactory.decodeResource(app.getResources(),IDS[id],options);
        }
        return small[id];
    }

    private void shade(Canvas c,float x,float y,float size){
        shadow.setColor(0x1b34572f);
        c.drawOval(x-size*.34f,y-size*.047f,x+size*.34f,y+size*.057f,shadow);
        shadow.setColor(0x2934572f);
        c.drawOval(x-size*.22f,y-size*.029f,x+size*.22f,y+size*.033f,shadow);
    }

    private void tree(Canvas c,int id,float x,float y,float size,float time,boolean moving,boolean tiny){
        c.save();
        c.translate(x,y);
        c.scale(size/960f,size/960f);
        if(moving && id>=17 && id<=19){
            // The moon, lanterns and whale have independent artwork registered to the canopy.
            c.rotate(TreeMotion.breeze(time,id)*1.03f);
            c.translate(-480,-990);
            if(dream==null)dream=new DreamMotion(app);
            dream.draw(c,id,time);
        }else{
            c.translate(-480,-990);
            Bitmap source=tiny?thumbnail(id):bitmap(id);
            if(moving && id!=WITHERED)wind.draw(c,source,id,time,tiny,brush);
            else c.drawBitmap(source,null,sprite,brush);
        }
        c.restore();
    }

    /** Only a visible, focused surface advances its local animation clock. */
    abstract class Scene extends View {
        private long lastFrame,checkPowerAt,elapsed;
        private boolean powerSave,pending;
        private final Rect visibleArea=new Rect();
        private final Runnable frame=()->{
            pending=false;
            if(visible())invalidate();
        };
        private final ViewTreeObserver.OnScrollChangedListener scrolled=()->{
            if(visible())invalidate();else stopFrames();
        };
        Scene(Context c){super(c);}
        private boolean visible(){
            return isAttachedToWindow() && hasWindowFocus() && getWindowVisibility()==VISIBLE &&
                isShown() && getLocalVisibleRect(visibleArea);
        }
        private void stopFrames(){
            if(pending)removeCallbacks(frame);
            pending=false;
            lastFrame=0;
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            getViewTreeObserver().addOnScrollChangedListener(scrolled);
        }
        @Override protected void onDetachedFromWindow(){
            getViewTreeObserver().removeOnScrollChangedListener(scrolled);
            stopFrames();
            super.onDetachedFromWindow();
        }
        @Override public void onVisibilityAggregated(boolean visible){
            super.onVisibilityAggregated(visible);
            if(visible)invalidate();else stopFrames();
        }
        @Override public void onWindowFocusChanged(boolean focused){
            super.onWindowFocusChanged(focused);
            if(focused){checkPowerAt=0;invalidate();}else stopFrames();
        }
        boolean live(){return true;}
        int delay(){return 20;}
        abstract void paintScene(Canvas canvas,float time,boolean moving);
        @Override protected final void onDraw(Canvas canvas){
            long now=SystemClock.uptimeMillis();
            if(now>=checkPowerAt){
                powerSave=power.isPowerSaveMode();
                checkPowerAt=now+1000;
            }
            boolean animate=live() && app.prefs.getBoolean("motion",true) && !powerSave &&
                ValueAnimator.areAnimatorsEnabled();
            if(animate && visible()){
                if(lastFrame!=0)elapsed+=Math.min(100,now-lastFrame);
                lastFrame=now;
                if(!pending){
                    postOnAnimationDelayed(frame,delay());
                    pending=true;
                }
            }else stopFrames();
            paintScene(canvas,elapsed*.001f,animate);
        }
    }

    final class Portrait extends Scene {
        final int species;
        Portrait(Context c,int id){super(c);species=id;}
        @Override boolean live(){return species!=WITHERED;}
        @Override void paintScene(Canvas c,float time,boolean moving){
            float w=Math.min(getWidth(),getHeight()*960f/1050f)*.94f;
            float x=getWidth()*.5f,y=getHeight()*.5f+w*(990-525)/960f;
            shade(c,x,y,w);
            tree(c,species,x,y,w,time,moving,false);
        }
    }

    final class Dial extends Scene {
        int minutes,type;
        float fraction;
        boolean editable,active,rest,paused,tracking;
        Runnable update;
        private final Path clip=new Path();
        private final RectF bounds=new RectF();
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Dial(Context c){super(c);}
        void progress(float progress,boolean paused){
            float next=Math.max(0,Math.min(1,progress));
            if(next!=fraction || this.paused!=paused){
                fraction=next;
                this.paused=paused;
                invalidate();
            }
        }
        @Override boolean live(){return !rest && !paused;}
        @Override void paintScene(Canvas c,float time,boolean moving){
            float m=Math.min(getWidth(),getHeight())/2f;
            float x=getWidth()/2f,y=getHeight()/2f,r=m*.91f,b=m*.834f;
            bounds.set(x-b,y-b,x+b,y+b);
            clip.rewind();clip.addCircle(x,y,b,Path.Direction.CW);
            c.save();c.clipPath(clip);
            c.drawBitmap(background(rest?-1:type),null,bounds,brush);
            if(!rest){
                // Match the height of the sprout to the first young tree and dissolve at the roots.
                float growth=active?fraction:1;
                float blend=TreeMotion.smooth((growth-.08f)/.075f);
                float size=b*(.38f+.79f*TreeMotion.smooth((growth-.08f)/.92f));
                float base=y+b*.58f;
                shade(c,x,base,size);
                if(blend<1){
                    brush.setAlpha(Math.round(255*(1-blend)));
                    tree(c,SPROUT,x,base,b*(.75f+.34f*TreeMotion.smooth(growth/.15f)),time,moving,false);
                    brush.setAlpha(255);
                }
                if(blend>0){
                    if(blend<1)c.saveLayerAlpha(bounds,Math.round(255*blend));
                    tree(c,type,x,base,size,time,moving,false);
                    if(blend<1)c.restore();
                }
            }
            c.restore();
            pen.setColor(0xffd9e6d8);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(m*.044f);
            c.drawCircle(x,y,r,pen);
            pen.setColor(0xff217958);pen.setStrokeCap(Paint.Cap.ROUND);
            float a=360*(editable?minutes/180f:fraction);
            if(a>0)c.drawArc(x-r,y-r,x+r,y+r,-90,a,false,pen);
            if(editable || active){
                float u=x+r*(float)Math.sin(Math.toRadians(a)),v=y-r*(float)Math.cos(Math.toRadians(a));
                pen.setStyle(Paint.Style.FILL);pen.setColor(0xff207555);c.drawCircle(u,v,m*.077f,pen);
                pen.setColor(0xfffffdf2);c.drawCircle(u,v,m*.038f,pen);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!editable)return super.onTouchEvent(e);
            float dx=e.getX()-getWidth()/2f,dy=e.getY()-getHeight()/2f;
            double dist=Math.hypot(dx,dy);
            int act=e.getActionMasked();
            if(act==MotionEvent.ACTION_DOWN){
                tracking=dist>Math.min(getHeight(),getWidth())*.34;
                if(!tracking)return super.onTouchEvent(e);
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if(!tracking)return super.onTouchEvent(e);
            if(act==MotionEvent.ACTION_UP || act==MotionEvent.ACTION_CANCEL){
                getParent().requestDisallowInterceptTouchEvent(false);tracking=false;
                return true;
            }
            double degrees=Math.toDegrees(Math.atan2(dx,-dy));
            if(degrees<0)degrees+=360;
            int m=(int)Math.round(degrees/10)*5;
            if(m==0 && minutes>=150)m=180;
            minutes=Math.max(1,m);update.run();invalidate();return true;
        }
    }

    final class Field extends Scene {
        private final Entry[] slots;
        private final RectF[] frames;
        private final Path clip=new Path();
        private final RectF bounds=new RectF();
        private static final int FADE_MS=480;
        private Season season,previous;
        private Bitmap landscape,prior;
        private long changedAt;
        private int pressed=-1;
        private float downX,downY;
        private final int slop;
        Consumer<Entry> onTree;
        Field(Context c,List<Entry> entries,Season initial){
            super(c);
            season=initial;
            landscape=meadow(initial);
            slots=entries.toArray(new Entry[0]);
            frames=new RectF[slots.length];
            for(int i=0;i<slots.length;i++)frames[i]=new RectF();
            slop=ViewConfiguration.get(c).getScaledTouchSlop();
        }
        void setSeason(Season next){
            if(next==season)return;
            long now=SystemClock.uptimeMillis();
            long elapsed=now-changedAt;
            boolean reversing=next==previous && elapsed<FADE_MS;
            Bitmap target=reversing?prior:meadow(next);
            // Reverse in place, or start a new fade from the more visible of the two scenes.
            if(reversing || prior==null || elapsed>=FADE_MS/2){
                previous=season;
                prior=landscape;
            }
            changedAt=reversing?now-(FADE_MS-elapsed):now;
            landscape=target;
            season=next;
            invalidate();
        }
        private void atmosphere(Canvas c,float time,boolean near,float amount){
            c.save();
            c.scale(getWidth()/1260f,getHeight()/840f);
            if(previous!=null)weather.draw(c,previous,time,near,1-amount);
            weather.draw(c,season,time,near,amount);
            c.restore();
        }
        @Override int delay(){return 42;}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            bounds.set(0,0,w,h);
            clip.rewind();clip.addRoundRect(bounds,w*.065f,w*.065f,Path.Direction.CW);
            GroveLayout.arrange(slots.length,w,h,(i,x,y,size)->{
                frames[i].set(x-size*.5f,y-size*990/960,x+size*.5f,y+size*60/960);
            });
        }
        @Override void paintScene(Canvas c,float time,boolean moving){
            c.save();c.clipPath(clip);
            float amount=prior==null || !moving?1:TreeMotion.smooth((SystemClock.uptimeMillis()-changedAt)/(float)FADE_MS);
            if(amount<1){
                c.drawBitmap(prior,null,bounds,brush);
                brush.setAlpha(Math.round(255*amount));
            }else{
                previous=null;
                prior=null;
            }
            c.drawBitmap(landscape,null,bounds,brush);
            brush.setAlpha(255);
            if(moving)atmosphere(c,time,false,amount);
            for(int i=0;i<slots.length;i++){
                Entry e=slots[i];
                RectF box=frames[i];
                float x=box.centerX(),size=box.width(),y=box.bottom-size*60/960;
                shade(c,x,y,size);
                tree(c,e.ok?e.species:WITHERED,x,y,size,time+i*.463f,moving && e.ok,true);
            }
            if(moving)atmosphere(c,time,true,amount);
            c.restore();
        }
        private int treeAt(float x,float y){
            // Drawing and taps share the same non-overlapping tree bounds.
            for(int i=0;i<frames.length;i++)if(frames[i].contains(x,y))return i;
            return -1;
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            float x=event.getX(),y=event.getY();
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    pressed=treeAt(x,y);downX=x;downY=y;
                    return pressed!=-1 && onTree!=null;
                case MotionEvent.ACTION_MOVE:
                    if(Math.hypot(x-downX,y-downY)>slop)pressed=-1;
                    break;
                case MotionEvent.ACTION_UP:
                    if(pressed!=-1 && pressed==treeAt(x,y))performClick();
                    pressed=-1;
                    break;
                default:pressed=-1;
            }
            return true;
        }
        @Override public boolean performClick(){
            super.performClick();
            if(pressed==-1 || onTree==null)return false;
            onTree.accept(slots[pressed]);
            return true;
        }
    }
}
