package app.shiguanglin.local;
import android.content.*;
public final class Deadline extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        Grove g=(Grove)c.getApplicationContext();
        if(!g.check())g.schedule();
    }
}
