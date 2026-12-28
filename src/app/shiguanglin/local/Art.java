package app.shiguanglin.local;
import android.content.*;
import android.graphics.*;
import android.view.*;
import java.util.List;

final class Art {
    final Bitmap valley,meadow;
    final Bitmap[] trees=new Bitmap[10];
    Art(Context c){
        valley=BitmapFactory.decodeResource(c.getResources(),R.drawable.valley);
        meadow=BitmapFactory.decodeResource(c.getResources(),R.drawable.meadow);
        int[] ids={R.drawable.tree0,R.drawable.tree1,R.drawable.tree2,R.drawable.tree3,R.drawable.tree4,R.drawable.tree5,
            R.drawable.tree6,R.drawable.tree7,R.drawable.tree8,R.drawable.tree9};
        for(int i=0;i<10;i++)trees[i]=BitmapFactory.decodeResource(c.getResources(),ids[i]);
    }
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    void tree(Canvas c,int i,float x,float y,float w){
        c.drawBitmap(trees[i],null,new RectF(x-w/2,y-1.05f*w,x+w/2,y+.043f*w),brush);
    }
    class Dial extends View {
        int minutes,type;
        float fraction;
        boolean editable,active,rest;
        int stage;
        Runnable update;
        boolean tracking;
        final Path clip=new Path();
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Dial(Context c){super(c);}
        @Override protected void onDraw(Canvas c){
            float m=Math.min(getWidth(),getHeight())/2f;
            float x=getWidth()/2f,y=getHeight()/2f,r=m*.91f,b=m*.834f;
            clip.reset();clip.addCircle(x,y,b,Path.Direction.CW);
            c.save();c.clipPath(clip);
            c.drawBitmap(valley,null,new RectF(x-b,y-b,x+b,y+b),brush);
            if(!rest)tree(c,stage==0?9:type,x,y+b*.58f,b*(stage==0?.85f:stage==1?.50f:stage==2?.78f:1.06f));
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
    class Field extends View {
        List<Entry> entries;
        int page;
        final Path clip=new Path();
        Field(Context c,List<Entry> entries,int page){super(c);this.entries=entries;this.page=page;}
        @Override public void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),radius=w*.065f;
            clip.reset();clip.addRoundRect(new RectF(0,0,w,h),radius,radius,Path.Direction.CW);
            c.save();c.clipPath(clip);
            c.drawBitmap(meadow,null,new RectF(0,0,w,h),brush);
            int[] order={7,3,11,6,8,2,4,10,12,1,5,9,13,0,14};
            for(int pos=0;pos<15;pos++){
                int i=0;while(order[i]!=pos)i++;
                int j=page*15+i;
                if(j>=entries.size())continue;
                Entry e=entries.get(j);
                int row=pos/5,col=pos%5;
                float x=(.094f+col*.196f+(row%2)*.024f)*w;
                float y=(.543f+row*.187f+(col%2)*.035f)*h;
                float size=w*(.156f+.016f*row+Math.min(.035f,e.seconds/90000f));
                brush.setColor(0x443a612c);c.drawOval(x-size*.42f,y-size*.08f,x+size*.42f,y+size*.08f,brush);
                brush.setColor(Color.WHITE);tree(c,e.ok?e.species:8,x,y,size);
            }
            c.restore();
        }
    }
}
