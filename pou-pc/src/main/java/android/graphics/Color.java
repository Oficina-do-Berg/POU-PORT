package android.graphics;

import java.util.Locale;
import java.util.Map;

/**
 * ARGB color constants and HSV/hex conversions compatible with {@code android.graphics.Color}.
 */
public class Color {
    public static final int BLACK = 0xFF000000;
    public static final int DKGRAY = 0xFF444444;
    public static final int GRAY = 0xFF888888;
    public static final int LTGRAY = 0xFFCCCCCC;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int RED = 0xFFFF0000;
    public static final int GREEN = 0xFF00FF00;
    public static final int BLUE = 0xFF0000FF;
    public static final int YELLOW = 0xFFFFFF00;
    public static final int CYAN = 0xFF00FFFF;
    public static final int MAGENTA = 0xFFFF00FF;
    public static final int TRANSPARENT = 0;

    private static final Map<String, Integer> NAMED_COLORS = Map.ofEntries(
            Map.entry("black", BLACK),
            Map.entry("darkgray", DKGRAY),
            Map.entry("gray", GRAY),
            Map.entry("lightgray", LTGRAY),
            Map.entry("white", WHITE),
            Map.entry("red", RED),
            Map.entry("green", GREEN),
            Map.entry("blue", BLUE),
            Map.entry("yellow", YELLOW),
            Map.entry("cyan", CYAN),
            Map.entry("magenta", MAGENTA),
            Map.entry("aqua", CYAN),
            Map.entry("fuchsia", MAGENTA),
            Map.entry("darkgrey", DKGRAY),
            Map.entry("grey", GRAY),
            Map.entry("lightgrey", LTGRAY),
            Map.entry("lime", GREEN),
            Map.entry("maroon", 0xFF800000),
            Map.entry("navy", 0xFF000080),
            Map.entry("olive", 0xFF808000),
            Map.entry("purple", 0xFF800080),
            Map.entry("silver", LTGRAY),
            Map.entry("teal", 0xFF008080)
    );

    public static int alpha(int color) {
        return color >>> 24;
    }

    public static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static int rgb(int red, int green, int blue) {
        return 0xFF000000 | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    public static int argb(int alpha, int red, int green, int blue) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    public static int parseColor(String colorString) {
        if (colorString == null || colorString.isEmpty()) {
            throw new IllegalArgumentException("Unknown color");
        }
        if (colorString.charAt(0) == '#') {
            long color = Long.parseLong(colorString.substring(1), 16);
            if (colorString.length() == 7) {
                color |= 0x00000000FF000000L;
            } else if (colorString.length() != 9) {
                throw new IllegalArgumentException("Unknown color: " + colorString);
            }
            return (int) color;
        }
        Integer named = NAMED_COLORS.get(colorString.toLowerCase(Locale.ROOT));
        if (named != null) {
            return named;
        }
        throw new IllegalArgumentException("Unknown color: " + colorString);
    }

    public static void RGBToHSV(int red, int green, int blue, float[] hsv) {
        if (hsv.length < 3) {
            throw new RuntimeException("3 components required for hsv");
        }
        float r = red / 255.0f;
        float g = green / 255.0f;
        float b = blue / 255.0f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;

        float h;
        if (delta == 0.0f) {
            h = 0.0f;
        } else if (max == r) {
            h = 60.0f * (((g - b) / delta) % 6.0f);
        } else if (max == g) {
            h = 60.0f * (((b - r) / delta) + 2.0f);
        } else {
            h = 60.0f * (((r - g) / delta) + 4.0f);
        }
        if (h < 0.0f) {
            h += 360.0f;
        }
        float s = (max == 0.0f) ? 0.0f : (delta / max);
        hsv[0] = h;
        hsv[1] = s;
        hsv[2] = max;
    }

    public static void colorToHSV(int color, float[] hsv) {
        RGBToHSV((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, hsv);
    }

    public static int HSVToColor(float[] hsv) {
        return HSVToColor(0xFF, hsv);
    }

    public static int HSVToColor(int alpha, float[] hsv) {
        if (hsv.length < 3) {
            throw new RuntimeException("3 components required for hsv");
        }
        float h = hsv[0] % 360.0f;
        if (h < 0.0f) h += 360.0f;
        float s = Math.max(0.0f, Math.min(1.0f, hsv[1]));
        float v = Math.max(0.0f, Math.min(1.0f, hsv[2]));

        float c = v * s;
        float x = c * (1.0f - Math.abs((h / 60.0f) % 2.0f - 1.0f));
        float m = v - c;

        float r, g, b;
        if (h < 60.0f) {
            r = c; g = x; b = 0;
        } else if (h < 120.0f) {
            r = x; g = c; b = 0;
        } else if (h < 180.0f) {
            r = 0; g = c; b = x;
        } else if (h < 240.0f) {
            r = 0; g = x; b = c;
        } else if (h < 300.0f) {
            r = x; g = 0; b = c;
        } else {
            r = c; g = 0; b = x;
        }
        return argb(alpha, Math.round((r + m) * 255.0f), Math.round((g + m) * 255.0f), Math.round((b + m) * 255.0f));
    }
}
