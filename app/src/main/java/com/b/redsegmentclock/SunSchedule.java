package com.b.redsegmentclock;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Approximate seasonal sunrise/sunset on an illustrative Central European grid point.
 *
 * The solar position and two-pass event calculation use the NOAA/Meeus equations:
 * https://gml.noaa.gov/grad/solcalc/calcdetails.html
 * https://gml.noaa.gov/grad/solcalc/main.js
 * The 90.833 degree zenith includes conventional refraction and the solar disc.
 * This is a flat-horizon astronomical estimate, not a weather/light-sensor reading.
 *
 * Events are UTC instants. CET (CEST in summer) selects the calendar date, so the
 * phone's display timezone does not move the schedule. Calendar date arithmetic
 * handles leap years, year boundaries and daylight-saving changes.
 * No internet, location permission, annual data file or java.time is required.
 */
public final class SunSchedule {
    public static final String TIME_ZONE_ID = "CET";
    // A round model latitude and the CET standard meridian, not a device location.
    public static final double LATITUDE = 50.0;
    public static final double LONGITUDE = 15.0;
    public static final float DAY_BRIGHTNESS = 0.70f;
    public static final float NIGHT_BRIGHTNESS = 0.0f;

    private static final TimeZone CENTRAL_EUROPE = TimeZone.getTimeZone(TIME_ZONE_ID);
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long DAY_MILLIS = 86_400_000L;
    private static final double MINUTE_MILLIS = 60_000.0;
    private static final double LATITUDE_RADIANS = Math.toRadians(LATITUDE);
    private static final double COS_ZENITH = Math.cos(Math.toRadians(90.833));

    // Only today and tomorrow are needed. Do not accumulate one entry per day.
    private static Day newestDay;
    private static Day previousDay;

    private SunSchedule() { }

    /** Immutable current-day events and the next strictly future brightness change. */
    public static final class State {
        public final long sunriseMillis;
        public final long sunsetMillis;
        public final long nextChangeMillis;
        public final boolean isDaytime;

        private State(Day day, long nextChangeMillis, boolean isDaytime) {
            this.sunriseMillis = day.sunriseMillis;
            this.sunsetMillis = day.sunsetMillis;
            this.nextChangeMillis = nextChangeMillis;
            this.isDaytime = isDaytime;
        }
    }

    /**
     * Sunrise is the first daytime instant; sunset is the first nighttime instant.
     * Call again after a wall-clock change rather than reusing an old State.
     */
    public static synchronized State at(long nowMillis) {
        Calendar localDate = new GregorianCalendar(CENTRAL_EUROPE, Locale.ROOT);
        localDate.setTimeInMillis(nowMillis);
        Day today = forDate(localDate);
        boolean isDaytime = nowMillis >= today.sunriseMillis
                && nowMillis < today.sunsetMillis;
        long nextChange;
        if (nowMillis < today.sunriseMillis) {
            nextChange = today.sunriseMillis;
        } else if (isDaytime) {
            nextChange = today.sunsetMillis;
        } else {
            // A local calendar day can be 23 or 25 hours. Do not add 24 hours.
            localDate.add(Calendar.DAY_OF_MONTH, 1);
            nextChange = forDate(localDate).sunriseMillis;
        }
        return new State(today, nextChange, isDaytime);
    }

    private static Day forDate(Calendar localDate) {
        Calendar utcDate = new GregorianCalendar(UTC, Locale.ROOT);
        utcDate.clear();
        utcDate.set(localDate.get(Calendar.YEAR), localDate.get(Calendar.MONTH),
                localDate.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        long utcMidnight = utcDate.getTimeInMillis();
        if (newestDay != null && newestDay.utcMidnightMillis == utcMidnight) {
            return newestDay;
        }
        if (previousDay != null && previousDay.utcMidnightMillis == utcMidnight) {
            return previousDay;
        }
        double julianDay = utcMidnight / (double) DAY_MILLIS + 2440587.5;
        Day result = new Day(utcMidnight,
                eventMillis(utcMidnight, julianDay, true),
                eventMillis(utcMidnight, julianDay, false));
        previousDay = newestDay;
        newestDay = result;
        return result;
    }

    private static long eventMillis(long utcMidnight, double julianDay, boolean sunrise) {
        // Refine solar declination/equation of time at the estimated event instant.
        double minutes = eventUtcMinutes(julianDay, sunrise);
        minutes = eventUtcMinutes(julianDay + minutes / 1440.0, sunrise);
        return utcMidnight + Math.round(minutes * MINUTE_MILLIS);
    }

    private static double eventUtcMinutes(double julianDay, boolean sunrise) {
        double t = (julianDay - 2451545.0) / 36525.0;
        double meanLongitude = Math.toRadians(normalizeDegrees(
                280.46646 + t * (36000.76983 + t * 0.0003032)));
        double meanAnomaly = Math.toRadians(
                357.52911 + t * (35999.05029 - t * 0.0001537));
        double eccentricity = 0.016708634 - t * (0.000042037 + t * 0.0000001267);
        double center = Math.sin(meanAnomaly) * (1.914602 - t * (0.004817 + t * 0.000014))
                + Math.sin(2.0 * meanAnomaly) * (0.019993 - t * 0.000101)
                + Math.sin(3.0 * meanAnomaly) * 0.000289;
        double omega = Math.toRadians(125.04 - 1934.136 * t);
        double apparentLongitude = meanLongitude
                + Math.toRadians(center - 0.00569 - 0.00478 * Math.sin(omega));
        double seconds = 21.448 - t * (46.8150 + t * (0.00059 - t * 0.001813));
        double obliquity = Math.toRadians(23.0 + (26.0 + seconds / 60.0) / 60.0
                + 0.00256 * Math.cos(omega));
        double declination = Math.asin(Math.sin(obliquity) * Math.sin(apparentLongitude));
        double y = Math.tan(obliquity / 2.0);
        y *= y;
        double equationOfTime = 4.0 * Math.toDegrees(
                y * Math.sin(2.0 * meanLongitude)
                - 2.0 * eccentricity * Math.sin(meanAnomaly)
                + 4.0 * eccentricity * y * Math.sin(meanAnomaly)
                    * Math.cos(2.0 * meanLongitude)
                - 0.5 * y * y * Math.sin(4.0 * meanLongitude)
                - 1.25 * eccentricity * eccentricity * Math.sin(2.0 * meanAnomaly));
        double hourAngle = Math.toDegrees(Math.acos(
                COS_ZENITH / (Math.cos(LATITUDE_RADIANS) * Math.cos(declination))
                - Math.tan(LATITUDE_RADIANS) * Math.tan(declination)));
        if (!sunrise) hourAngle = -hourAngle;
        return 720.0 - 4.0 * (LONGITUDE + hourAngle) - equationOfTime;
    }

    private static double normalizeDegrees(double degrees) {
        double result = degrees % 360.0;
        return result < 0.0 ? result + 360.0 : result;
    }

    private static final class Day {
        final long utcMidnightMillis;
        final long sunriseMillis;
        final long sunsetMillis;

        Day(long utcMidnightMillis, long sunriseMillis, long sunsetMillis) {
            this.utcMidnightMillis = utcMidnightMillis;
            this.sunriseMillis = sunriseMillis;
            this.sunsetMillis = sunsetMillis;
        }
    }
}
