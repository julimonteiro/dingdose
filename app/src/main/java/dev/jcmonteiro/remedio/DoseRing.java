package dev.jcmonteiro.remedio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** The ring that closes as the dose approaches, with the icon's capsule inside, wearing its mood. */
final class DoseRing extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress;
    private Schedule.Mood mood = Schedule.Mood.CALM;

    DoseRing(Context c) {
        super(c);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void show(float progress, Schedule.Mood mood) {
        this.progress = progress;
        this.mood = mood;
        setContentDescription(getContext().getString(mood == Schedule.Mood.HAPPY ? R.string.capsule_happy
                : mood == Schedule.Mood.CALM ? R.string.capsule_calm : R.string.capsule_angry));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        // everything below is drawn on a 100 x 100 board centred in the view
        float unit = Math.min(getWidth(), getHeight()) / 100f;
        canvas.translate(getWidth() / 2f - 50 * unit, getHeight() / 2f - 50 * unit);
        canvas.scale(unit, unit);

        paint.setStrokeWidth(5);
        paint.setShader(null);
        paint.setColor(getContext().getColor(R.color.card_track));
        canvas.drawCircle(50, 50, 46, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(Brand.across(20, 0, 80, 100));
        canvas.drawArc(4, 4, 96, 96, -90, 360 * progress, false, paint);

        boolean angry = mood == Schedule.Mood.ANNOYED || mood == Schedule.Mood.FURIOUS;
        boolean moving = ValueAnimator.areAnimatorsEnabled();
        double t = moving ? SystemClock.uptimeMillis() / 1000.0 : 0;
        if (angry) {
            float shake = mood == Schedule.Mood.FURIOUS ? 6 : 3;
            canvas.rotate(shake * (float) Math.sin(t * 22), 50, 50);
        } else {
            canvas.translate(0, 1.2f * (float) Math.sin(t * 2));
        }

        // the capsule, outlined like the icon
        paint.setStrokeWidth(3.4f);
        paint.setShader(Brand.across(62, 18, 38, 82));
        canvas.drawRoundRect(32, 19, 68, 81, 18, 18, paint);
        canvas.drawLine(32, 50, 68, 50, paint);

        // the face lives in the upper half
        paint.setShader(null);
        paint.setColor(getContext().getColor(R.color.card_ink));
        paint.setStrokeWidth(2.6f);
        boolean blink = moving && !angry && SystemClock.uptimeMillis() % 4000 < 130;
        if (mood == Schedule.Mood.HAPPY) {
            canvas.drawArc(39, 31, 47, 39, 200, 140, false, paint);
            canvas.drawArc(53, 31, 61, 39, 200, 140, false, paint);
        } else if (blink) {
            canvas.drawLine(41, 34, 45, 34, paint);
            canvas.drawLine(55, 34, 59, 34, paint);
        } else {
            canvas.drawPoint(43, 34.5f, paint);
            canvas.drawPoint(57, 34.5f, paint);
        }
        if (angry) {
            canvas.drawLine(38, 27, 46, 30.5f, paint);
            canvas.drawLine(62, 27, 54, 30.5f, paint);
        }
        if (mood == Schedule.Mood.FURIOUS) canvas.drawOval(45, 39.5f, 55, 46.5f, paint);
        else if (mood == Schedule.Mood.ANNOYED) canvas.drawArc(43, 41, 57, 51, 210, 120, false, paint);
        else if (mood == Schedule.Mood.HAPPY) canvas.drawArc(42, 34, 58, 46, 30, 120, false, paint);
        else canvas.drawArc(44, 36, 56, 44, 40, 100, false, paint);

        if (moving && isShown()) postInvalidateDelayed(angry ? 16 : 50);
    }
}
