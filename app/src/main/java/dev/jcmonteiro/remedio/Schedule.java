package dev.jcmonteiro.remedio;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The dose rules, free of Android. A dose is named by its wall-clock slot (date + 09:30 or 21:30), so
 * travel and DST never double or drop one. {@code confirmed} is the latest slot that needs no more alarms.
 */
public final class Schedule {
    static final LocalTime[] TIMES = {LocalTime.of(9, 30), LocalTime.of(21, 30)};
    static final int EARLY_MINUTES = 60;

    /** Latest slot at or before now. */
    static LocalDateTime lastSlot(LocalDateTime now) {
        for (int back = 0; ; back++)
            for (int i = TIMES.length - 1; i >= 0; i--) {
                LocalDateTime slot = now.toLocalDate().minusDays(back).atTime(TIMES[i]);
                if (!slot.isAfter(now)) return slot;
            }
    }

    /** First slot strictly after now. */
    static LocalDateTime nextSlot(LocalDateTime now) {
        for (int ahead = 0; ; ahead++)
            for (LocalTime time : TIMES) {
                LocalDateTime slot = now.toLocalDate().plusDays(ahead).atTime(time);
                if (slot.isAfter(now)) return slot;
            }
    }

    /** The dose to be nagging about, or null. */
    static LocalDateTime pending(LocalDateTime now, LocalDateTime confirmed) {
        LocalDateTime last = lastSlot(now);
        return last.isAfter(confirmed) ? last : null;
    }

    /** The dose before the pending one, if it was never confirmed either. */
    static LocalDateTime missed(LocalDateTime now, LocalDateTime confirmed) {
        LocalDateTime before = lastSlot(lastSlot(now).minusMinutes(1));
        return before.isAfter(confirmed) ? before : null;
    }

    /** Doses after {@code since} that are due or already confirmed, newest first. */
    static List<LocalDateTime> history(LocalDateTime now, LocalDateTime since, LocalDateTime confirmed, int limit) {
        LocalDateTime last = lastSlot(now);
        LocalDateTime slot = confirmed.isAfter(last) ? confirmed : last;
        List<LocalDateTime> slots = new ArrayList<>();
        for (; slot.isAfter(since) && slots.size() < limit; slot = lastSlot(slot.minusMinutes(1))) slots.add(slot);
        return slots;
    }

    enum Mood { CALM, HAPPY, ANNOYED, FURIOUS }

    /** The mascot's face. {@code took} is when the latest confirmed dose was taken, or null. */
    static Mood mood(LocalDateTime now, LocalDateTime confirmed, LocalDateTime took) {
        LocalDateTime due = pending(now, confirmed);
        if (due != null) return Duration.between(due, now).toMinutes() < 15 ? Mood.ANNOYED : Mood.FURIOUS;
        boolean fresh = took != null && Duration.between(took, now).toMinutes() < 30;
        return fresh ? Mood.HAPPY : Mood.CALM;
    }

    /** How full the ring is: 0 right after a dose, 1 when the next one is due. */
    static float progress(LocalDateTime now, LocalDateTime confirmed) {
        if (pending(now, confirmed) != null) return 1;
        LocalDateTime last = lastSlot(now);
        LocalDateTime from = confirmed.isAfter(last) ? confirmed : last;
        float done = Duration.between(from, now).getSeconds()
                / (float) Duration.between(from, nextSlot(from)).getSeconds();
        return Math.max(0, Math.min(1, done));
    }

    /** When the phone must ring next. */
    static LocalDateTime nextWake(LocalDateTime now, LocalDateTime confirmed) {
        LocalDateTime next = nextSlot(now);
        LocalDateTime due = pending(now, confirmed);
        if (due == null) return next.isAfter(confirmed) ? next : nextSlot(next);
        LocalDateTime nag = now.plusMinutes(Duration.between(due, now).toMinutes() < 15 ? 3 : 2);
        return nag.isBefore(next) ? nag : next;
    }

    /** The dose a "took it" would cover right now, or null. */
    static LocalDateTime confirmable(LocalDateTime now, LocalDateTime confirmed) {
        LocalDateTime due = pending(now, confirmed);
        if (due != null) return due;
        LocalDateTime next = nextSlot(now);
        boolean soon = !next.isAfter(now.plusMinutes(EARLY_MINUTES));
        return soon && next.isAfter(confirmed) ? next : null;
    }

    static LocalDateTime confirm(LocalDateTime now, LocalDateTime confirmed) {
        LocalDateTime dose = confirmable(now, confirmed);
        return dose == null ? confirmed : dose;
    }

    /** A confirmation further ahead than the early window can only come from a wrong clock. */
    static LocalDateTime sanitize(LocalDateTime now, LocalDateTime confirmed) {
        return confirmed.isAfter(now.plusMinutes(EARLY_MINUTES)) ? lastSlot(now) : confirmed;
    }
}
