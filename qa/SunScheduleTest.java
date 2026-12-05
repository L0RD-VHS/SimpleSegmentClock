import com.b.redsegmentclock.SunSchedule;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/** Independent almanac reference estimates plus schedule boundary and calendar contracts. */
public final class SunScheduleTest {
    private static final TimeZone CENTRAL_EUROPE = TimeZone.getTimeZone("CET");
    private static int checks;
    private static long largestReferenceError;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static long local(int year, int month, int day, int hour, int minute) {
        Calendar calendar = new GregorianCalendar(CENTRAL_EUROPE, Locale.ROOT);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static String formatted(long instant) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT);
        format.setTimeZone(CENTRAL_EUROPE);
        return format.format(new Date(instant));
    }

    private static void near(long actual, long expected, String message) {
        long difference = Math.abs(actual - expected);
        largestReferenceError = Math.max(largestReferenceError, difference);
        check(difference <= 180_000L, message + ": expected " + formatted(expected)
                + ", actual " + formatted(actual));
    }

    public static void main(String[] args) {
        // Independent fixtures: Almanac for Computers (1990), rise/set method.
        // https://edwilliams.org/sunrise_sunset_algorithm.htm
        // Rounded minutes at the model grid point (50 N, 15 E), solar zenith 90°50′.
        // Times are CET or CEST, with the offset applicable at the event.
        // Columns: year, month, day, sunrise hour/minute, sunset hour/minute.
        int[][] references = {
                {2024, 2, 29, 6, 44, 17, 42},
                {2026, 3, 20, 6, 4, 18, 12},
                {2026, 3, 29, 6, 44, 19, 27},
                {2026, 6, 21, 4, 50, 21, 13},
                {2026, 9, 23, 6, 47, 18, 57},
                {2026, 10, 25, 6, 37, 16, 50},
                {2026, 12, 21, 7, 56, 16, 0},
                {2026, 12, 31, 7, 59, 16, 7},
                {2027, 1, 1, 7, 59, 16, 9}
        };
        for (int[] r : references) {
            SunSchedule.State state = SunSchedule.at(local(r[0], r[1], r[2], 12, 0));
            near(state.sunriseMillis, local(r[0], r[1], r[2], r[3], r[4]), "Almanac sunrise");
            near(state.sunsetMillis, local(r[0], r[1], r[2], r[5], r[6]), "Almanac sunset");
            checkBoundaries(state);
        }
        check(SunSchedule.DAY_BRIGHTNESS == 0.70f, "Day uses requested 70% brightness");
        check(SunSchedule.NIGHT_BRIGHTNESS == 0.0f, "Night uses requested 0% brightness");

        // Exercise every calendar date across a leap year and a normal year. This
        // checks midnight rollover and next sunrise without assuming a 24-hour day.
        checkWholeYear(2024, 366);
        checkWholeYear(2026, 365);
        checkDstDays();
        checkDefaultTimeZoneIndependence();
        checkCalendarRollovers();

        System.out.println("PASS: " + checks + " solar schedule checks; 9 independent almanac "
                + "dates (maximum difference " + largestReferenceError / 1000.0
                + " s), sunrise/sunset boundaries, 731 dates, leap day, DST, year rollover "
                + "and phone-timezone independence.");
    }

    private static void checkBoundaries(SunSchedule.State day) {
        SunSchedule.State beforeRise = SunSchedule.at(day.sunriseMillis - 1);
        SunSchedule.State atRise = SunSchedule.at(day.sunriseMillis);
        SunSchedule.State beforeSet = SunSchedule.at(day.sunsetMillis - 1);
        SunSchedule.State atSet = SunSchedule.at(day.sunsetMillis);
        check(!beforeRise.isDaytime, "Night until the exact calculated sunrise");
        check(beforeRise.nextChangeMillis == day.sunriseMillis, "Night's next change is sunrise");
        check(atRise.isDaytime, "Day starts at sunrise, inclusive");
        check(atRise.nextChangeMillis == day.sunsetMillis, "Day's next change is sunset");
        check(beforeSet.isDaytime, "Day continues until sunset");
        check(atSet.sunriseMillis == day.sunriseMillis, "Current day's sunrise retained after sunset");
        check(!atSet.isDaytime, "Night starts at sunset, inclusive");
        check(atSet.nextChangeMillis > day.sunsetMillis, "Next sunrise is strictly in the future");
        SunSchedule.State nextRise = SunSchedule.at(atSet.nextChangeMillis);
        check(nextRise.isDaytime && nextRise.sunriseMillis == atSet.nextChangeMillis,
                "Next transition is the following day's sunrise");
    }

    private static void checkWholeYear(int year, int expectedDays) {
        Calendar date = new GregorianCalendar(CENTRAL_EUROPE, Locale.ROOT);
        date.setTimeInMillis(local(year, 1, 1, 0, 0));
        int count = 0;
        while (date.get(Calendar.YEAR) == year) {
            long midnight = date.getTimeInMillis();
            SunSchedule.State state = SunSchedule.at(midnight);
            check(!state.isDaytime, "CET/CEST midnight is nighttime");
            check(state.nextChangeMillis == state.sunriseMillis && state.sunriseMillis > midnight,
                    "Midnight schedules today's sunrise, even on DST days");
            long daylight = state.sunsetMillis - state.sunriseMillis;
            check(daylight > 450L * 60_000L && daylight < 17L * 3_600_000L,
                    "Reference daylight stays within seasonal limits");
            Calendar next = (Calendar) date.clone();
            next.add(Calendar.DAY_OF_MONTH, 1);
            long nextMidnight = next.getTimeInMillis();
            check(state.sunriseMillis > midnight && state.sunsetMillis < nextMidnight,
                    "Both events belong to the selected CET/CEST date");
            SunSchedule.State lastInstant = SunSchedule.at(nextMidnight - 1);
            SunSchedule.State nextDay = SunSchedule.at(nextMidnight);
            check(!lastInstant.isDaytime && !nextDay.isDaytime,
                    "Local midnight does not briefly switch to day brightness");
            check(lastInstant.nextChangeMillis == nextDay.sunriseMillis,
                    "Following sunrise is stable across midnight");
            check(SunSchedule.at(midnight + 12L * 3_600_000L).isDaytime,
                    "Midday uses day brightness throughout the year");
            date = next;
            count++;
        }
        check(count == expectedDays, "All dates of normal/leap year visited");
    }

    private static void checkDstDays() {
        check(local(2026, 3, 30, 0, 0) - local(2026, 3, 29, 0, 0) == 23L * 3_600_000L,
                "Spring-forward date is 23 hours under CET/CEST rules");
        check(local(2026, 10, 26, 0, 0) - local(2026, 10, 25, 0, 0) == 25L * 3_600_000L,
                "Fall-back date is 25 hours under CET/CEST rules");
        for (int[] r : new int[][]{{2026, 3, 29}, {2026, 10, 25}}) {
            long dayStart = local(r[0], r[1], r[2], 0, 0);
            SunSchedule.State midnight = SunSchedule.at(dayStart);
            SunSchedule.State beforeJump = SunSchedule.at(dayStart + 60L * 60_000L);
            SunSchedule.State afterJump = SunSchedule.at(dayStart + 4L * 60L * 60_000L);
            check(!beforeJump.isDaytime && !afterJump.isDaytime,
                    "DST clock jump itself does not change night brightness");
            check(midnight.nextChangeMillis == beforeJump.nextChangeMillis
                            && midnight.nextChangeMillis == afterJump.nextChangeMillis,
                    "DST offset is taken at event time, not at midnight or current time");
        }
    }

    private static void checkDefaultTimeZoneIndependence() {
        TimeZone original = TimeZone.getDefault();
        try {
            long instant = local(2026, 6, 21, 0, 30);
            SunSchedule.State expected = SunSchedule.at(instant);
            for (String id : new String[]{"GMT-10:00", "GMT+09:00", "UTC"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(id));
                SunSchedule.State actual = SunSchedule.at(instant);
                check(actual.sunriseMillis == expected.sunriseMillis
                                && actual.sunsetMillis == expected.sunsetMillis
                                && actual.nextChangeMillis == expected.nextChangeMillis
                                && actual.isDaytime == expected.isDaytime,
                        "Phone timezone cannot move CET/CEST reference events: " + id);
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    private static void checkCalendarRollovers() {
        long leapNoon = local(2024, 2, 29, 12, 0);
        SunSchedule.State leapDay = SunSchedule.at(leapNoon);
        SunSchedule.State march = SunSchedule.at(local(2024, 3, 1, 0, 0));
        check(SunSchedule.at(leapDay.sunsetMillis).nextChangeMillis == march.sunriseMillis,
                "Leap-day sunset schedules March 1 sunrise");
        SunSchedule.State yearEnd = SunSchedule.at(local(2026, 12, 31, 23, 59));
        SunSchedule.State newYear = SunSchedule.at(local(2027, 1, 1, 0, 0));
        check(yearEnd.nextChangeMillis == newYear.sunriseMillis,
                "December 31 schedules the new year's sunrise without an annual table");
        SunSchedule.State summer2032 = SunSchedule.at(local(2032, 6, 21, 12, 0));
        check(summer2032.isDaytime && summer2032.sunriseMillis > leapNoon,
                "New years use calculated events, without a hard-coded current year");
    }
}
