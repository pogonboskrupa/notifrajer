package ba.spd.nedim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String cmd = i.getStringExtra("cmd"), id = i.getStringExtra("id");
        if (cmd != null && id != null) Notifs.command(c, cmd, id);
    }
}
