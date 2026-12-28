package app.shiguanglin.local;
import android.content.*;
import android.graphics.*;
import android.view.*;

final class Glyph extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final String icon;
    final Path path=new Path();
    Glyph(Context c,String icon,int color){super(c);this.icon=icon;p.setColor(color);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);}
    void line(Canvas c,float... a){
        path.reset();path.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)path.lineTo(a[i],a[i+1]);c.drawPath(path,p);
    }
    @Override public void onDraw(Canvas c){
        float s=Math.min(getWidth()-getPaddingLeft()-getPaddingRight(),
            getHeight()-getPaddingTop()-getPaddingBottom())/24f;
        s=Math.min(s,getResources().getDisplayMetrics().density*1.1f);
        c.translate((getWidth()-24*s)/2,(getHeight()-24*s)/2);c.scale(s,s);
        p.setStrokeWidth(1.9f);p.setStyle(Paint.Style.STROKE);
        switch(icon){
            case "clock":c.drawCircle(12,13,8.6f,p);line(c,12,8,12,13,15,15);line(c,10,1,14,1);break;
            case "sprout":
                path.reset();path.moveTo(12,21);path.lineTo(12,12);path.quadTo(12,3,22,3);path.quadTo(22,13,12,13);
                path.moveTo(12,17);path.quadTo(2,17,2,7);path.quadTo(12,7,12,17);c.drawPath(path,p);break;
            case "trees":
                line(c,12,18,2,18,6,12,4,12,10,3,16,12,14,12,18,18,12,18);
                line(c,10,18,10,21);line(c,17,7,22,15,19,15,22,19,19,19);break;
            case "stats":
                c.drawRoundRect(2,12,6,21,1,1,p);c.drawRoundRect(10,7,14,21,1,1,p);c.drawRoundRect(18,3,22,21,1,1,p);break;
            case "settings":
                c.drawCircle(12,12,3,p);path.reset();
                for(int i=0;i<=32;i++){
                    double t=(i-.5)*Math.PI/16;float r=(i%4<2)?10.5f:8.35f;
                    float x=12+r*(float)Math.cos(t),y=12+r*(float)Math.sin(t);
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }path.close();c.drawPath(path,p);break;
            case "mute":case "sound":
                line(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);
                if(icon.equals("mute")){line(c,16,10,21,15);line(c,16,15,21,10);}
                else{c.drawArc(9,6,18,18,-44,88,false,p);c.drawArc(4,2,22,22,-41,82,false,p);}break;
            case "shield":line(c,12,2,21,6,20,14,17,18,12,22,7,18,4,14,3,6,12,2);line(c,8,12,11,15,16,9);break;
            case "target":c.drawCircle(12,12,9,p);c.drawCircle(12,12,5,p);c.drawCircle(12,12,1,p);break;
            case "right":line(c,9,6,15,12,9,18);break;
            case "left":line(c,15,6,9,12,15,18);break;
            case "add":line(c,12,5,12,19);
            case "minus":line(c,5,12,19,12);break;
            case "down":line(c,6,9,12,15,18,9);break;
            case "edit":line(c,4,16,16,4,20,8,8,20,3,21,4,16);line(c,14,6,18,10);break;
        }
    }
}
