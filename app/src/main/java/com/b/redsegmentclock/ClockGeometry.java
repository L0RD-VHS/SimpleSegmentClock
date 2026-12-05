package com.b.redsegmentclock;

/** Device-independent clock geometry and formatting. No Android dependencies. */
public final class ClockGeometry {
    public static final float MIN_SCALE = 0.35f;
    public static final float MAX_SCALE = 1.0f;
    public static final float DIGIT_WIDTH = 100f;
    public static final float DIGIT_HEIGHT = 184f;
    public static final float DIGIT_GAP = 14f;
    public static final float COLON_WIDTH = 32f;
    public static final float COLON_DOT_SIZE = 12f;
    public static final float COLON_TOP_CENTER = 59f;
    public static final float COLON_BOTTOM_CENTER = 125f;
    public static final float AM_PM_WIDTH = 68f;
    public static final float AM_PM_TEXT_SIZE = 26f;
    public static final float AM_PM_BASELINE = 180f;

    // Bit order: a (top), b, c, d, e, f, g (middle), clockwise.
    private static final int[] MASKS = {
            0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f
    };

    // Beveled, separated polygons; x/y coordinate pairs in a 100 x 184 box.
    private static final float[][] SEGMENTS = {
            {17, 0, 83, 0, 93, 10, 83, 20, 17, 20, 7, 10},
            {100, 17, 100, 75, 90, 85, 80, 75, 80, 27, 90, 17},
            {100, 99, 100, 157, 90, 167, 80, 157, 80, 109, 90, 99},
            {17, 164, 83, 164, 93, 174, 83, 184, 17, 184, 7, 174},
            {0, 99, 10, 99, 20, 109, 20, 157, 10, 167, 0, 157},
            {0, 17, 10, 17, 20, 27, 20, 75, 10, 85, 0, 75},
            {17, 82, 83, 82, 93, 92, 83, 102, 17, 102, 7, 92}
    };

    private ClockGeometry() { }

    public static int maskForDigit(int digit) {
        if (digit < 0 || digit > 9) {
            throw new IllegalArgumentException("Digit must be between 0 and 9");
        }
        return MASKS[digit];
    }

    /** Returns a defensive copy for renderers and geometry verification. */
    public static float[] segmentCoordinates(int segment) {
        if (segment < 0 || segment >= SEGMENTS.length) {
            throw new IllegalArgumentException("Segment must be between 0 and 6");
        }
        return SEGMENTS[segment].clone();
    }

    public static float clampScale(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return MAX_SCALE;
        }
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, value));
    }

    public static int hourForDisplay(int hour24, boolean use24Hour) {
        checkRange(hour24, 23, "Hour");
        if (use24Hour) {
            return hour24;
        }
        int hour = hour24 % 12;
        return hour == 0 ? 12 : hour;
    }

    /** Fixed-width ASCII digits, with no AM/PM suffix; the renderer reserves it separately. */
    public static String formatTime(int hour24, int minute, int second,
                                    boolean use24Hour, boolean showSeconds) {
        int hour = hourForDisplay(hour24, use24Hour);
        checkRange(minute, 59, "Minute");
        checkRange(second, 59, "Second");
        char[] text = showSeconds ? new char[8] : new char[5];
        text[0] = (char) ('0' + hour / 10);
        text[1] = (char) ('0' + hour % 10);
        text[2] = ':';
        text[3] = (char) ('0' + minute / 10);
        text[4] = (char) ('0' + minute % 10);
        if (showSeconds) {
            text[5] = ':';
            text[6] = (char) ('0' + second / 10);
            text[7] = (char) ('0' + second % 10);
        }
        return new String(text);
    }

    public static String periodForHour(int hour24) {
        checkRange(hour24, 23, "Hour");
        return hour24 < 12 ? "AM" : "PM";
    }

    public static float glyphAdvance(char glyph) {
        return (glyph == ':' ? COLON_WIDTH : DIGIT_WIDTH) + DIGIT_GAP;
    }

    public static float timeWidth(boolean showSeconds) {
        int digits = showSeconds ? 6 : 4;
        int colons = showSeconds ? 2 : 1;
        return digits * (DIGIT_WIDTH + DIGIT_GAP)
                + colons * (COLON_WIDTH + DIGIT_GAP) - DIGIT_GAP;
    }

    public static float contentWidth(boolean showSeconds, boolean use24Hour) {
        return timeWidth(showSeconds) + (use24Hour ? 0f : AM_PM_WIDTH);
    }

    /** Fits the entire clock within the available area before applying the user's zoom. */
    public static float fitScale(float width, float height, float padding,
                                 float reservedBottom, boolean showSeconds,
                                 boolean use24Hour, float userScale) {
        float availableWidth = Math.max(0f, width - 2f * Math.max(0f, padding));
        float availableHeight = Math.max(0f, height - 2f * Math.max(0f, padding)
                - Math.max(0f, reservedBottom));
        return Math.min(availableWidth / contentWidth(showSeconds, use24Hour),
                availableHeight / DIGIT_HEIGHT) * clampScale(userScale);
    }

    /** Next wall-clock second boundary, including after a system clock change. */
    public static long millisUntilNextSecond(long nowMillis) {
        long remainder = nowMillis % 1000L;
        return 1000L - (remainder < 0L ? remainder + 1000L : remainder);
    }

    /** Next wall-clock minute boundary; the HH:MM app only needs one tick per minute. */
    public static long millisUntilNextMinute(long nowMillis) {
        long remainder = nowMillis % 60000L;
        return 60000L - (remainder < 0L ? remainder + 60000L : remainder);
    }

    private static void checkRange(int value, int max, String name) {
        if (value < 0 || value > max) {
            throw new IllegalArgumentException(name + " is outside its valid range");
        }
    }
}
