package android.content.res;

/** Minimal Android ColorStateList shim. */
public class ColorStateList {
    private final int defaultColor;

    public ColorStateList() {
        this.defaultColor = 0xFF000000;
    }

    public ColorStateList(int[][] states, int[] colors) {
        this.defaultColor = (colors != null && colors.length > 0) ? colors[0] : 0xFF000000;
    }

    public static ColorStateList valueOf(int color) {
        return new ColorStateList(new int[0][0], new int[]{color});
    }

    public int getDefaultColor() {
        return defaultColor;
    }
}
