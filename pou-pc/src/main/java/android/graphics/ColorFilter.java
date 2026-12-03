package android.graphics;

/**
 * Base class for color filters applied by {@link Paint#setColorFilter(ColorFilter)}.
 */
public abstract class ColorFilter {
    protected ColorFilter() {}

    /** Filter a single packed ARGB pixel in unpremultiplied [0..255] space. */
    public abstract int filterColor(int argb);

    /** Transform an entire packed ARGB pixel buffer from {@code src} into {@code dst}. */
    public void filterPixels(int[] src, int[] dst, int length) {
        for (int i = 0; i < length; i++) {
            dst[i] = filterColor(src[i]);
        }
    }

    static int clamp255(int v) {
        return v < 0 ? 0 : (Math.min(v, 255));
    }
}
