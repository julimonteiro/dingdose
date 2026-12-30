package dev.jcmonteiro.remedio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** The last seven days, morning above night: filled = taken, red = not confirmed, hollow = not due. */
final class WeekDots extends View {
    private static final int TAKEN = 1, MISSED = 2, WAITING = 3, NONE = 0;
    private final int[][] state = new int[7][Schedule.TIMES.length];
    private final String[] names = new String[7];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    WeekDots(Context c) { super(c); }

    void show(Context c, LocalDateTime now, LocalDateTime due) {
        String[] week = {"seg", "ter", "qua", "qui", "sex", "sáb", "dom"};
        int taken = 0, missed = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate day = now.toLocalDate().minusDays(6 - i);
            names[i] = week[day.getDayOfWeek().getValue() - 1];
            for (int j = 0; j < Schedule.TIMES.length; j++) {
                LocalTime at = Schedule.TIMES[j];
                LocalDateTime slot = day.atTime(at);
                if (Alarms.tookAt(c, slot) != null) { state[i][j] = TAKEN; taken++; }
                else if (slot.equals(due)) state[i][j] = WAITING;
                else if (slot.isAfter(Alarms.since(c)) && !slot.isAfter(now)) { state[i][j] = MISSED; missed++; }
                else state[i][j] = NONE;
            }
        }
        setContentDescription("Últimos sete dias: " + taken + " doses tomadas, " + missed + " sem confirmação");
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float column = getWidth() / 7f, row = getHeight() / 3f, radius = row * 0.3f;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(row * 0.55f);
        for (int i = 0; i < 7; i++) {
            float x = column * (i + 0.5f);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(getContext().getColor(R.color.muted));
            canvas.drawText(names[i] == null ? "" : names[i], x, row * 2.85f, paint);
            for (int j = 0; j < Schedule.TIMES.length; j++) {
                float y = row * (j + 0.5f);
                int s = state[i][j];
                paint.setStyle(s == TAKEN || s == MISSED ? Paint.Style.FILL : Paint.Style.STROKE);
                paint.setStrokeWidth(radius * 0.35f);
                paint.setColor(getContext().getColor(s == MISSED ? R.color.alert : R.color.surface));
                if (s == TAKEN || s == WAITING) paint.setShader(Brand.across(0, 0, getWidth(), 0));
                canvas.drawCircle(x, y, radius, paint);
                paint.setShader(null);
            }
        }
    }
}
