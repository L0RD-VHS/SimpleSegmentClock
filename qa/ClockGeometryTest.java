import com.b.redsegmentclock.ClockGeometry;

/** Standalone regression checks; no Android runtime or third-party test dependencies. */
public final class ClockGeometryTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.0002f,
                message + ": " + actual + " != " + expected);
    }

    private static String pair(int value) {
        return "" + (char) ('0' + value / 10) + (char) ('0' + value % 10);
    }

    public static void main(String[] args) {
        int[] expectedMasks = {0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f};
        for (int digit = 0; digit < 10; digit++) {
            check(ClockGeometry.maskForDigit(digit) == expectedMasks[digit], "Incorrect digit " + digit);
        }
        for (int segment = 0; segment < 7; segment++) {
            float[] points = ClockGeometry.segmentCoordinates(segment);
            check(points.length >= 6 && points.length % 2 == 0, "Polygon needs x/y pairs");
            for (int i = 0; i < points.length; i += 2) {
                check(points[i] >= 0 && points[i] <= ClockGeometry.DIGIT_WIDTH, "Segment x bounds");
                check(points[i + 1] >= 0 && points[i + 1] <= ClockGeometry.DIGIT_HEIGHT, "Segment y bounds");
            }
            float first = points[0];
            points[0] = -123;
            near(ClockGeometry.segmentCoordinates(segment)[0], first, "Defensive geometry copy");
        }

        // Every second of the day maps to HH:MM; seconds never enter the displayed text.
        for (int hour = 0; hour < 24; hour++) {
            check(ClockGeometry.hourForDisplay(hour, true) == hour, "24-hour conversion");
            for (int minute = 0; minute < 60; minute++) {
                String hm24 = pair(hour) + ":" + pair(minute);
                for (int second = 0; second < 60; second++) {
                    check(ClockGeometry.formatTime(hour, minute, second, true, false)
                            .equals(hm24), "Fixed HH:MM; no seconds");
                }
            }
        }

        for (boolean seconds : new boolean[]{false}) {
            String text = ClockGeometry.formatTime(23, 59, 59, true, seconds);
            float width = 0;
            for (int i = 0; i < text.length(); i++) width += ClockGeometry.glyphAdvance(text.charAt(i));
            near(width - ClockGeometry.DIGIT_GAP, ClockGeometry.timeWidth(seconds), "Glyph layout width");
            for (boolean hour24 : new boolean[]{true}) {
                // Lenovo's exact landscape resolution, plus common insets/densities and smaller displays.
                for (float viewportWidth : new float[]{640, 1184, 1280}) {
                    for (float viewportHeight : new float[]{360, 672, 720}) {
                        for (float padding : new float[]{12, 24, 32, 48}) {
                            for (float reservedBottom : new float[]{0, 160, 240}) {
                                float fit = ClockGeometry.fitScale(viewportWidth, viewportHeight,
                                        padding, reservedBottom, seconds, hour24, 1f);
                                for (float zoom : new float[]{0.35f, 0.5f, 0.75f, 1f}) {
                                    float scale = ClockGeometry.fitScale(viewportWidth, viewportHeight,
                                            padding, reservedBottom, seconds, hour24, zoom);
                                    near(scale, fit * zoom, "Uniform scaling");
                                    check(scale >= 0, "Nonnegative fit scale");
                                    check(ClockGeometry.contentWidth(seconds, hour24) * scale
                                            <= viewportWidth - padding * 2 + 0.001f, "No horizontal clipping");
                                    check(ClockGeometry.DIGIT_HEIGHT * scale
                                            <= viewportHeight - padding * 2 - reservedBottom + 0.001f,
                                            "No vertical clipping");
                                }
                            }
                        }
                    }
                }
            }
        }
        near(ClockGeometry.clampScale(-1), 0.35f, "Minimum scale");
        near(ClockGeometry.clampScale(5), 1f, "Maximum scale");
        near(ClockGeometry.clampScale(Float.NaN), 1f, "Invalid stored scale");
        near(ClockGeometry.clampScale(Float.POSITIVE_INFINITY), 1f, "Infinite stored scale");
        near(ClockGeometry.fitScale(0, 720, 24, 0, false, true, 1), 0, "Empty view");
        for (long now = -61001; now < 121000; now += 137) {
            long delay = ClockGeometry.millisUntilNextMinute(now);
            check(delay >= 1 && delay <= 60000, "Ticker delay within one minute");
            check((now + delay) % 60000 == 0, "Ticker aligned to wall-clock minute");
        }
        check(ClockGeometry.millisUntilNextMinute(0) == 60000, "Exact minute boundary");
        check(ClockGeometry.millisUntilNextMinute(59999) == 1, "Next minute");
        check(ClockGeometry.millisUntilNextMinute(-1) == 1, "Negative epoch boundary");
        System.out.println("PASS: " + checks + " checks; fixed HH:MM across all 86,400 daily seconds, masks, four-digit layout, scale bounds and minute ticker alignment.");
    }
}
