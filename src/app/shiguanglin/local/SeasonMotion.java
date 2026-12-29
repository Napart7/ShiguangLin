package app.shiguanglin.local;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Depth layers in the 1260 x 840 landscape. The scene owns the animation clock. */
final class SeasonMotion {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint light=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path petal=new Path(),leaf=new Path();
    private static final int[] PINK={0xffff91a5,0xffffc1c6,0xffffe7e1};
    private static final int[] AMBER={0xffce4b22,0xfffa942e,0xffffc745};

    SeasonMotion(){
        petal.moveTo(-10,0);
        petal.cubicTo(-6,-5,6,-10,10,-3);
        petal.quadTo(11,-1,7,0);
        petal.cubicTo(14,5,3,10,-10,0);
        petal.close();
        leaf.moveTo(-12,0);
        leaf.cubicTo(-5,-11,5,-6,13,0);
        leaf.cubicTo(4,7,-5,10,-12,0);
        leaf.close();
        ink.setStrokeCap(Paint.Cap.ROUND);
        light.setShader(new RadialGradient(0,0,23,0xbafff383,0x00fff383,Shader.TileMode.CLAMP));
    }
    private static float sin(float x){return (float)Math.sin(x);}
    private static float unit(float x){return x-(int)x;}
    private void tint(int color,float alpha){
        ink.setColor(color);
        ink.setAlpha(Math.round(255*alpha));
    }

    void draw(Canvas c,Season season,float t,boolean near,float opacity){
        if(opacity<.006f)return;
        boolean snow=season==Season.WINTER,summer=season==Season.SUMMER;
        int count=snow?(near?15:42):summer?(near?5:13):(near?5:12);
        float wind=sin(.55f*t)*15+sin(.91f*t+2)*7;
        for(int i=0;i<count;i++){
            float seed=i+(near?47:1);
            float phase=seed*2.39996f;
            float z=(near?1f:.57f)*(.83f+.42f*unit(seed*.732f));
            float lane=unit(seed*.618034f);
            if(summer){
                float x=57+1146*lane+sin(t*.67f+phase)*42+sin(t*1.19f-phase)*12;
                float y=302+unit(seed*.414f)*(near?467:311)+sin(t*.89f+phase)*22+sin(t*.54f-phase)*23;
                float pulse=.5f+.5f*sin(t*(1.27f+.83f*unit(seed*.39f))+phase);
                float a=opacity*(.08f+.92f*pulse*pulse);
                c.save();
                c.translate(x,y);
                c.scale(z,z);
                light.setAlpha(Math.round(230*a));
                c.drawCircle(0,0,23,light);
                tint(0xfffff6a4,a);
                c.drawCircle(0,0,3.1f+pulse,ink);
                tint(0xfffffdeb,a);
                c.drawCircle(0,0,1.8f,ink);
                c.restore();
                continue;
            }
            // The far layer lands near the shore. Nearby flakes travel to the bottom edge.
            float duration=(snow?10.8f:8.9f)+unit(seed*.271f)*5.3f;
            float cycle=t/duration+unit(seed*.382f+seed*seed*.073f);
            float p=unit(cycle);
            float a=opacity*(near?.92f:.78f)*TreeMotion.smooth(p*9)*TreeMotion.smooth((1-p)*6);
            float u=phase+(cycle-p)*1.4f;
            float x=1260*lane+z*(wind+(snow?98:210)*(p-.5f)+sin(u+p*9)*(snow?24:68));
            float y=-25+p*(near?892:565+unit(seed*.837f)*172);
            if(snow){
                tint(0xfff9fdff,a);
                c.drawCircle(x,y,4.5f*z,ink);
                if(near){
                    tint(0xffffffff,a*.24f);
                    c.drawCircle(x,y,6.7f*z,ink);
                }
            }else{
                boolean spring=season==Season.SPRING;
                float turn=sin(u+p*13);
                c.save();
                c.translate(x,y+12*turn);
                c.rotate(u*57+p*(spring?240:150)+turn*43);
                c.scale(z,z*(.26f+.74f*Math.abs(sin(u+p*10))));
                tint((spring?PINK:AMBER)[i%3],a);
                c.drawPath(spring?petal:leaf,ink);
                tint(spring?0xfffffff5:0xffffde89,.75f*a);
                if(spring)c.drawOval(-6,-3,6,0,ink);
                else{
                    ink.setStrokeWidth(1.6f);
                    c.drawLine(-15,0,7,0,ink);
                }
                c.restore();
            }
        }
    }
}
