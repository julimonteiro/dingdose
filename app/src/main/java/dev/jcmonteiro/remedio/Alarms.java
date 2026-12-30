package dev.jcmonteiro.remedio;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Stored state and the one alarm that is always armed. */
final class Alarms {
    static final String RING = "dev.jcmonteiro.remedio.RING";
    static final String TEST = "test";

    /** Device-protected storage: readable after a reboot, before the phone is unlocked. */
    static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("state", Context.MODE_PRIVATE);
    }

    static LocalDateTime confirmed(Context c) {
        LocalDateTime now = LocalDateTime.now();
        String stored = prefs(c).getString("confirmed", null);
        // first run: doses from before the install do not ring
        LocalDateTime value = stored == null ? Schedule.lastSlot(now) : LocalDateTime.parse(stored);
        LocalDateTime sane = Schedule.sanitize(now, value);
        if (stored == null || !sane.equals(value)) save(c, sane);
        return sane;
    }

    private static void save(Context c, LocalDateTime confirmed) {
        prefs(c).edit().putString("confirmed", confirmed.toString()).commit();
    }

    static LocalDateTime pending(Context c) {
        return Schedule.pending(LocalDateTime.now(), confirmed(c));
    }

    /** History starts at the first run: earlier doses are unknown, not missed. */
    static LocalDateTime since(Context c) {
        String stored = prefs(c).getString("since", null);
        if (stored != null) return LocalDateTime.parse(stored);
        LocalDateTime since = Schedule.lastSlot(LocalDateTime.now());
        prefs(c).edit().putString("since", since.toString()).commit();
        return since;
    }

    /** When the dose of this slot was taken, or null if it never was confirmed. */
    static LocalDateTime tookAt(Context c, LocalDateTime slot) {
        String at = prefs(c).getString("took:" + slot, null);
        return at == null ? null : LocalDateTime.parse(at);
    }

    static void confirm(Context c) {
        LocalDateTime now = LocalDateTime.now(), before = confirmed(c);
        LocalDateTime dose = Schedule.confirmable(now, before);
        if (dose != null) prefs(c).edit().putString("took:" + dose, now.toString()).commit();
        save(c, Schedule.confirm(now, before));
        schedule(c);
    }

    static void schedule(Context c) {
        since(c);
        arm(c, Schedule.nextWake(LocalDateTime.now(), confirmed(c))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    }

    /** setAlarmClock is exact and fires in Doze and battery saver. */
    static void arm(Context c, long when) {
        PendingIntent ring = PendingIntent.getBroadcast(c, 0,
                new Intent(c, AlarmReceiver.class).setAction(RING), PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class)
                .setAlarmClock(new AlarmManager.AlarmClockInfo(when, open(c)), ring);
    }

    /** A separate request code, so that the test never replaces the real alarm. */
    static void armTest(Context c, long when) {
        PendingIntent ring = PendingIntent.getBroadcast(c, 1,
                new Intent(c, AlarmReceiver.class).setAction(RING).putExtra(TEST, true),
                PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class)
                .setAlarmClock(new AlarmManager.AlarmClockInfo(when, open(c)), ring);
    }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    }
}
