package app.shiguanglin.local;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Bends a canopy across a fixed-root mesh and paints the small moving details in front.
 * All mutable objects are shared by the UI thread. No particles or paths are allocated per frame. */
final class TreeMotion {
    private static final int COLS=12, ROWS=15;
    private final float[] mesh=new float[(COLS+1)*(ROWS+1)*2];
    private final float[] waves=new float[COLS+1];
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path leaf=new Path(),petal=new Path(),maple=new Path(),fan=new Path(),wing=new Path();
    private final Path bird=new Path();
    private static final int[] HUE={
        0xff659836,0xffed8893,0xffffe7a3,0xffd35221,0xffffbb20,0xffa77bdb,
        0xffa4c53f,0xff86ae38,0xff6db247,0xffe33944,0xff9960d6,0xffffed9b,
        0xffffedb8,0xfff65328,0xfff7de86,0xffeca020,0xfff9ffff
    };
    private static final int[] LIGHT={
        0xffdbed76,0xffffe0cd,0xfffffae1,0xffffbe43,0xffffeb7a,0xffefd2ff,
        0xffeefb8c,0xffedf88a,0xffcbec6c,0xffffaca3,0xffedd5ff,0xfffffff2,
        0xfffffeeb,0xffffbd58,0xfffdfac4,0xffffdf55,0xffebffff
    };
    private static final float[] APPLES={212,414,291,243,433,333,566,161,754,376,648,472,284,544,494,165,541,430,636,278,368,139};

    TreeMotion(){
        leaf.moveTo(-21,0);leaf.cubicTo(-8,-14,8,-10,22,0);
        leaf.cubicTo(2,11,-9,14,-21,0);leaf.close();
        petal.moveTo(-18,0);petal.cubicTo(-8,-7,13,-19,17,-5);
        petal.quadTo(18,-2,12,0);petal.cubicTo(24,8,6,18,-18,0);petal.close();
        maple.moveTo(-20,0);maple.lineTo(-13,-2);maple.lineTo(-14,-13);
        maple.lineTo(-4,-8);maple.lineTo(2,-17);maple.lineTo(4,-6);maple.lineTo(20,0);
        maple.lineTo(4,6);maple.lineTo(2,17);maple.lineTo(-4,8);maple.lineTo(-14,13);
        maple.lineTo(-13,2);maple.close();
        fan.moveTo(-18,0);fan.lineTo(-8,-1);fan.lineTo(5,-17);
        fan.quadTo(17,-14,18,-5);fan.lineTo(7,0);fan.lineTo(18,5);
        fan.quadTo(17,14,5,17);fan.lineTo(-8,1);fan.close();
        wing.moveTo(0,1);wing.cubicTo(3,-19,26,-28,26,-15);
        wing.quadTo(27,-4,14,2);wing.cubicTo(26,1,12,26,0,6);wing.close();
        ink.setStrokeCap(Paint.Cap.ROUND);
    }

    static float smooth(float x){
        x=Math.min(1f,Math.max(0f,x));
        return x*x*(3f-2f*x);
    }
    private static float sin(float x){return (float)Math.sin(x);}
    private static float loop(float x){return x-(int)x;}
    static float breeze(float time,int id){
        float t=time+id*.91f;
        return .80f*sin(t*1.18f)+.33f*sin(.56f*t+1.9f)+.17f*sin(t*2.56f-.7f);
    }

    void draw(Canvas c,Bitmap source,int id,float t,boolean tiny,Paint brush){
        // One common gust with delayed movement down hanging flowers and at the tips of palm fronds.
        float gust=breeze(t,id);
        boolean hanging=id==8 || id==10;
        float stiffness=(id==2 || id==14 || id==16)?.62f:id==11?1.26f:1f;
        float phase=t*2.15f+id*1.32f;
        float tips=sin(phase*.86f+2.2f);
        for(int col=0;col<=COLS;col++)
            waves[col]=sin(phase+col*.76f)+.38f*sin(phase*1.41f-col*1.08f);
        int v=0;
        for(int row=0;row<=ROWS;row++){
            float y=row*70f;
            float height=Math.max(0,(944-y)/944f);
            float bend=height*height*(1.7f-.7f*height);
            float curtain=hanging?smooth((y-275)/400)*smooth((866-y)/112):0;
            float flutter=sin(phase*.72f-row*.64f);
            for(int col=0;col<=COLS;col++){
                float x=80f*col;
                float side=(x-480)/480,edge=side*side;
                float local=waves[col]+flutter*.39f;
                float dx=stiffness*(gust*23*bend+height*local*(3+edge*6));
                float dy=stiffness*height*(gust*side*7+local*edge*5);
                if(hanging){
                    dx+=(gust*10+local*14)*curtain*Math.min(1f,edge*7);
                    dy+=tips*side*curtain*6;
                }
                if(id==11)dy+=edge*height*(tips*23+flutter*8);
                if(id==Art.SPROUT)dx+=height*gust*22;
                mesh[v++]=x+dx;
                mesh[v++]=y+dy;
            }
        }
        c.drawBitmapMesh(source,COLS,ROWS,mesh,0,null,0,brush);
        if(id==Art.SPROUT)return;
        int count=tiny?2:5;
        switch(id){
            case 2: case 14:
                pollen(c,id,t,count+1);
                if(!tiny && id==14)swallows(c,t);
                break;
            case 6:
                falling(c,id,t,count-1);
                if(!tiny)fruit(c,t);
                break;
            case 11:
                pollen(c,id,t,count);
                if(!tiny)swallows(c,t+4);
                break;
            case 12:
                pollen(c,id,t,count+1);
                if(!tiny)butterfly(c,t,0xfffad752);
                break;
            case 16:
                snow(c,t,tiny?5:17);
                break;
            default:
                falling(c,id,t,id==15?count*2:count);
                if(!tiny && id==8)dragonfly(c,t);
                if(!tiny && (id==10 || id==13))butterfly(c,t,id==10?0xffffdf82:0xffffe4b3);
        }
    }
    private void color(int rgb,float alpha){
        ink.setColor(rgb);
        ink.setAlpha(Math.round(alpha*255));
    }
    private static float fade(float p){return smooth(p*6)*smooth((1-p)*5);}
    private void falling(Canvas c,int id,float t,int count){
        boolean flower=id==1 || id==5 || id==9 || id==10 || id==13;
        Path item=flower?petal:id==3?maple:id==4?fan:leaf;
        for(int i=0;i<count;i++){
            float lane=loop(id*.219f+i*.618f);
            float cycle=t/(4.1f+loop(i*.73f+id*.38f)*2.55f)+i*.387f+id*.112f;
            float p=loop(cycle),a=cycle-p+id+i*1.6f;
            float center=lane<.5f?200+lane*400:560+(lane-.5f)*386;
            float drift=sin(a+p*8.6f)*60+sin(a*1.8f-p*4.3f)*28+48*p;
            float start=(id==10?430:270)+145*loop(a*.43f);
            float x=center+drift;
            float y=start+(969-start)*p+15*sin(a+p*12);
            float size=(.6f+.47f*loop(a*.39f))*(id==15?.82f:1);
            float tilt=.25f+.75f*Math.abs(sin(a+7.6f*p));
            float alpha=fade(p)*.94f;
            c.save();
            c.translate(x,y);
            c.rotate(40*sin(p*8+a)+p*(flower?310:190)+a*68);
            c.scale(size,size*tilt*(id==15?.42f:1));
            color(HUE[id],alpha);
            c.drawPath(item,ink);
            color(LIGHT[id],alpha*.84f);
            c.drawOval(-12,-3,10,0,ink);
            c.restore();
        }
    }
    private void glow(Canvas c,float x,float y,float r,float light,int rgb){
        color(rgb,.12f*light);c.drawCircle(x,y,r*3.1f,ink);
        color(rgb,.21f*light);c.drawCircle(x,y,r*1.75f,ink);
        color(rgb,.95f*light);c.drawCircle(x,y,r,ink);
        color(0xffffffff,light);c.drawCircle(x-1,y-1,r*.48f,ink);
    }
    private void pollen(Canvas c,int id,float t,int count){
        for(int i=0;i<count;i++){
            float seed=i*2.32f+id;
            float p=loop(t/(5+loop(seed*.13f)*2)+seed*.718f);
            float x=114+loop(seed*.257f)*713+sin(p*7+seed)*56;
            float y=880+56*sin(seed)-510*p+28*sin(p*10-seed);
            float light=fade(p)*(.68f+.29f*sin(t*2.9f+seed));
            glow(c,x,y,6+3*loop(seed*.681f),light,HUE[id]);
        }
    }
    private void fruit(Canvas c,float t){
        for(int i=0;i<APPLES.length;i+=2){
            float light=Math.max(0,sin(t*1.75f+i*2.21f)-.78f)*4.45f;
            if(light<.02f)continue;
            float x=APPLES[i],y=APPLES[i+1];
            int cell=(int)(y/70)*(COLS+1)+(int)(x/80);
            float u=mesh[cell*2]+x%80-7,v=mesh[cell*2+1]+y%70-10;
            glow(c,u,v,7,light,0xffffce73);
            color(0xfffff7ba,light);
            c.drawOval(u-2,v-15,u+2,v+15,ink);
            c.drawOval(u-12,v-2,u+12,v+2,ink);
        }
    }
    private void butterfly(Canvas c,float t,int gold){
        float x=761+sin(t*1.34f)*101+sin(t*2.11f)*20;
        float y=657+sin(t*.92f+1)*91+sin(t*3.18f)*25;
        float flap=.22f+.78f*Math.abs(sin(t*10.7f));
        c.save();c.translate(x,y);c.rotate(37*sin(t*1.41f+.9f));
        for(int i=-1;i<=1;i+=2){
            c.save();c.scale(flap*i,1);
            ink.setColor(0xffaa572b);c.drawPath(wing,ink);
            c.scale(.87f,.84f);ink.setColor(gold);c.drawPath(wing,ink);
            ink.setColor(0xfffffddf);c.drawCircle(18,-13,4,ink);
            ink.setColor(0xffef9525);c.drawOval(4,3,11,12,ink);
            c.restore();
        }
        ink.setColor(0xff61432f);c.drawOval(-3,-9,3,13,ink);
        c.restore();
    }
    private void dragonfly(Canvas c,float t){
        float x=274+sin(t*.91f)*121+sin(t*1.91f)*25;
        float y=821+sin(t*1.3f)*54+sin(t*4.8f)*9;
        c.save();c.translate(x,y);c.rotate(-18+24*sin(t*1.7f));
        ink.setColor(0xff26575b);ink.setStrokeWidth(5);
        c.drawLine(-36,5,12,0,ink);c.drawCircle(16,0,7,ink);
        ink.setColor(0xff47bec1);c.drawOval(-7,-4,13,4,ink);
        for(int side=-1;side<=1;side+=2){
            c.save();
            c.rotate(side*(17+11*sin(t*24)),-2,0);
            ink.setColor(0xceeaffff);c.drawOval(-34,-6,-2,4,ink);
            c.rotate(side*34,-2,0);c.drawOval(-38,-5,-3,5,ink);
            c.restore();
        }
        c.restore();
    }
    private void swallows(Canvas c,float t){
        float p=loop(t/10.5f);
        for(int i=0;i<2;i++){
            float x=75+750*p-i*45,y=158+52*sin(p*5.3f+1.3f)+47*i;
            float lift=12*sin(t*6.3f+i*2.31f);
            color(0xff38605b,.88f*fade(p));
            bird.rewind();bird.moveTo(x-24,y-lift);
            bird.quadTo(x-11,y-9-lift*.55f,x,y);
            bird.quadTo(x+10,y-9-lift*.48f,x+23,y-lift);
            bird.quadTo(x+8,y-3-lift*.36f,x,y+6);
            bird.quadTo(x-12,y-2-lift*.38f,x-24,y-lift);
            c.drawPath(bird,ink);
        }
    }
    private void snow(Canvas c,float t,int n){
        for(int i=0;i<n;i++){
            float phase=i*1.73f,p=loop(t/(5.4f+2.9f*loop(i*.17f))+i*.379f);
            float x=95+758*loop(i*.618f)+43*sin(p*7+phase);
            float y=48+p*935;
            float r=4+4.5f*loop(i*.317f);
            color(0xfff6ffff,fade(p)*(.65f+.28f*sin(t*1.27f+phase)));
            c.drawCircle(x,y,r,ink);
            if(i%4==1){
                c.save();c.translate(x,y);c.rotate(phase*53+t*27);
                ink.setStrokeWidth(3);
                for(int j=0;j<3;j++){c.drawLine(-r*2,0,r*2,0,ink);c.rotate(60);}
                c.restore();
            }
        }
    }
}
