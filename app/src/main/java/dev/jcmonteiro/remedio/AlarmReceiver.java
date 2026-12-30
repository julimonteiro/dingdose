package dev.jcmonteiro.remedio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (!Alarms.RING.equals(intent.getAction())) {
            // reboot, update or clock change: re-arm; an unconfirmed dose rings again right away
            RingService.restore(c); // a reboot mid-ring would otherwise leave the alarm volume at maximum
            if (Alarms.pending(c) != null) Alarms.arm(c, System.currentTimeMillis() + 10_000);
            else Alarms.schedule(c);
            return;
        }
        boolean test = intent.getBooleanExtra(Alarms.TEST, false);
        if (!test) Alarms.schedule(c); // arm the next one first, so the chain survives anything below
        if (test || Alarms.pending(c) != null)
            c.startForegroundService(new Intent(c, RingService.class).putExtra(Alarms.TEST, test));
    }
}
