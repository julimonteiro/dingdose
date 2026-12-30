package dev.jcmonteiro.remedio;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class MainActivity extends Activity {
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH'h'mm");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };
    private TextView label, time, countdown, detail, test;
    private DoseRing ring;
    private WeekDots week;
    private HoldButton button;
    private LinearLayout checks, history;
    private String shownHistory;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(32), dp(24), dp(24));

        label = text(page, 18, R.color.muted);
        ring = new DoseRing(this);
        page.addView(ring, spaced(dp(260), 16));
        time = text(page, 56, R.color.ink);
        time.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        countdown = text(page, 18, R.color.ink);
        detail = text(page, 14, R.color.muted);
        week = new WeekDots(this);
        page.addView(week, spaced(dp(72), 20));

        button = new HoldButton(this);
        button.onHeld(this::held);
        page.addView(button, spaced(dp(88), 20));

        checks = new LinearLayout(this);
        checks.setOrientation(LinearLayout.VERTICAL);
        page.addView(checks, spaced(-2, 32));

        test = pill("Testar alarme em 10 segundos");
        test.setOnClickListener(v -> {
            Alarms.armTest(this, System.currentTimeMillis() + 10_000);
            Toast.makeText(this, "Pode fechar o app e apagar a tela", Toast.LENGTH_LONG).show();
        });
        page.addView(test, spaced(-2, 16));

        history = new LinearLayout(this);
        history.setOrientation(LinearLayout.VERTICAL);
        page.addView(history, spaced(-2, 32));

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        RingService.restore(this);
        Alarms.schedule(this);
        listChecks();
        tick.run();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private void held() {
        boolean onlyTest = RingService.ringing && RingService.testing;
        if (!onlyTest) Alarms.confirm(this);
        stopService(new Intent(this, RingService.class));
        if (!onlyTest) getSystemService(NotificationManager.class).cancelAll();
        refresh();
    }

    private void refresh() {
        LocalDateTime now = LocalDateTime.now(), confirmed = Alarms.confirmed(this);
        LocalDateTime due = Schedule.pending(now, confirmed);
        LocalDateTime dose = Schedule.confirmable(now, confirmed);
        LocalDateTime next = Schedule.nextSlot(now);
        if (!next.isAfter(confirmed)) next = Schedule.nextSlot(next);
        setTurnScreenOn(due != null || RingService.ringing);

        if (RingService.ringing && RingService.testing) {
            label.setText("Teste do alarme");
            time.setText(now.format(HOUR));
            button.setText("Segure para parar o teste");
            button.setVisibility(View.VISIBLE);
        } else {
            label.setText(due != null ? "TOME O REMÉDIO" : "Próxima dose " + day(next.toLocalDate()));
            time.setText((due != null ? due : next).format(HOUR));
            button.setText(due != null ? "Segure: já tomei" : "Segure: já tomei a próxima");
            button.setVisibility(dose != null ? View.VISIBLE : View.GONE);
        }
        label.setTextColor(getColor(due != null ? R.color.alert : R.color.muted));

        LocalDateTime lastTook = Alarms.tookAt(this, confirmed);
        Schedule.Mood mood = Schedule.mood(now, confirmed, lastTook);
        if (RingService.ringing && RingService.testing) mood = Schedule.Mood.FURIOUS;
        ring.show(Schedule.progress(now, confirmed), mood);

        long minutes = Math.abs(Duration.between(now, due != null ? due : next).toMinutes());
        String span = minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "min" : minutes + " min";
        countdown.setText(due != null ? "atrasada há " + span : "em " + span);

        String info = mood == Schedule.Mood.HAPPY ? "Boa! Dose registrada."
                : mood == Schedule.Mood.ANNOYED ? "Ei. O remédio."
                : mood == Schedule.Mood.FURIOUS ? "SÉRIO? Toma logo."
                : "Todos os dias às 09h30 e 21h30";
        LocalDateTime missed = due == null ? null : Schedule.missed(now, confirmed);
        if (missed != null && missed.isAfter(Alarms.since(this)))
            info = "A dose das " + missed.format(HOUR) + " também ficou sem confirmação. "
                    + "Não dobre a dose sem orientação médica.";
        detail.setText(info);
        listHistory(now, confirmed, due);
        week.show(this, now, due);
    }

    /** The last two weeks of doses: taken (and when), not confirmed, or still waiting. */
    private void listHistory(LocalDateTime now, LocalDateTime confirmed, LocalDateTime due) {
        StringBuilder rows = new StringBuilder();
        for (LocalDateTime slot : Schedule.history(now, Alarms.since(this), confirmed, 28)) {
            LocalDateTime took = Alarms.tookAt(this, slot);
            rows.append(day(slot.toLocalDate())).append(' ').append(slot.format(HOUR)).append("  ·  ")
                    .append(took != null ? "✓ tomei às " + took.format(HOUR)
                            : slot.equals(due) ? "aguardando" : "✗ não confirmei")
                    .append('\n');
        }
        String all = rows.toString().trim();
        if (all.equals(shownHistory)) return;
        shownHistory = all;
        history.removeAllViews();
        text(history, 18, R.color.ink).setText("Histórico");
        for (String row : all.isEmpty() ? new String[]{"Ainda sem registros"} : all.split("\n"))
            text(history, 16, row.contains("✗") ? R.color.alert : R.color.muted).setText(row);
    }

    /** Only what is still missing for the alarm to be reliable. */
    private void listChecks() {
        checks.removeAllViews();
        Uri me = Uri.fromParts("package", getPackageName(), null);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled())
            check("Liberar notificações", new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        if (!nm.isNotificationPolicyAccessGranted())
            check("Tocar no Não Perturbe", new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
            check("Tirar a restrição de bateria", new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me));
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent())
            check("Permitir alarme em tela cheia", new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, me));
        if (!getPackageManager().isAutoRevokeWhitelisted())
            check("Desligar “pausar app se não usado”", new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me));
    }

    private void check(String name, Intent fix) {
        TextView row = pill("⚠  " + name);
        row.setOnClickListener(v -> startActivity(fix));
        checks.addView(row, spaced(-2, 8));
    }

    private static String day(LocalDate date) {
        long diff = date.toEpochDay() - LocalDate.now().toEpochDay();
        return diff == 0 ? "hoje" : diff == 1 ? "amanhã" : diff == -1 ? "ontem"
                : date.format(DateTimeFormatter.ofPattern("dd/MM"));
    }

    private TextView text(LinearLayout parent, int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(getColor(color));
        t.setGravity(Gravity.CENTER);
        parent.addView(t, spaced(-2, 4));
        return t;
    }

    private TextView pill(String name) {
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.ink));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(56));
        t.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(getColor(R.color.surface));
        shape.setCornerRadius(dp(28));
        t.setBackground(shape);
        return t;
    }

    private LinearLayout.LayoutParams spaced(int height, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, height);
        p.topMargin = dp(top);
        return p;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
