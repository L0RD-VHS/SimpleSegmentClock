import com.b.redsegmentclock.ClockPalette;

/** Palette contracts, invalid input handling, and RGB round trips. */
public final class ClockPaletteTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String[] ids = {"red", "orange_red", "pure_green", "yellow_green", "amber",
                "yellow", "blue", "white", "nixie_orange", "custom"};
        String[] labels = {"Red", "Orange-Red", "Pure Green", "Yellow-Green", "Amber",
                "Yellow", "Blue", "White", "Nixie Orange", "Custom RGB"};
        int[] expected = {0xffff0000, 0xffff4500, 0xff00ff00, 0xff9acd32, 0xffffbf00,
                0xffffff00, 0xff0000ff, 0xffffffff, 0xffff8a3d};
        check(ClockPalette.count() == 10, "Nine presets and one Custom RGB option");
        for (int i = 0; i < ids.length; i++) {
            check(ClockPalette.idAt(i).equals(ids[i]), "Stable preference identity");
            check(ClockPalette.labelAt(i).equals(labels[i]), "User-facing color name");
            check(ClockPalette.indexOf(ids[i]) == i, "Saved identity lookup");
            if (i < expected.length) {
                check(ClockPalette.colorAt(i, 0xff123456) == expected[i], "Exact preset RGB");
            }
        }
        check(ClockPalette.indexOf(null) == 0, "v1.0 migration with no saved color");
        check(ClockPalette.indexOf("missing") == 0, "Unknown saved preset fallback");
        check(ClockPalette.idAt(-1).equals("red"), "Invalid negative index fallback");
        check(ClockPalette.idAt(99).equals("red"), "Invalid positive index fallback");
        for (String bad : new String[]{null, "", "#", "12345", "#12345", "#1234567",
                "12345678", "##123456", "GG0000", "-00000", "12 456", "0x1234"}) {
            check(ClockPalette.parseHex(bad) == null, "Reject incomplete or invalid RGB input");
        }
        check(ClockPalette.parseHex("#000000") == 0xff000000, "Custom black is opaque");
        check(ClockPalette.parseHex("FFFFFF") == 0xffffffff, "Hash is optional");
        check(ClockPalette.parseHex("  #aBcDeF ") == 0xffabcdef, "Case and edge whitespace");
        for (int red : new int[]{0, 1, 127, 254, 255}) {
            for (int green : new int[]{0, 1, 127, 254, 255}) {
                for (int blue : new int[]{0, 1, 127, 254, 255}) {
                    int rgb = red << 16 | green << 8 | blue;
                    int opaque = 0xff000000 | rgb;
                    String hex = ClockPalette.hex(rgb);
                    check(hex.length() == 7 && hex.charAt(0) == '#', "Canonical RGB label");
                    check(ClockPalette.parseHex(hex) == opaque, "Lossless RGB hex round trip");
                    check(ClockPalette.colorAt(ClockPalette.CUSTOM_INDEX, rgb) == opaque,
                            "Custom RGB preserves all channels and forces visible alpha");
                    check(ClockPalette.opaque(rgb) == opaque, "Opaque display color");
                }
            }
        }
        System.out.println("PASS: " + checks + " palette checks; all presets, migration fallback, invalid hex, RGB boundary values and round trips.");
    }
}
