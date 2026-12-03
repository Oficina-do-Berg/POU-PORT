package android.graphics;

import java.awt.geom.AffineTransform;
import java.util.Arrays;

/**
 * 3x3 row-major transformation matrix compatible with {@code android.graphics.Matrix}.
 */
public class Matrix {
    public static final int MSCALE_X = 0;
    public static final int MSKEW_X  = 1;
    public static final int MTRANS_X = 2;
    public static final int MSKEW_Y  = 3;
    public static final int MSCALE_Y = 4;
    public static final int MTRANS_Y = 5;
    public static final int MPERSP_0 = 6;
    public static final int MPERSP_1 = 7;
    public static final int MPERSP_2 = 8;

    final float[] m = new float[9];

    public Matrix() {
        reset();
    }

    public Matrix(Matrix src) {
        if (src == null) {
            reset();
        } else {
            System.arraycopy(src.m, 0, this.m, 0, 9);
        }
    }

    public boolean isIdentity() {
        return m[0] == 1f && m[1] == 0f && m[2] == 0f
                && m[3] == 0f && m[4] == 1f && m[5] == 0f
                && m[6] == 0f && m[7] == 0f && m[8] == 1f;
    }

    public boolean isAffine() {
        return m[6] == 0f && m[7] == 0f && m[8] == 1f;
    }

    public boolean rectStaysRect() {
        return m[6] == 0f && m[7] == 0f && ((m[1] == 0f && m[3] == 0f) || (m[0] == 0f && m[4] == 0f));
    }

    public void reset() {
        m[0] = 1f; m[1] = 0f; m[2] = 0f;
        m[3] = 0f; m[4] = 1f; m[5] = 0f;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public void set(Matrix src) {
        if (src == null) {
            reset();
        } else {
            System.arraycopy(src.m, 0, this.m, 0, 9);
        }
    }

    public void getValues(float[] values) {
        if (values == null || values.length < 9) {
            throw new ArrayIndexOutOfBoundsException("values length must be >= 9");
        }
        System.arraycopy(m, 0, values, 0, 9);
    }

    public void setValues(float[] values) {
        if (values == null || values.length < 9) {
            throw new ArrayIndexOutOfBoundsException("values length must be >= 9");
        }
        System.arraycopy(values, 0, m, 0, 9);
    }

    public void setTranslate(float dx, float dy) {
        m[0] = 1f; m[1] = 0f; m[2] = dx;
        m[3] = 0f; m[4] = 1f; m[5] = dy;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public void setScale(float sx, float sy) {
        m[0] = sx; m[1] = 0f; m[2] = 0f;
        m[3] = 0f; m[4] = sy; m[5] = 0f;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public void setScale(float sx, float sy, float px, float py) {
        m[0] = sx; m[1] = 0f; m[2] = px - sx * px;
        m[3] = 0f; m[4] = sy; m[5] = py - sy * py;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public void setRotate(float degrees) {
        double rad = Math.toRadians(degrees);
        setSinCos((float) Math.sin(rad), (float) Math.cos(rad));
    }

    public void setRotate(float degrees, float px, float py) {
        double rad = Math.toRadians(degrees);
        setSinCos((float) Math.sin(rad), (float) Math.cos(rad), px, py);
    }

    public void setSinCos(float sinValue, float cosValue) {
        m[0] = cosValue; m[1] = -sinValue; m[2] = 0f;
        m[3] = sinValue; m[4] = cosValue;  m[5] = 0f;
        m[6] = 0f;       m[7] = 0f;        m[8] = 1f;
    }

    public void setSinCos(float sinValue, float cosValue, float px, float py) {
        m[0] = cosValue; m[1] = -sinValue; m[2] = px - cosValue * px + sinValue * py;
        m[3] = sinValue; m[4] = cosValue;  m[5] = py - sinValue * px - cosValue * py;
        m[6] = 0f;       m[7] = 0f;        m[8] = 1f;
    }

    public void setSkew(float kx, float ky) {
        m[0] = 1f; m[1] = kx; m[2] = 0f;
        m[3] = ky; m[4] = 1f; m[5] = 0f;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public void setSkew(float kx, float ky, float px, float py) {
        m[0] = 1f; m[1] = kx; m[2] = -kx * py;
        m[3] = ky; m[4] = 1f; m[5] = -ky * px;
        m[6] = 0f; m[7] = 0f; m[8] = 1f;
    }

    public boolean setConcat(Matrix a, Matrix b) {
        float[] am = a.m;
        float[] bm = b.m;
        float r0 = am[0] * bm[0] + am[1] * bm[3] + am[2] * bm[6];
        float r1 = am[0] * bm[1] + am[1] * bm[4] + am[2] * bm[7];
        float r2 = am[0] * bm[2] + am[1] * bm[5] + am[2] * bm[8];
        float r3 = am[3] * bm[0] + am[4] * bm[3] + am[5] * bm[6];
        float r4 = am[3] * bm[1] + am[4] * bm[4] + am[5] * bm[7];
        float r5 = am[3] * bm[2] + am[4] * bm[5] + am[5] * bm[8];
        float r6 = am[6] * bm[0] + am[7] * bm[3] + am[8] * bm[6];
        float r7 = am[6] * bm[1] + am[7] * bm[4] + am[8] * bm[7];
        float r8 = am[6] * bm[2] + am[7] * bm[5] + am[8] * bm[8];
        m[0] = r0; m[1] = r1; m[2] = r2;
        m[3] = r3; m[4] = r4; m[5] = r5;
        m[6] = r6; m[7] = r7; m[8] = r8;
        return true;
    }

    public boolean preTranslate(float dx, float dy) {
        Matrix t = new Matrix();
        t.setTranslate(dx, dy);
        return preConcat(t);
    }

    public boolean preScale(float sx, float sy) {
        Matrix t = new Matrix();
        t.setScale(sx, sy);
        return preConcat(t);
    }

    public boolean preScale(float sx, float sy, float px, float py) {
        Matrix t = new Matrix();
        t.setScale(sx, sy, px, py);
        return preConcat(t);
    }

    public boolean preRotate(float degrees) {
        Matrix t = new Matrix();
        t.setRotate(degrees);
        return preConcat(t);
    }

    public boolean preRotate(float degrees, float px, float py) {
        Matrix t = new Matrix();
        t.setRotate(degrees, px, py);
        return preConcat(t);
    }

    public boolean preSkew(float kx, float ky) {
        Matrix t = new Matrix();
        t.setSkew(kx, ky);
        return preConcat(t);
    }

    public boolean preSkew(float kx, float ky, float px, float py) {
        Matrix t = new Matrix();
        t.setSkew(kx, ky, px, py);
        return preConcat(t);
    }

    public boolean preConcat(Matrix other) {
        return setConcat(this, other);
    }

    public boolean postTranslate(float dx, float dy) {
        if (m[6] == 0f && m[7] == 0f && m[8] == 1f) {
            m[2] += dx;
            m[5] += dy;
            return true;
        }
        Matrix t = new Matrix();
        t.setTranslate(dx, dy);
        return postConcat(t);
    }

    public boolean postScale(float sx, float sy) {
        Matrix t = new Matrix();
        t.setScale(sx, sy);
        return postConcat(t);
    }

    public boolean postScale(float sx, float sy, float px, float py) {
        Matrix t = new Matrix();
        t.setScale(sx, sy, px, py);
        return postConcat(t);
    }

    public boolean postRotate(float degrees) {
        Matrix t = new Matrix();
        t.setRotate(degrees);
        return postConcat(t);
    }

    public boolean postRotate(float degrees, float px, float py) {
        Matrix t = new Matrix();
        t.setRotate(degrees, px, py);
        return postConcat(t);
    }

    public boolean postSkew(float kx, float ky) {
        Matrix t = new Matrix();
        t.setSkew(kx, ky);
        return postConcat(t);
    }

    public boolean postSkew(float kx, float ky, float px, float py) {
        Matrix t = new Matrix();
        t.setSkew(kx, ky, px, py);
        return postConcat(t);
    }

    public boolean postConcat(Matrix other) {
        return setConcat(other, this);
    }

    public boolean invert(Matrix inverse) {
        double a00 = m[0], a01 = m[1], a02 = m[2];
        double a10 = m[3], a11 = m[4], a12 = m[5];
        double a20 = m[6], a21 = m[7], a22 = m[8];

        double c00 = a11 * a22 - a12 * a21;
        double c01 = -(a10 * a22 - a12 * a20);
        double c02 = a10 * a21 - a11 * a20;

        double det = a00 * c00 + a01 * c01 + a02 * c02;
        if (Math.abs(det) < 1e-12) {
            return false;
        }
        double invDet = 1.0 / det;
        if (inverse != null) {
            double c10 = -(a01 * a22 - a02 * a21);
            double c11 = a00 * a22 - a02 * a20;
            double c12 = -(a00 * a21 - a01 * a20);
            double c20 = a01 * a12 - a02 * a11;
            double c21 = -(a00 * a12 - a02 * a10);
            double c22 = a00 * a11 - a01 * a10;

            inverse.m[0] = (float) (c00 * invDet);
            inverse.m[1] = (float) (c10 * invDet);
            inverse.m[2] = (float) (c20 * invDet);
            inverse.m[3] = (float) (c01 * invDet);
            inverse.m[4] = (float) (c11 * invDet);
            inverse.m[5] = (float) (c21 * invDet);
            inverse.m[6] = (float) (c02 * invDet);
            inverse.m[7] = (float) (c12 * invDet);
            inverse.m[8] = (float) (c22 * invDet);
        }
        return true;
    }

    public void mapPoints(float[] dst, int dstIndex, float[] src, int srcIndex, int pointCount) {
        if (pointCount <= 0) return;
        float[] out = (dst == src) ? new float[pointCount * 2] : null;
        int outBase = (out != null) ? 0 : dstIndex;
        float[] target = (out != null) ? out : dst;
        boolean affine = isAffine();
        for (int i = 0; i < pointCount; i++) {
            float x = src[srcIndex + i * 2];
            float y = src[srcIndex + i * 2 + 1];
            float nx = m[0] * x + m[1] * y + m[2];
            float ny = m[3] * x + m[4] * y + m[5];
            if (!affine) {
                float w = m[6] * x + m[7] * y + m[8];
                if (w != 0f) {
                    nx /= w;
                    ny /= w;
                }
            }
            target[outBase + i * 2] = nx;
            target[outBase + i * 2 + 1] = ny;
        }
        if (out != null) {
            System.arraycopy(out, 0, dst, dstIndex, pointCount * 2);
        }
    }

    public void mapPoints(float[] dst, float[] src) {
        if (dst.length != src.length) {
            throw new ArrayIndexOutOfBoundsException("dst and src must have same length");
        }
        mapPoints(dst, 0, src, 0, dst.length >> 1);
    }

    public void mapPoints(float[] pts) {
        mapPoints(pts, 0, pts, 0, pts.length >> 1);
    }

    public void mapVectors(float[] dst, int dstIndex, float[] src, int srcIndex, int vectorCount) {
        if (vectorCount <= 0) return;
        float[] out = (dst == src) ? new float[vectorCount * 2] : null;
        int outBase = (out != null) ? 0 : dstIndex;
        float[] target = (out != null) ? out : dst;
        for (int i = 0; i < vectorCount; i++) {
            float x = src[srcIndex + i * 2];
            float y = src[srcIndex + i * 2 + 1];
            target[outBase + i * 2] = m[0] * x + m[1] * y;
            target[outBase + i * 2 + 1] = m[3] * x + m[4] * y;
        }
        if (out != null) {
            System.arraycopy(out, 0, dst, dstIndex, vectorCount * 2);
        }
    }

    public void mapVectors(float[] dst, float[] src) {
        if (dst.length != src.length) {
            throw new ArrayIndexOutOfBoundsException("dst and src must have same length");
        }
        mapVectors(dst, 0, src, 0, dst.length >> 1);
    }

    public void mapVectors(float[] vecs) {
        mapVectors(vecs, 0, vecs, 0, vecs.length >> 1);
    }

    public boolean mapRect(RectF dst, RectF src) {
        float[] pts = {
                src.left, src.top,
                src.right, src.top,
                src.left, src.bottom,
                src.right, src.bottom
        };
        mapPoints(pts);
        float minX = Math.min(Math.min(pts[0], pts[2]), Math.min(pts[4], pts[6]));
        float maxX = Math.max(Math.max(pts[0], pts[2]), Math.max(pts[4], pts[6]));
        float minY = Math.min(Math.min(pts[1], pts[3]), Math.min(pts[5], pts[7]));
        float maxY = Math.max(Math.max(pts[1], pts[3]), Math.max(pts[5], pts[7]));
        dst.set(minX, minY, maxX, maxY);
        return rectStaysRect();
    }

    public boolean mapRect(RectF rect) {
        return mapRect(rect, rect);
    }

    public float mapRadius(float radius) {
        float[] vec = { radius, 0f, 0f, radius };
        mapVectors(vec);
        float l1 = (float) Math.hypot(vec[0], vec[1]);
        float l2 = (float) Math.hypot(vec[2], vec[3]);
        return (float) Math.sqrt(l1 * l2);
    }

    /** Convert the affine part of this Matrix to a Java2D {@link AffineTransform}. */
    public AffineTransform toAffineTransform() {
        return new AffineTransform(m[0], m[3], m[1], m[4], m[2], m[5]);
    }

    /** Populate this Matrix from a Java2D {@link AffineTransform}. */
    public void fromAffineTransform(AffineTransform tx) {
        m[0] = (float) tx.getScaleX();
        m[1] = (float) tx.getShearX();
        m[2] = (float) tx.getTranslateX();
        m[3] = (float) tx.getShearY();
        m[4] = (float) tx.getScaleY();
        m[5] = (float) tx.getTranslateY();
        m[6] = 0f;
        m[7] = 0f;
        m[8] = 1f;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Matrix other)) return false;
        return Arrays.equals(this.m, other.m);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(m);
    }

    @Override
    public String toString() {
        return "Matrix{[" + m[0] + ", " + m[1] + ", " + m[2] + "]["
                + m[3] + ", " + m[4] + ", " + m[5] + "]["
                + m[6] + ", " + m[7] + ", " + m[8] + "]}";
    }
}
