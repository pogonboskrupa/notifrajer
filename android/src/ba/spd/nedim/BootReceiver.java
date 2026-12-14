package ba.spd.nedim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Nakon restarta (ili nadogradnje aplikacije) vraća prikvačene obavijesti i raspored alarma. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Notifs.apply(c, true);
        Widget.refresh(c);
    }
}
