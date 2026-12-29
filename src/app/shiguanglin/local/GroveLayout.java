package app.shiguanglin.local;

/** Field coordinates in planting-record order. Each tree is anchored by its root. */
final class GroveLayout {
    private static final int COLUMNS=5;
    static final int PAGE_SIZE=3*COLUMNS;
    // Horizontal pitch as a fraction of the meadow width, indexed by widest row.
    private static final float[] PITCH={0,.28f,.26f,.235f,.21f,.185f};

    interface Placement {
        void place(int index,float centerX,float rootY,float size);
    }

    static void arrange(int count,int width,int height,Placement placement){
        if(count==0)return;
        if(count<0 || count>PAGE_SIZE)throw new IllegalArgumentException("Invalid grove size");
        int rows=(count+COLUMNS-1)/COLUMNS;
        int perRow=count/rows,extra=count%rows;
        int widest=perRow+(extra==0?0:1);
        float dx=width*PITCH[widest];
        float dy=height*(rows==3?.234f:.30f);
        // The trees occupy the lower part of the landscape, below the lake.
        float firstRoot=height*.705f-(rows-1)*dy*.5f;
        // The 1050/960 sprite includes transparent margins and room for sway.
        float size=.90f*Math.min(dx,rows==1?height*.40f:dy);
        int index=0;
        for(int row=0;row<rows;row++){
            int columns=perRow+(row<extra?1:0);
            float left=width*.5f-(columns-1)*dx*.5f;
            for(int col=0;col<columns;col++){
                placement.place(index++,left+col*dx,firstRoot+row*dy,size);
            }
        }
    }
}
