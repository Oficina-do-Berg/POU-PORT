package android.graphics;

/**
 * RGB multiply + add color filter compatible with {@code android.graphics.LightingColorFilter}.
 */
public class LightingColorFilter extends ColorFilter {
    private final int colorMultiply;
    private final int colorAdd;

    public LightingColorFilter(int mul, int add) {
        this.colorMultiply = mul;
        this.colorAdd = add;
    }

    public int getColorMultiply() {
        return colorMultiply;
    }

    public int getColorAdd() {
        return colorAdd;
    }

    @Override
    public int filterColor(int argb) {
        int a = argb & 0xFF000000;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        int mr = (colorMultiply >> 16) & 0xFF;
        int mg = (colorMultiply >> 8) & 0xFF;
        int mb = colorMultiply & 0xFF;

        int ar = (colorAdd >> 16) & 0xFF;
        int ag = (colorAdd >> 8) & 0xFF;
        int ab = colorAdd & 0xFF;

        int rr = clamp255((r * mr) / 255 + ar);
        int gg = clamp255((g * mg) / 255 + ag);
        int bb = clamp255((b * mb) / 255 + ab);
        return a | (rr << 16) | (gg << 8) | bb;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LightingColorFilter that)) return false;
        return colorMultiply == that.colorMultiply && colorAdd == that.colorAdd;
    }

    @Override
    public int hashCode() {
        return 31 * colorMultiply + colorAdd;
    }
}
