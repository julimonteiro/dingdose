package dev.jcmonteiro.remedio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.Test;

public class ScheduleTest {
    private static LocalDateTime at(int day, int h, int m) { return LocalDateTime.of(2027, 1, day, h, m); }
    private static final LocalDateTime AM = at(10, 9, 30), PM = at(10, 21, 30);

    @Test public void lastAndNextSlot() {
        assertEquals(at(9, 21, 30), Schedule.lastSlot(at(10, 9, 29)));
        assertEquals(AM, Schedule.lastSlot(AM));
        assertEquals(PM, Schedule.nextSlot(AM));
        assertEquals(AM, Schedule.nextSlot(at(10, 0, 0)));
        assertEquals(at(11, 9, 30), Schedule.nextSlot(PM));
    }

    @Test public void crossesYearBoundary() {
        LocalDateTime nye = LocalDateTime.of(2026, 12, 31, 22, 0);
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 30), Schedule.nextSlot(nye));
    }

    @Test public void pendingUntilConfirmed() {
        LocalDateTime confirmed = at(9, 21, 30);
        assertNull(Schedule.pending(at(10, 9, 29), confirmed));
        assertEquals(AM, Schedule.pending(AM, confirmed));
        assertEquals(AM, Schedule.pending(at(10, 21, 29), confirmed));
        assertNull(Schedule.pending(at(10, 10, 0), AM));
    }

    @Test public void newerSlotReplacesUnconfirmedOne() {
        LocalDateTime confirmed = at(9, 21, 30);
        assertEquals(PM, Schedule.pending(at(10, 21, 30), confirmed));
        assertEquals(AM, Schedule.missed(at(10, 21, 31), confirmed));
        assertNull(Schedule.missed(at(10, 9, 31), confirmed));
    }

    @Test public void nagsEveryThreeMinutesThenEveryTwo() {
        LocalDateTime confirmed = at(9, 21, 30);
        assertEquals(at(10, 9, 33), Schedule.nextWake(AM, confirmed));
        assertEquals(at(10, 9, 47), Schedule.nextWake(at(10, 9, 44), confirmed));
        assertEquals(at(10, 9, 47), Schedule.nextWake(at(10, 9, 45), confirmed));
        assertEquals(at(10, 14, 2), Schedule.nextWake(at(10, 14, 0), confirmed));
    }

    @Test public void nagNeverSkipsOverTheNextSlot() {
        assertEquals(PM, Schedule.nextWake(at(10, 21, 29), at(9, 21, 30)));
    }

    @Test public void sleepsUntilNextSlotWhenConfirmed() {
        assertEquals(PM, Schedule.nextWake(at(10, 9, 40), AM));
    }

    @Test public void confirmingPendingDose() {
        assertEquals(AM, Schedule.confirm(at(10, 12, 0), at(9, 21, 30)));
    }

    @Test public void confirmingUpToAnHourEarlySkipsThatAlarm() {
        LocalDateTime done = Schedule.confirm(at(10, 20, 30), AM);
        assertEquals(PM, done);
        assertEquals(at(11, 9, 30), Schedule.nextWake(at(10, 20, 31), done));
        assertNull(Schedule.pending(PM, done));
    }

    @Test public void confirmingTooEarlyChangesNothing() {
        assertEquals(AM, Schedule.confirm(at(10, 20, 29), AM));
        assertNull(Schedule.confirmable(at(10, 20, 29), AM));
    }

    @Test public void absurdFutureConfirmationIsDiscarded() {
        // clock was set far ahead, confirmed, then put back: alarms must not stay silent
        assertEquals(at(9, 21, 30), Schedule.sanitize(at(10, 8, 0), at(20, 9, 30)));
        assertEquals(PM, Schedule.sanitize(at(10, 20, 45), PM));
    }

    @Test public void wallClockSlotSurvivesDstGap() {
        // on 2027-03-28 London skips 01:00-02:00; 09:30 is still 09:30 local, 11h after 21:30
        ZoneId london = ZoneId.of("Europe/London");
        ZonedDateTime pm = LocalDateTime.of(2027, 3, 27, 21, 30).atZone(london);
        ZonedDateTime am = Schedule.nextSlot(pm.toLocalDateTime()).atZone(london);
        assertEquals(Duration.ofHours(11), Duration.between(pm, am));
    }

    @Test public void historyListsEveryDoseSinceTheStart() {
        LocalDateTime since = at(9, 21, 30);
        // newest first, the start itself left out, whether or not each one was confirmed
        assertEquals(java.util.Arrays.asList(PM, AM), Schedule.history(at(10, 22, 0), since, since, 10));
        assertEquals(java.util.Arrays.asList(PM), Schedule.history(at(10, 22, 0), since, since, 1));
        assertEquals(java.util.Collections.emptyList(), Schedule.history(at(10, 9, 0), since, since, 10));
    }

    @Test public void historyIncludesADoseTakenEarly() {
        assertEquals(java.util.Arrays.asList(PM, AM), Schedule.history(at(10, 21, 0), at(9, 21, 30), PM, 10));
    }

    @Test public void moodGetsWorseTheLongerADoseWaits() {
        LocalDateTime confirmed = at(9, 21, 30);
        assertEquals(Schedule.Mood.ANNOYED, Schedule.mood(at(10, 9, 44), confirmed, null));
        assertEquals(Schedule.Mood.FURIOUS, Schedule.mood(at(10, 9, 45), confirmed, null));
    }

    @Test public void moodIsHappyForHalfAnHourAfterADose() {
        assertEquals(Schedule.Mood.HAPPY, Schedule.mood(at(10, 10, 0), AM, at(10, 9, 31)));
        assertEquals(Schedule.Mood.CALM, Schedule.mood(at(10, 10, 2), AM, at(10, 9, 31)));
        assertEquals(Schedule.Mood.CALM, Schedule.mood(at(10, 10, 0), AM, null));
    }

    @Test public void ringFillsFromOneDoseToTheNext() {
        assertEquals(0.5f, Schedule.progress(at(10, 15, 30), AM), 0.001f);
        assertEquals(1f, Schedule.progress(at(10, 9, 31), at(9, 21, 30)), 0.001f);
        // taken early: now counting towards tomorrow morning
        assertEquals(0f, Schedule.progress(at(10, 21, 0), PM), 0.05f);
    }
}
