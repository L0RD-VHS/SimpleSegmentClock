package com.b.redsegmentclock;

import java.util.Locale;

/** Stable color identities and exact RGB parsing, without Android dependencies. */
public final class ClockPalette {
    public static final int DEFAULT_RED = 0xffff0000;
    public static final int NIXIE_ORANGE = 0xffff8a3d;
    public static final String NIXIE_ORANGE_ID = "nixie_orange";
    public static final int CUSTOM_INDEX = 9;
    public static final String CUSTOM_ID = "custom";

    private static final String[] IDS = {
            "red", "orange_red", "pure_green", "yellow_green",
            "amber", "yellow", "blue", "white", NIXIE_ORANGE_ID, CUSTOM_ID
    };
    private static final String[] LABELS = {
            "Red", "Orange-Red", "Pure Green", "Yellow-Green",
            "Amber", "Yellow", "Blue", "White", "Nixie Orange", "Custom RGB"
    };
    private static final int[] COLORS = {
            DEFAULT_RED, 0xffff4500, 0xff00ff00, 0xff9acd32,
            0xffffbf00, 0xffffff00, 0xff0000ff, 0xffffffff, NIXIE_ORANGE
    };

    private ClockPalette() { }

    public static int count() {
        return IDS.length;
    }

    public static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    public static String idAt(int index) {
        return IDS[validIndex(index)];
    }

    public static String labelAt(int index) {
        return LABELS[validIndex(index)];
    }

    public static int colorAt(int index, int customColor) {
        int safeIndex = validIndex(index);
        return safeIndex == CUSTOM_INDEX ? opaque(customColor) : COLORS[safeIndex];
    }

    public static int opaque(int color) {
        return color | 0xff000000;
    }

    /** Accept exactly six RGB hexadecimal digits, with one optional leading #. */
    public static Integer parseHex(String text) {
        if (text == null) {
            return null;
        }
        String value = text.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        if (value.length() != 6) {
            return null;
        }
        int rgb = 0;
        for (int i = 0; i < value.length(); i++) {
            int digit = Character.digit(value.charAt(i), 16);
            if (digit < 0) {
                return null;
            }
            rgb = (rgb << 4) | digit;
        }
        return 0xff000000 | rgb;
    }

    public static String hex(int color) {
        return String.format(Locale.US, "#%06X", color & 0xffffff);
    }

    private static int validIndex(int index) {
        return index >= 0 && index < IDS.length ? index : 0;
    }
}
