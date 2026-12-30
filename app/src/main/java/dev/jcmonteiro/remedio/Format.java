package dev.jcmonteiro.remedio;

import android.content.Context;
import android.text.format.DateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/** Times and dates the way the phone writes them, in the language the texts are in. */
final class Format {
    /** The phone's locale when the app speaks it; otherwise the language of the fallback texts. */
    static Locale locale(Context c) {
        Locale phone = c.getResources().getConfiguration().getLocales().get(0);
        String spoken = c.getString(R.string.language);
        return phone.getLanguage().equals(spoken) ? phone : Locale.forLanguageTag(spoken);
    }

    static String time(Context c, LocalTime time) {
        String pattern = DateFormat.getBestDateTimePattern(locale(c), DateFormat.is24HourFormat(c) ? "Hm" : "hm");
        return time.format(DateTimeFormatter.ofPattern(pattern, locale(c)));
    }

    static String time(Context c, LocalDateTime at) {
        return time(c, at.toLocalTime());
    }

    /** The short label on a row's square: "9h", or "9 AM" on a 12-hour phone. */
    static String hourTile(Context c, LocalDateTime at) {
        return DateFormat.is24HourFormat(c) ? at.getHour() + "h"
                : at.format(DateTimeFormatter.ofPattern("h a", locale(c)));
    }

    static String day(Context c, LocalDate date) {
        long diff = date.toEpochDay() - LocalDate.now().toEpochDay();
        if (diff >= -1 && diff <= 1)
            return c.getString(diff == 0 ? R.string.today : diff == 1 ? R.string.tomorrow : R.string.yesterday);
        String pattern = DateFormat.getBestDateTimePattern(locale(c), "ddMM");
        return date.format(DateTimeFormatter.ofPattern(pattern, locale(c)));
    }

    static String weekday(Context c, LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.SHORT, locale(c)).replace(".", "");
    }
}
