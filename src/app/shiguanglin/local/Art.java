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
    // Inverse planting order. Rows further from the viewer are drawn first.
    private static final int[] SLOTS={13,9,5,1,6,10,3,0,4,11,7,2,8,12,14};
    private final Grove app;
    private final PowerManager power;
    private final Bitmap valley,meadow;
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
        meadow=BitmapFactory.decodeResource(app.getResources(),R.drawable.meadow);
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
        private final Entry[] slots=new Entry[15];
        private final RectF[] frames=new RectF[15];
        private final Path clip=new Path();
        private final RectF bounds=new RectF();
        private boolean growing;
        private int pressed=-1;
        private float downX,downY;
        private final int slop;
        Consumer<Entry> onTree;
        Field(Context c,List<Entry> entries,int page){
            super(c);
            for(int i=0;i<slots.length;i++){
                int j=page*15+SLOTS[i];
                if(j<entries.size()){
                    slots[i]=entries.get(j);
                    frames[i]=new RectF();
                    growing|=slots[i].ok;
                }
            }
            slop=ViewConfiguration.get(c).getScaledTouchSlop();
        }
        @Override boolean live(){return growing;}
        @Override int delay(){return 42;}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            bounds.set(0,0,w,h);
            clip.rewind();clip.addRoundRect(bounds,w*.065f,w*.065f,Path.Direction.CW);
            for(int i=0;i<slots.length;i++){
                if(slots[i]==null)continue;
                int row=i/5,col=i%5;
                float x=(.112f+col*.191f+(row%2)*.019f)*w;
                float y=(.510f+row*.202f+(col%2)*.035f)*h;
                float size=w*(.151f+.014f*row+Math.min(.029f,slots[i].seconds/90000f));
                frames[i].set(x-size*.5f,y-size*990/960,x+size*.5f,y+size*60/960);
            }
        }
        @Override void paintScene(Canvas c,float time,boolean moving){
            c.save();c.clipPath(clip);
            c.drawBitmap(meadow,null,bounds,brush);
            for(int i=0;i<slots.length;i++){
                Entry e=slots[i];
                if(e==null)continue;
                RectF box=frames[i];
                float x=box.centerX(),size=box.width(),y=box.bottom-size*60/960;
                shade(c,x,y,size);
                tree(c,e.ok?e.species:WITHERED,x,y,size,time+i*.463f,moving && e.ok,true);
            }
            c.restore();
        }
        private int treeAt(float x,float y){
            int candidate=-1;
            float best=Float.MAX_VALUE;
            // Prefer opaque pixels of the frontmost tree, then allow a forgiving tap near the stem.
            for(int i=slots.length-1;i>=0;i--){
                RectF r=frames[i];
                if(r==null || !r.contains(x,y))continue;
                float u=(x-r.left)/r.width(),v=(y-r.top)/r.height();
                Bitmap image=thumbnail(slots[i].ok?slots[i].species:WITHERED);
                int px=Math.min(image.getWidth()-1,(int)(u*image.getWidth()));
                int py=Math.min(image.getHeight()-1,(int)(v*image.getHeight()));
                if(Color.alpha(image.getPixel(px,py))>70)return i;
                float distance=Math.abs(u-.5f)+Math.abs(v-.55f)*.55f;
                if(distance<best){candidate=i;best=distance;}
            }
            return candidate;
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
