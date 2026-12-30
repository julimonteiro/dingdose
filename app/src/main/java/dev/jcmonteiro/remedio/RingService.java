package dev.jcmonteiro.remedio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.time.format.DateTimeFormatter;

/** One burst of noise. The alarm chain in {@link Alarms} is what makes it come back. */
public class RingService extends Service {
    private static final int ID = 1;
    private static final long RING_MS = 60_000;
    static boolean ringing, testing;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private AudioFocusRequest focus;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        boolean test = intent != null && intent.getBooleanExtra(Alarms.TEST, false);
        boolean already = ringing;
        if (!already) testing = test;
        else if (!test) testing = false; // a real dose takes over a running test
        Notification n = notification();
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);
        else startForeground(ID, n);
        if (!already) ring();
        return START_NOT_STICKY;
    }

    private void ring() {
        ringing = true;
        AudioManager audio = getSystemService(AudioManager.class);
        boolean inCall = audio.getMode() != AudioManager.MODE_NORMAL;
        pierceDoNotDisturb();
        getSystemService(Vibrator.class).vibrate(
                VibrationEffect.createWaveform(new long[]{0, 800, 300, 800, 700}, 0),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
        handler.postDelayed(this::stopSelf, testing ? 20_000 : RING_MS);
        if (inCall) return; // during a call only vibrate

        SharedPreferences p = Alarms.prefs(this);
        if (!p.contains("volume")) p.edit().putInt("volume", audio.getStreamVolume(AudioManager.STREAM_ALARM)).commit();
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);

        AudioAttributes alarm = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(alarm).build();
        audio.requestAudioFocus(focus);
        // own sound from the APK: works before the first unlock, unlike the user's ringtone
        player = MediaPlayer.create(this, R.raw.alarm, alarm, audio.generateAudioSessionId());
        if (player != null) {
            player.setLooping(true);
            player.start();
        }
    }

    private void pierceDoNotDisturb() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        int filter = nm.getCurrentInterruptionFilter();
        if (!nm.isNotificationPolicyAccessGranted() || filter == NotificationManager.INTERRUPTION_FILTER_ALL) return;
        SharedPreferences p = Alarms.prefs(this);
        if (!p.contains("filter")) p.edit().putInt("filter", filter).commit();
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
    }

    /** Puts volume and Do Not Disturb back. Saved on disk, so it also repairs after a killed process. */
    static void restore(Context c) {
        if (ringing) return;
        SharedPreferences p = Alarms.prefs(c);
        if (p.contains("volume"))
            c.getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_ALARM, p.getInt("volume", 0), 0);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (p.contains("filter") && nm.isNotificationPolicyAccessGranted()
                && nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL)
            nm.setInterruptionFilter(p.getInt("filter", NotificationManager.INTERRUPTION_FILTER_ALL));
        p.edit().remove("volume").remove("filter").commit();
    }

    private Notification notification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        // bypassDnd only sticks if policy access exists when the channel is created, hence two channels
        boolean bypass = nm.isNotificationPolicyAccessGranted();
        String id = bypass ? "alarm_dnd" : "alarm";
        NotificationChannel channel = new NotificationChannel(id, "Hora do remédio", NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null, null); // the service makes the noise
        channel.setBypassDnd(bypass);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(channel);
        String title = testing || Alarms.pending(this) == null ? "Teste do alarme"
                : "TOME O REMÉDIO (" + Alarms.pending(this).format(DateTimeFormatter.ofPattern("HH'h'mm")) + ")";
        return new Notification.Builder(this, id)
                .setSmallIcon(R.drawable.ic_pill)
                .setContentTitle(title)
                .setContentText("Abra e segure o botão para confirmar")
                .setCategory(Notification.CATEGORY_ALARM)
                .setColor(getColor(R.color.accent))
                .setOngoing(true)
                .setContentIntent(Alarms.open(this))
                .setFullScreenIntent(Alarms.open(this), true)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) player.release();
        if (focus != null) getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        getSystemService(Vibrator.class).cancel();
        ringing = false;
        restore(this);
        // the reminder stays on screen between bursts until the dose is confirmed
        stopForeground(!testing && Alarms.pending(this) != null ? STOP_FOREGROUND_DETACH : STOP_FOREGROUND_REMOVE);
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
