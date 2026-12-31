package app.shiguanglin.local;

/** In-memory counts for the current session only. No package names or event log. */
final class FocusHealth {
    final boolean restored;
    private boolean requested,confirmed;
    private long previous=-1;
    long longestGap;
    int attempts,focused;

    FocusHealth(boolean restored){this.restored=restored;}
    void sample(long now,boolean needed){
        if(previous>=0)longestGap=Math.max(longestGap,now-previous);
        previous=now;
        if(needed && !requested){attempts++;confirmed=false;}
        requested=needed;
    }
    void windowFocused(){
        if(requested && !confirmed){focused++;confirmed=true;}
    }
    void suspend(){previous=-1;requested=false;}
}
