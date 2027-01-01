package app.shiguanglin.local;

/** Session counters only. All updates are confined to the main looper. */
final class FocusHealth {
    enum Status { STARTING, RUNNING, ASLEEP, PERMISSION, UNAVAILABLE, STALLED }
    final boolean restored;
    Status status=Status.STARTING;
    private boolean requested,confirmed;
    private long previous=-1,lastResponse=-1,unavailableSince=-1,retryAt;
    long longestGap;
    int samples,attempts,focused,rejected,windowEvents,usageChanges,queryErrors;
    boolean backgroundRestricted,limitedVisibility,windowAssisted;

    FocusHealth(boolean restored){this.restored=restored;}
    void response(Status next,long now){
        if(next==Status.UNAVAILABLE && status!=next)queryErrors++;
        status=next;lastResponse=now;
        if(next!=Status.UNAVAILABLE)unavailableSince=-1;
        else if(unavailableSince<0)unavailableSince=now;
    }
    Status display(long now){
        if(stale(now))return Status.STALLED;
        if(status==Status.UNAVAILABLE && now-unavailableSince<1500)return Status.STARTING;
        return status;
    }
    void sample(long now,boolean needed){
        if(previous>=0)longestGap=Math.max(longestGap,now-previous);
        previous=lastResponse=now;samples++;
        if(needed && !requested){attempts++;confirmed=false;retryAt=0;}
        requested=needed;
    }
    boolean canAttach(long now){return requested && now>=retryAt;}
    void windowFocused(){
        if(requested && !confirmed){focused++;confirmed=true;}
    }
    void windowRejected(long now){
        if(!requested)return;
        if(retryAt==0)rejected++;
        retryAt=now+1500;
    }
    void returned(){requested=false;}
    void suspend(){previous=-1;requested=false;}
    boolean stale(long now){return lastResponse>=0 && now-lastResponse>5000;}
}
