package app.shiguanglin.local;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.util.SparseArray;

/** Articulated illustrations. All pivots and occlusion planes are in the artist's 960 x 1050 space. */
final class DreamMotion {
    private final Resources resources;
    private final SparseArray<Bitmap> parts=new SparseArray<>();
    private final Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint light=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final Path star=new Path(),spark=new Path();
    private static final int[] STARS={
        125,523,701,18, 212,529,793,24, 337,547,634,15, 384,577,849,11,
        583,481,837,16, 768,449,735,24, 835,410,608,14
    };
    private static final int[] POINTS={
        709,134,19, 654,216,39, 743,246,13, 785,185,9, 812,291,16,
        153,527,11, 237,544,21, 326,354,14, 405,124,20, 439,466,13,
        635,485,19, 813,411,19, 322,797,15, 535,854,10, 595,914,14
    };
    private static final int[] REAR_LAMPS={
        152,549,36,356, 239,701,45,446, 332,518,37,387, 633,575,37,381, 728,676,46,435, 828,551,34,393
    };
    private static final int[] FRONT_LAMPS={370,338,30,249, 514,524,40,361, 683,390,31,260, 227,415,24,356};

    DreamMotion(Context context){
        resources=context.getResources();
        points(star,5,.49f);
        points(spark,4,.24f);
        light.setShader(new RadialGradient(0,0,1,new int[]{0xfffffbae,0x90ffc65d,0x00ffbd49},
            new float[]{0,.27f,1},Shader.TileMode.CLAMP));
        ink.setStrokeCap(Paint.Cap.ROUND);
    }
    private static void points(Path path,int count,float inset){
        path.moveTo(0,-1);
        for(int i=1;i<count*2;i++){
            double a=i*Math.PI/count;
            float r=i%2==1?inset:1;
            path.lineTo((float)Math.sin(a)*r,-(float)Math.cos(a)*r);
        }
        path.close();
    }
    private static float sin(float t){return (float)Math.sin(t);}
    private static float wrap(float t){return t-(float)Math.floor(t);}
    private static float pulse(float angle){return .5f+.5f*sin(angle);}
    private void layer(Canvas c,int id,float x,float y,float right,float bottom){
        Bitmap b=parts.get(id);
        if(b==null){
            b=BitmapFactory.decodeResource(resources,id);
            parts.put(id,b);
        }
        rect.set(x,y,right,bottom);
        c.drawBitmap(b,null,rect,brush);
    }
    private void glow(Canvas c,float x,float y,float r,float alpha){
        light.setAlpha(Math.round(alpha*255));
        c.save();c.translate(x,y);c.scale(r,r);c.drawCircle(0,0,1,light);c.restore();
    }
    private void wink(Canvas c,float x,float y,float r,float amount){
        glow(c,x,y,r*3,.53f*amount);
        float size=r*(.38f+amount);
        c.save();c.translate(x,y);c.scale(size,size*1.36f);
        ink.setColor(0xfffffff3);ink.setAlpha(Math.round(amount*255));
        c.drawPath(spark,ink);c.restore();
    }
    void draw(Canvas c,int species,float time){
        if(species==17)moon(c,time);
        else if(species==18)lodge(c,time);
        else ocean(c,time);
    }
    private void moon(Canvas c,float t){
        layer(c,R.drawable.dream_moon_back,0,0,960,1050);
        glow(c,572,244,201,.18f+.20f*pulse(t*1.16f));
        for(int i=0;i<STARS.length;i+=4){
            float x=STARS[i],top=STARS[i+1],y=STARS[i+2],r=STARS[i+3];
            float phase=t*(1.55f+81/(y-top))+.008f*x;
            c.save();
            c.rotate(5*sin(phase)+1.6f*sin(phase*1.64f),x,top);
            ink.setStrokeWidth(3.6f);ink.setColor(0xffc58447);c.drawLine(x,top,x,y,ink);
            ink.setStrokeWidth(1.7f);ink.setColor(0xffffdf85);c.drawLine(x-1,top,x-1,y,ink);
            for(int j=0;j<3;j++)c.drawCircle(x,y-32-21*j,j==1?5:3,ink);
            glow(c,x,y,r*3.4f,.5f+.5f*pulse(phase*1.2f));
            c.translate(x,y);c.rotate(6+6*sin(phase-.62f));c.scale(r*1.38f,r*1.38f);
            ink.setColor(0xffcf772d);c.drawPath(star,ink);
            c.translate(0,-.05f);c.scale(.87f,.87f);
            ink.setColor(0xffffd453);c.drawPath(star,ink);
            c.scale(.65f,.65f);ink.setColor(0xfffff5ab);c.drawPath(star,ink);
            c.restore();
        }
        layer(c,R.drawable.dream_moon_front,0,0,960,1050);
        for(int i=0;i<POINTS.length;i+=3){
            float flicker=pulse(t*(1.72f+i*.013f)+i*4.1f);
            wink(c,POINTS[i],POINTS[i+1],POINTS[i+2],flicker*flicker);
        }
    }
    private void lamps(Canvas c,float t,int[] lamps){
        for(int i=0;i<lamps.length;i+=4){
            float x=lamps[i],y=lamps[i+1],r=lamps[i+2],anchor=lamps[i+3];
            float phase=t*(1.49f+74/(y-anchor))+.008f*x;
            c.save();
            c.rotate(4.9f*sin(phase)+2.4f*sin(t*.98f),x,anchor);
            ink.setColor(0xff653522);ink.setStrokeWidth(4);c.drawLine(x,anchor,x,y-r*.85f,ink);
            layer(c,R.drawable.dream_lamp,x-r*2.4f,y-r*2.4f,x+r*2.4f,y+r*2.4f);
            glow(c,x,y,2.3f*r,.18f+.41f*pulse(phase*1.45f));
            c.restore();
        }
    }
    private void lodge(Canvas c,float t){
        layer(c,R.drawable.dream_house_back,0,0,960,1050);
        lamps(c,t,REAR_LAMPS);
        layer(c,R.drawable.dream_house_front,0,0,960,1050);
        lamps(c,t,FRONT_LAMPS);
        glow(c,481,681,91,.13f+.31f*pulse(t*1.33f));
        glow(c,479,855,64,.14f+.24f*pulse(t*1.47f+.67f));
        for(int j=0;j<9;j++){
            float phase=j*4.9f+t*1.21f;
            float x=480+(j%2==0?1:-1)*(209+120*sin(j*2.22f)+49*sin(phase));
            float y=701+159*sin(j*3.48f)+38*sin(phase*.73f)+16*sin(t*2.3f+j);
            float a=pulse(t*2.71f+j*1.93f);
            glow(c,x,y,17+24*a,a*.86f);
            ink.setColor(0xfffff899);ink.setAlpha(Math.round(a*255));
            c.drawCircle(x,y,3+a*4,ink);
        }
    }
    private void bubble(Canvas c,float x,float y,float r,float alpha){
        ink.setColor(0xff8bf6f5);ink.setAlpha(Math.round(93*alpha));c.drawCircle(x,y,r,ink);
        ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.8f);
        ink.setColor(0xff4fbece);ink.setAlpha(Math.round(211*alpha));c.drawCircle(x,y,r,ink);
        ink.setStyle(Paint.Style.FILL);ink.setColor(0xffffffff);ink.setAlpha(Math.round(250*alpha));
        c.drawCircle(x-.29f*r,y-.42f*r,r*.29f,ink);
    }
    private void ocean(Canvas c,float t){
        layer(c,R.drawable.dream_sea_back,0,224,960,1050);
        // Buoyancy lifts the body first. The flukes and flippers follow with separate phase lags.
        float a=t*1.37f;
        c.save();
        c.translate(10*sin(a*.5f),16+32*sin(a));
        c.rotate(3.8f*sin(a-.98f),465,302);
        c.save();c.rotate(10*sin(a+.8f),386,378);
        layer(c,R.drawable.dream_far_fin,238,326,446,478);c.restore();
        c.save();c.rotate(13*sin(2*a-.76f)+4*sin(a),693,264);
        layer(c,R.drawable.dream_flukes,624,96,888,332);c.restore();
        layer(c,R.drawable.dream_whale,168,128,736,448);
        float blink=TreeMotion.smooth(Math.abs(wrap(t/5.4f+.16f)-.5f)*45);
        c.save();c.scale(1,.09f+.91f*blink,347,273);
        ink.setColor(0xff102e53);c.drawOval(332,256,362,290,ink);
        ink.setColor(0xffffffff);ink.setAlpha(Math.round(255*blink));c.drawCircle(342,266,5.5f,ink);
        c.drawCircle(351,277,2.9f,ink);c.restore();
        c.save();c.rotate(11*sin(1.76f*a+.4f),440,329);
        layer(c,R.drawable.dream_fin,392,300,608,468);c.restore();
        // The spout opens rapidly, then breaks into gravity-driven drops as the whale sinks.
        float cycle=wrap(a/(float)(Math.PI*2)+.52f);
        float jet=TreeMotion.smooth(cycle*7)*TreeMotion.smooth((.60f-cycle)*3.3f);
        if(jet>.01f){
            c.save();c.scale(.35f+.65f*jet,jet,358,141);
            brush.setAlpha(Math.round(255*TreeMotion.smooth(jet*4)));
            layer(c,R.drawable.dream_spray,236,12,464,152);brush.setAlpha(255);c.restore();
        }
        for(int i=0;i<6;i++){
            float p=(cycle-.105f-i*.039f)*3.18f;
            if(p<=0 || p>=1)continue;
            float x=358+(i%2==0?1:-1)*(62+(66+9*i)*p);
            float y=82-112*p+239*p*p;
            bubble(c,x,y,7+3*(i%3),sin(p*3.141593f));
        }
        c.restore();
        layer(c,R.drawable.dream_sea_front,0,300,960,1050);
        for(int i=0;i<10;i++){
            float p=wrap(t/(4.8f+.31f*i)+i*.383f);
            float x=(i%2==0?139:814)+sin(6.28f*p+i*1.52f)*56;
            float y=471-p*(367+28*sin(i));
            bubble(c,x,y,7+(i%4)*4.3f,TreeMotion.smooth(5*p)*TreeMotion.smooth((1-p)*4));
        }
        for(int i=0;i<4;i++)wink(c,207+i*183,530+37*sin(i*4.6f),14,pulse(2.8f*t+4.2f*i));
    }
}
