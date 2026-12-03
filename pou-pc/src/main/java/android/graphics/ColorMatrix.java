package android.graphics;

import java.util.Arrays;

/**
 * 4x5 RGBA color transformation matrix compatible with {@code android.graphics.ColorMatrix}.
 */
public class ColorMatrix {
    private final float[] mArray = new float[20];

    public ColorMatrix() {
        reset();
    }

    public ColorMatrix(float[] src) {
        System.arraycopy(src, 0, mArray, 0, 20);
    }

    public ColorMatrix(ColorMatrix src) {
        System.arraycopy(src.mArray, 0, mArray, 0, 20);
    }

    public final float[] getArray() {
        return mArray;
    }

    public void reset() {
        Arrays.fill(mArray, 0.0f);
        mArray[0] = mArray[6] = mArray[12] = mArray[18] = 1.0f;
    }

    public void set(ColorMatrix src) {
        System.arraycopy(src.mArray, 0, mArray, 0, 20);
    }

    public void set(float[] src) {
        System.arraycopy(src, 0, mArray, 0, 20);
    }

    public void setScale(float rScale, float gScale, float bScale, float aScale) {
        Arrays.fill(mArray, 0.0f);
        mArray[0] = rScale;
        mArray[6] = gScale;
        mArray[12] = bScale;
        mArray[18] = aScale;
    }

    public void setRotate(int axis, float degrees) {
        reset();
        double radians = degrees * Math.PI / 180.0;
        float cosine = (float) Math.cos(radians);
        float sine = (float) Math.sin(radians);
        switch (axis) {
            case 0 -> { // Red axis
                mArray[6] = mArray[12] = cosine;
                mArray[7] = sine;
                mArray[11] = -sine;
            }
            case 1 -> { // Green axis
                mArray[0] = mArray[12] = cosine;
                mArray[2] = -sine;
                mArray[10] = sine;
            }
            case 2 -> { // Blue axis
                mArray[0] = mArray[6] = cosine;
                mArray[1] = sine;
                mArray[5] = -sine;
            }
            default -> throw new RuntimeException("Invalid color matrix rotation axis: " + axis);
        }
    }

    public void setConcat(ColorMatrix matA, ColorMatrix matB) {
        float[] tmp = (matA == this || matB == this) ? new float[20] : mArray;
        float[] a = matA.mArray;
        float[] b = matB.mArray;
        int index = 0;
        for (int j = 0; j < 20; j += 5) {
            for (int i = 0; i < 4; i++) {
                tmp[index++] = a[j] * b[i] + a[j + 1] * b[i + 5]
                        + a[j + 2] * b[i + 10] + a[j + 3] * b[i + 15];
            }
            tmp[index++] = a[j] * b[4] + a[j + 1] * b[9]
                    + a[j + 2] * b[14] + a[j + 3] * b[19] + a[j + 4];
        }
        if (tmp != mArray) {
            System.arraycopy(tmp, 0, mArray, 0, 20);
        }
    }

    public void preConcat(ColorMatrix prematrix) {
        setConcat(this, prematrix);
    }

    public void postConcat(ColorMatrix postmatrix) {
        setConcat(postmatrix, this);
    }

    public void setSaturation(float sat) {
        reset();
        float invSat = 1.0f - sat;
        float r = 0.213f * invSat;
        float g = 0.715f * invSat;
        float b = 0.072f * invSat;
        mArray[0] = r + sat; mArray[1] = g;       mArray[2] = b;
        mArray[5] = r;       mArray[6] = g + sat; mArray[7] = b;
        mArray[10] = r;      mArray[11] = g;      mArray[12] = b + sat;
    }

    public void setRGB2YUV() {
        reset();
        mArray[0] = 0.299f;    mArray[1] = 0.587f;    mArray[2] = 0.114f;
        mArray[5] = -0.16874f; mArray[6] = -0.33126f; mArray[7] = 0.5f;
        mArray[10] = 0.5f;     mArray[11] = -0.41869f; mArray[12] = -0.08131f;
    }

    public void setYUV2RGB() {
        reset();
        mArray[2] = 1.402f;
        mArray[5] = 1.0f; mArray[6] = -0.34414f; mArray[7] = -0.71414f;
        mArray[10] = 1.0f; mArray[11] = 1.772f; mArray[12] = 0.0f;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ColorMatrix other)) return false;
        return Arrays.equals(mArray, other.mArray);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(mArray);
    }
}
