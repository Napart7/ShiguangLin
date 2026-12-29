package app.shiguanglin.local;

public final class GroveLayoutTest {
    private static void check(boolean valid){
        if(!valid)throw new AssertionError("Unexpected grove layout");
    }
    private static void close(float a,float b){check(Math.abs(a-b)<.005f);}

    private static void verify(int n,int width,int height,String expected){
        float[] x=new float[n],y=new float[n],sizes=new float[n];
        int[] next={0};
        GroveLayout.arrange(n,width,height,(i,cx,root,size)->{
            check(i==next[0]++);
            x[i]=cx;y[i]=root;sizes[i]=size;
        });
        check(next[0]==n);
        float dx=0,dy=0;
        int start=0;
        for(int row=0;row<expected.length();row++){
            int length=expected.charAt(row)-'0';
            int end=start+length;
            close(x[start]+x[end-1],width);
            if(row>0){
                float step=y[start]-y[start-1];
                if(row==1)dy=step;
                close(dy,step);
                check(step>sizes[start]*1050/960);
            }
            for(int i=start;i<end;i++){
                close(sizes[i],sizes[0]);
                close(y[i],y[start]);
                check(sizes[i]>0 && x[i]-sizes[i]/2>0 && x[i]+sizes[i]/2<width);
                check(y[i]-sizes[i]*990/960>0 && y[i]+sizes[i]*60/960<height);
                check(y[i]>.46f*height && y[i]<.95f*height);
                if(i>start){
                    float step=x[i]-x[i-1];
                    if(dx==0)dx=step;
                    close(dx,step);
                    check(step>sizes[i]);
                }
            }
            start=end;
        }
        check(start==n);
    }
    public static void main(String[] args){
        String[] rows={"","1","2","3","4","5","33","43","44","54","55","443","444","544","554","555"};
        check(rows.length==GroveLayout.PAGE_SIZE+1);
        for(int w:new int[]{278,456,729,970,1260,1494}){
            for(int count=0;count<=GroveLayout.PAGE_SIZE;count++)
                verify(count,w,w*2/3,rows[count]);
        }
        System.out.println("Grove layout passed for all 16 planting counts at 6 widths");
    }
}
