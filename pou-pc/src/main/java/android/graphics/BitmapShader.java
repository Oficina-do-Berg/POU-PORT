package android.graphics;

import java.awt.PaintContext;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.DataBufferInt;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.util.Objects;

/**
 * Bitmap pattern shader supporting {@link TileMode#CLAMP}, {@link TileMode#REPEAT},
 * {@link TileMode#MIRROR}, and {@link #setLocalMatrix(Matrix)}.
 */
public class BitmapShader extends Shader {
    private final Bitmap bitmap;
    private final TileMode tileX;
    private final TileMode tileY;

    public BitmapShader(Bitmap bitmap, TileMode tileX, TileMode tileY) {
        this.bitmap = Objects.requireNonNull(bitmap, "bitmap");
        this.tileX = Objects.requireNonNull(tileX, "tileX");
        this.tileY = Objects.requireNonNull(tileY, "tileY");
    }

    public Bitmap getBitmap() {
        return bitmap;
    }

    java.awt.Paint toAwtPaint(ColorFilter colorFilter, boolean filterBitmap) {
        BufferedImage img = BitmapFilterCache.getFiltered(bitmap, colorFilter);
        Matrix local = internalGetLocalMatrix();

        // Fast path: axis-aligned positive scale/translate with REPEAT uses native TexturePaint
        if (tileX == TileMode.REPEAT && tileY == TileMode.REPEAT && isAxisAlignedPositive(local)) {
            float sx = (local != null) ? local.m[Matrix.MSCALE_X] : 1f;
            float sy = (local != null) ? local.m[Matrix.MSCALE_Y] : 1f;
            float tx = (local != null) ? local.m[Matrix.MTRANS_X] : 0f;
            float ty = (local != null) ? local.m[Matrix.MTRANS_Y] : 0f;
            return new TexturePaint(img, new Rectangle2D.Float(tx, ty, img.getWidth() * sx, img.getHeight() * sy));
        }

        AffineTransform localTx = (local != null) ? local.toAffineTransform() : null;
        return new TiledBitmapPaint(img, tileX, tileY, localTx, filterBitmap);
    }

    private static boolean isAxisAlignedPositive(Matrix m) {
        if (m == null) return true;
        return m.isAffine()
                && m.m[Matrix.MSKEW_X] == 0f
                && m.m[Matrix.MSKEW_Y] == 0f
                && m.m[Matrix.MSCALE_X] > 0f
                && m.m[Matrix.MSCALE_Y] > 0f;
    }

    private static final class TiledBitmapPaint implements java.awt.Paint {
        private final BufferedImage img;
        private final TileMode tileX;
        private final TileMode tileY;
        private final AffineTransform localTx;
        private final boolean bilinear;

        TiledBitmapPaint(BufferedImage img, TileMode tileX, TileMode tileY,
                         AffineTransform localTx, boolean bilinear) {
            this.img = img;
            this.tileX = tileX;
            this.tileY = tileY;
            this.localTx = localTx;
            this.bilinear = bilinear;
        }

        @Override
        public int getTransparency() {
            return Transparency.TRANSLUCENT;
        }

        @Override
        public PaintContext createContext(ColorModel cm, java.awt.Rectangle deviceBounds,
                                          Rectangle2D userBounds, AffineTransform xform,
                                          RenderingHints hints) {
            AffineTransform combined = (xform != null) ? new AffineTransform(xform) : new AffineTransform();
            if (localTx != null) {
                combined.concatenate(localTx);
            }
            AffineTransform inv;
            try {
                inv = combined.createInverse();
            } catch (NoninvertibleTransformException e) {
                inv = new AffineTransform();
            }
            return new TiledPaintContext(img, tileX, tileY, inv, bilinear);
        }
    }

    private static final class TiledPaintContext implements PaintContext {
        private static final ColorModel ARGB_CM = ColorModel.getRGBdefault();
        private final int[] srcPixels;
        private final int bw;
        private final int bh;
        private final TileMode tileX;
        private final TileMode tileY;
        private final double m00, m01, m02, m10, m11, m12;
        private final boolean bilinear;

        TiledPaintContext(BufferedImage img, TileMode tileX, TileMode tileY,
                          AffineTransform inv, boolean bilinear) {
            this.srcPixels = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
            this.bw = img.getWidth();
            this.bh = img.getHeight();
            this.tileX = tileX;
            this.tileY = tileY;
            this.m00 = inv.getScaleX();
            this.m01 = inv.getShearX();
            this.m02 = inv.getTranslateX();
            this.m10 = inv.getShearY();
            this.m11 = inv.getScaleY();
            this.m12 = inv.getTranslateY();
            this.bilinear = bilinear;
        }

        @Override
        public void dispose() {}

        @Override
        public ColorModel getColorModel() {
            return ARGB_CM;
        }

        @Override
        public Raster getRaster(int x, int y, int w, int h) {
            WritableRaster raster = ARGB_CM.createCompatibleWritableRaster(w, h);
            int[] dst = ((DataBufferInt) raster.getDataBuffer()).getData();
            int idx = 0;
            for (int row = 0; row < h; row++) {
                double py = y + row + 0.5;
                double uBase = m01 * py + m02;
                double vBase = m11 * py + m12;
                for (int col = 0; col < w; col++) {
                    double px = x + col + 0.5;
                    double u = m00 * px + uBase;
                    double v = m10 * px + vBase;
                    if (bilinear) {
                        dst[idx++] = sampleBilinear(u - 0.5, v - 0.5);
                    } else {
                        int sx = tileCoord((int) Math.floor(u), bw, tileX);
                        int sy = tileCoord((int) Math.floor(v), bh, tileY);
                        dst[idx++] = srcPixels[sy * bw + sx];
                    }
                }
            }
            return raster;
        }

        private int sampleBilinear(double u, double v) {
            int x0 = (int) Math.floor(u);
            int y0 = (int) Math.floor(v);
            float fx = (float) (u - x0);
            float fy = (float) (v - y0);

            int sx0 = tileCoord(x0, bw, tileX);
            int sx1 = tileCoord(x0 + 1, bw, tileX);
            int sy0 = tileCoord(y0, bh, tileY);
            int sy1 = tileCoord(y0 + 1, bh, tileY);

            int c00 = srcPixels[sy0 * bw + sx0];
            int c10 = srcPixels[sy0 * bw + sx1];
            int c01 = srcPixels[sy1 * bw + sx0];
            int c11 = srcPixels[sy1 * bw + sx1];

            return bilerp(c00, c10, c01, c11, fx, fy);
        }

        private static int bilerp(int c00, int c10, int c01, int c11, float fx, float fy) {
            float w00 = (1f - fx) * (1f - fy);
            float w10 = fx * (1f - fy);
            float w01 = (1f - fx) * fy;
            float w11 = fx * fy;

            int a = Math.round(((c00 >>> 24) & 0xFF) * w00 + ((c10 >>> 24) & 0xFF) * w10
                    + ((c01 >>> 24) & 0xFF) * w01 + ((c11 >>> 24) & 0xFF) * w11);
            int r = Math.round(((c00 >> 16) & 0xFF) * w00 + ((c10 >> 16) & 0xFF) * w10
                    + ((c01 >> 16) & 0xFF) * w01 + ((c11 >> 16) & 0xFF) * w11);
            int g = Math.round(((c00 >> 8) & 0xFF) * w00 + ((c10 >> 8) & 0xFF) * w10
                    + ((c01 >> 8) & 0xFF) * w01 + ((c11 >> 8) & 0xFF) * w11);
            int b = Math.round((c00 & 0xFF) * w00 + (c10 & 0xFF) * w10
                    + (c01 & 0xFF) * w01 + (c11 & 0xFF) * w11);
            return (a << 24) | (r << 16) | (g << 8) | b;
        }

        private static int tileCoord(int coord, int size, TileMode mode) {
            return switch (mode) {
                case CLAMP -> Math.max(0, Math.min(size - 1, coord));
                case REPEAT -> Math.floorMod(coord, size);
                case MIRROR -> {
                    int period = size * 2;
                    int m = Math.floorMod(coord, period);
                    yield (m < size) ? m : (period - 1 - m);
                }
            };
        }
    }
}
