package dev.jcmonteiro.remedio;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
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
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Laid out like a messaging app: header, feature card, segmented tabs, rows, floating bottom bar. */
public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private LinearLayout today, past, warnings, todayRows, pastRows;
    private TextView label, time, countdown, phrase, badge;
    private TextView[] segments, tabs;
    private DoseRing ring;
    private HoldButton button;
    private WeekDots week;
    private int tab, segment;
    private String shown = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = column();
        root.setFitsSystemWindows(true);
        root.addView(header(), spaced(-2, 12));

        LinearLayout page = column();
        page.setPadding(dp(16), 0, dp(16), dp(16));
        page.addView(today = column());
        page.addView(past = column());
        buildToday();
        buildPast();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bottomBar(), spaced(-2, 4));
        setContentView(root);
        select(0);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        RingService.restore(this);
        Alarms.schedule(this);
        if (Alarms.pending(this) != null) select(0);
        listWarnings();
        shown = "";
        tick.run();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    // ---- building blocks ----

    private View header() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        row.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout names = column();
        names.setPadding(dp(12), 0, 0, 0);
        text(names, "DingDose", 22, R.color.ink, true);
        text(names, getString(R.string.tagline, Format.time(this, Schedule.TIMES[0]), Format.time(this, Schedule.TIMES[1])), 13, R.color.muted, false);
        row.addView(names);
        return row;
    }

    private void buildToday() {
        warnings = column();
        today.addView(warnings);

        // the pale card with the illustration on the right
        LinearLayout card = column();
        card.setPadding(dp(20), dp(18), dp(20), dp(20));
        card.setBackground(featureCard());
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = column();
        label = text(words, "", 15, R.color.card_ink, true);
        time = text(words, "", 46, R.color.card_ink, true);
        countdown = text(words, "", 15, R.color.card_muted, false);
        phrase = text(words, "", 13, R.color.card_muted, false);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        ring = new DoseRing(this);
        top.addView(ring, new LinearLayout.LayoutParams(dp(136), dp(136)));
        card.addView(top);
        button = new HoldButton(this);
        button.onHeld(this::held);
        card.addView(button, spaced(dp(60), 14));
        today.addView(card, spaced(-2, 16));

        LinearLayout weekCard = column();
        weekCard.setPadding(dp(12), dp(14), dp(12), dp(10));
        weekCard.setBackground(round(R.color.surface, 20));
        week = new WeekDots(this);
        weekCard.addView(week, new LinearLayout.LayoutParams(-1, dp(72)));
        today.addView(weekCard, spaced(-2, 12));

        today.addView(todayRows = column(), spaced(-2, 8));
    }

    private void buildPast() {
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        bar.setBackground(round(R.color.surface, 26));
        segments = new TextView[]{chip(getString(R.string.all)), chip(getString(R.string.taken)), chip(getString(R.string.missed))};
        for (int i = 0; i < segments.length; i++) {
            int index = i;
            segments[i].setOnClickListener(v -> {
                segment = index;
                shown = "";
                refresh();
            });
            bar.addView(segments[i], new LinearLayout.LayoutParams(0, dp(44), i == 2 ? 1.4f : 1));
        }
        past.addView(bar, spaced(-2, 16));
        past.addView(pastRows = column(), spaced(-2, 8));
    }

    private View bottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(round(R.color.surface, 40));
        tabs = new TextView[]{navItem(getString(R.string.tab_today), R.drawable.ic_pill),
                navItem(getString(R.string.tab_history), R.drawable.ic_list)};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            tabs[i].setOnClickListener(v -> select(index));
            FrameLayout slot = new FrameLayout(this);
            slot.addView(tabs[i], new FrameLayout.LayoutParams(-1, -1));
            if (i == 0) {
                badge = badge("1");
                FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                corner.leftMargin = dp(32);
                slot.addView(badge, corner);
            }
            bar.addView(slot, new LinearLayout.LayoutParams(0, dp(60), 1));
        }
        LinearLayout frame = column();
        frame.setPadding(dp(32), 0, dp(32), dp(8));
        frame.addView(bar);
        return frame;
    }

    private void select(int index) {
        tab = index;
        today.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        past.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setBackground(i == tab ? round(R.color.bg, 32) : null);
            int color = getColor(i == tab ? R.color.accent : R.color.muted);
            tabs[i].setTextColor(color);
            tabs[i].getCompoundDrawables()[1].setTint(color);
            tabs[i].setSelected(i == tab);
        }
        shown = "";
    }

    // ---- state ----

    private void held() {
        Alarms.confirm(this);
        stopService(new Intent(this, RingService.class));
        getSystemService(NotificationManager.class).cancelAll();
        refresh();
    }

    private void refresh() {
        LocalDateTime now = LocalDateTime.now(), confirmed = Alarms.confirmed(this);
        LocalDateTime due = Schedule.pending(now, confirmed);
        LocalDateTime dose = Schedule.confirmable(now, confirmed);
        LocalDateTime next = Schedule.nextSlot(now);
        if (!next.isAfter(confirmed)) next = Schedule.nextSlot(next);
        setTurnScreenOn(due != null || RingService.ringing);

        label.setText(due != null ? getString(R.string.take_now)
                : getString(R.string.next_dose, Format.day(this, next.toLocalDate())));
        label.setTextColor(getColor(due != null ? R.color.card_alert : R.color.card_ink));
        time.setText(Format.time(this, due != null ? due : next));
        long minutes = Math.abs(Duration.between(now, due != null ? due : next).toMinutes());
        String span = minutes >= 60 ? getString(R.string.hours_minutes, minutes / 60, minutes % 60)
                : getString(R.string.minutes, minutes);
        countdown.setText(getString(due != null ? R.string.late_span : R.string.in_span, span));

        Schedule.Mood mood = Schedule.mood(now, confirmed, Alarms.tookAt(this, confirmed));
        ring.show(Schedule.progress(now, confirmed), mood);
        LocalDateTime missed = due == null ? null : Schedule.missed(now, confirmed);
        boolean both = missed != null && missed.isAfter(Alarms.since(this));
        phrase.setText(both ? getString(R.string.missed_too, Format.time(this, missed))
                : getString(mood == Schedule.Mood.HAPPY ? R.string.mood_happy
                : mood == Schedule.Mood.ANNOYED ? R.string.mood_annoyed
                : mood == Schedule.Mood.FURIOUS ? R.string.mood_furious : R.string.mood_calm));

        button.setText(due != null ? R.string.hold_due : R.string.hold_early);
        button.setVisibility(dose != null ? View.VISIBLE : View.GONE);
        badge.setVisibility(due != null ? View.VISIBLE : View.GONE);
        week.show(this, now, due);
        listDoses(now, confirmed, due);
    }

    /** Rows are rebuilt only when something in them changes. */
    private void listDoses(LocalDateTime now, LocalDateTime confirmed, LocalDateTime due) {
        List<LocalDateTime> history = Schedule.history(now, Alarms.since(this), confirmed, 28);
        List<LocalDateTime> missed = new ArrayList<>(), taken = new ArrayList<>();
        for (LocalDateTime slot : history)
            if (Alarms.tookAt(this, slot) != null) taken.add(slot);
            else if (!slot.equals(due)) missed.add(slot);
        String key = segment + "|" + now.toLocalDate() + "|" + due + "|" + history + taken;
        if (key.equals(shown)) return;
        shown = key;

        todayRows.removeAllViews();
        for (LocalTime at : Schedule.TIMES) row(todayRows, now.toLocalDate().atTime(at), now, due);

        segments[2].setText(missed.isEmpty() ? getString(R.string.missed) : getString(R.string.missed_count, missed.size()));
        for (int i = 0; i < segments.length; i++) {
            segments[i].setBackground(i == segment ? round(R.color.bg, 22) : null);
            segments[i].setTextColor(getColor(i == segment ? R.color.ink : R.color.muted));
        }
        pastRows.removeAllViews();
        List<LocalDateTime> list = segment == 0 ? history : segment == 1 ? taken : missed;
        for (LocalDateTime slot : list) row(pastRows, slot, now, due);
        if (list.isEmpty()) {
            TextView empty = text(pastRows, getString(R.string.empty), 15, R.color.muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(40), 0, 0);
        }
    }

    private void row(LinearLayout list, LocalDateTime slot, LocalDateTime now, LocalDateTime due) {
        boolean morning = slot.getHour() < 12, waiting = slot.equals(due);
        LocalDateTime took = Alarms.tookAt(this, slot);
        boolean missed = took == null && !waiting && slot.isAfter(Alarms.since(this)) && !slot.isAfter(now);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        FrameLayout avatar = new FrameLayout(this);
        TextView tile = new TextView(this);
        tile.setText(Format.hourTile(this, slot));
        tile.setTextSize(17);
        tile.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tile.setTextColor(getColor(R.color.navy));
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(round(morning ? R.color.morning : R.color.night, 16));
        avatar.addView(tile, new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM | Gravity.START));
        if (waiting) avatar.addView(badge("1"), new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END));
        row.addView(avatar, new LinearLayout.LayoutParams(dp(58), dp(58)));

        LinearLayout words = column();
        words.setPadding(dp(12), 0, dp(8), 0);
        text(words, getString(morning ? R.string.morning : R.string.night), 17, R.color.ink, false);
        String status = took != null ? getString(R.string.status_taken, Format.time(this, took))
                : getString(waiting ? R.string.status_waiting : missed ? R.string.status_missed
                : slot.isAfter(now) ? R.string.status_later : R.string.status_none);
        text(words, status, 14, missed || waiting ? R.color.alert : R.color.muted, false);
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView date = new TextView(this);
        date.setText(Format.day(this, slot.toLocalDate()));
        date.setTextSize(13);
        date.setTextColor(getColor(R.color.muted));
        row.addView(date);
        if (took == null && !waiting && !slot.isAfter(now))
            row.setOnClickListener(v -> askTaken(slot));
        list.addView(row);
    }

    /** The app's own card and buttons, rather than the system dialog. */
    private void askTaken(LocalDateTime slot) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = column();
        card.setPadding(dp(20), dp(22), dp(20), dp(20));
        card.setBackground(round(R.color.surface, 22));
        text(card, getString(R.string.mark_question, Format.day(this, slot.toLocalDate()), Format.time(this, slot)),
                19, R.color.ink, true);

        TextView yes = dialogButton(R.string.mark_yes, R.color.on_accent, R.color.accent);
        yes.setOnClickListener(v -> {
            Alarms.markTaken(this, slot);
            shown = "";
            refresh();
            dialog.dismiss();
        });
        card.addView(yes, spaced(dp(56), 20));
        TextView no = dialogButton(android.R.string.cancel, R.color.muted, R.color.bg);
        no.setOnClickListener(v -> dialog.dismiss());
        card.addView(no, spaced(dp(52), 10));

        dialog.setContentView(card);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.show();
        dialog.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels - dp(32), -2);
    }

    private TextView dialogButton(int label, int ink, int fill) {
        TextView t = chip(getString(label));
        t.setTextSize(17);
        t.setTextColor(getColor(ink));
        t.setBackground(round(fill, 14));
        return t;
    }

    /** One banner for whatever is still missing for the alarm to be reliable. */
    private void listWarnings() {
        Uri me = Uri.fromParts("package", getPackageName(), null);
        NotificationManager nm = getSystemService(NotificationManager.class);
        List<String> names = new ArrayList<>();
        List<Intent> fixes = new ArrayList<>();
        if (!nm.areNotificationsEnabled()) {
            names.add(getString(R.string.need_notifications));
            fixes.add(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
        if (!nm.isNotificationPolicyAccessGranted()) {
            names.add(getString(R.string.need_dnd));
            fixes.add(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
        if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) {
            names.add(getString(R.string.need_battery));
            fixes.add(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me));
        }
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
            names.add(getString(R.string.need_fullscreen));
            fixes.add(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, me));
        }
        if (!getPackageManager().isAutoRevokeWhitelisted()) {
            names.add(getString(R.string.need_unused));
            fixes.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me));
        }

        warnings.removeAllViews();
        if (names.isEmpty()) return;
        LinearLayout card = column();
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setBackground(featureCard());
        text(card, getString(R.string.warn_title), 19, R.color.card_ink, true);
        text(card, getString(R.string.warn_missing, String.join(", ", names)), 14, R.color.card_muted, false);
        TextView fix = chip(getString(R.string.warn_fix));
        fix.setTextColor(getColor(R.color.on_accent));
        fix.setBackground(round(R.color.accent, 12));
        fix.setPadding(dp(20), 0, dp(20), 0);
        fix.setOnClickListener(v -> startActivity(fixes.get(0)));
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, dp(48));
        place.topMargin = dp(12);
        card.addView(fix, place);
        warnings.addView(card, spaced(-2, 16));
    }

    // ---- small helpers ----

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(getColor(color));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(t);
        return t;
    }

    private TextView chip(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView navItem(String name, int icon) {
        TextView t = chip(name);
        t.setTextSize(12);
        Drawable d = getDrawable(icon).mutate();
        d.setBounds(0, 0, dp(24), dp(24));
        t.setCompoundDrawables(null, d, null, null);
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    private TextView badge(String value) {
        TextView t = chip(value);
        t.setTextSize(11);
        t.setTextColor(getColor(R.color.navy));
        t.setBackground(round(R.color.badge, 10));
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(getColor(color));
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private GradientDrawable featureCard() {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1C2B66, 0xFF062E60});
        shape.setCornerRadius(dp(22));
        return shape;
    }

    private LinearLayout.LayoutParams spaced(int height, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, height);
        p.topMargin = dp(top);
        return p;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
