package android.graphics;

import java.util.Arrays;

/**
 * 4x5 {@link ColorMatrix} color filter matching Android's unpremultiplied [0..255] RGBA math.
 */
public class ColorMatrixColorFilter extends ColorFilter {
    private final float[] m = new float[20];
    private final int cachedHash;

    public ColorMatrixColorFilter(ColorMatrix matrix) {
        System.arraycopy(matrix.getArray(), 0, m, 0, 20);
        this.cachedHash = Arrays.hashCode(m);
    }

    public ColorMatrixColorFilter(float[] array) {
        if (array.length < 20) {
            throw new ArrayIndexOutOfBoundsException("ColorMatrixColorFilter requires 20 floats");
        }
        System.arraycopy(array, 0, m, 0, 20);
        this.cachedHash = Arrays.hashCode(m);
    }

    public void getColorMatrix(ColorMatrix colorMatrix) {
        colorMatrix.set(m);
    }

    @Override
    public int filterColor(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        float[] mat = this.m;
        int rr = clamp255(Math.round(mat[0] * r + mat[1] * g + mat[2] * b + mat[3] * a + mat[4]));
        int gg = clamp255(Math.round(mat[5] * r + mat[6] * g + mat[7] * b + mat[8] * a + mat[9]));
        int bb = clamp255(Math.round(mat[10] * r + mat[11] * g + mat[12] * b + mat[13] * a + mat[14]));
        int aa = clamp255(Math.round(mat[15] * r + mat[16] * g + mat[17] * b + mat[18] * a + mat[19]));
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    @Override
    public void filterPixels(int[] src, int[] dst, int length) {
        float m0 = m[0],  m1 = m[1],  m2 = m[2],  m3 = m[3],  m4 = m[4];
        float m5 = m[5],  m6 = m[6],  m7 = m[7],  m8 = m[8],  m9 = m[9];
        float m10 = m[10], m11 = m[11], m12 = m[12], m13 = m[13], m14 = m[14];
        float m15 = m[15], m16 = m[16], m17 = m[17], m18 = m[18], m19 = m[19];
        boolean simpleAlpha = (m15 == 0f && m16 == 0f && m17 == 0f && m18 == 1f && m19 == 0f);
        boolean noAlphaMix = (m3 == 0f && m8 == 0f && m13 == 0f);

        for (int i = 0; i < length; i++) {
            int argb = src[i];
            int a = argb >>> 24;
            if (a == 0 && simpleAlpha) {
                dst[i] = 0;
                continue;
            }
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;

            float rf = m0 * r + m1 * g + m2 * b + m4;
            float gf = m5 * r + m6 * g + m7 * b + m9;
            float bf = m10 * r + m11 * g + m12 * b + m14;
            if (!noAlphaMix) {
                rf += m3 * a;
                gf += m8 * a;
                bf += m13 * a;
            }
            int rr = clamp255(Math.round(rf));
            int gg = clamp255(Math.round(gf));
            int bb = clamp255(Math.round(bf));
            int aa = simpleAlpha ? a : clamp255(Math.round(m15 * r + m16 * g + m17 * b + m18 * a + m19));
            dst[i] = (aa << 24) | (rr << 16) | (gg << 8) | bb;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ColorMatrixColorFilter other)) return false;
        return this.cachedHash == other.cachedHash && Arrays.equals(this.m, other.m);
    }

    @Override
    public int hashCode() {
        return cachedHash;
    }
}
