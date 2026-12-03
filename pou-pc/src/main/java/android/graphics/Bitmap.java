package android.graphics;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * GPU-managed raster bitmap backed by a {@link BufferedImage#TYPE_INT_ARGB} buffer,
 * compatible with {@code android.graphics.Bitmap}.
 *
 * <p>Avoids stealing {@code DataBufferInt.getData()} so Java2D Direct3D keeps decoded PNGs
 * and filtered textures managed and cached in GPU VRAM for high-FPS rendering.</p>
 */
public final class Bitmap {

    public enum Config {
        ALPHA_8,
        RGB_565,
        ARGB_4444,
        ARGB_8888,
        RGBA_F16,
        HARDWARE
    }

    public enum CompressFormat {
        JPEG,
        PNG,
        WEBP,
        WEBP_LOSSY,
        WEBP_LOSSLESS
    }

    public static final int DENSITY_NONE = 0;
    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    private final long id;
    private BufferedImage image;
    private final int width;
    private final int height;
    private final Config config;
    private final boolean mutable;
    private boolean hasAlpha;
    private int density = DENSITY_NONE;
    private volatile boolean recycled = false;
    private volatile int mutationVersion = 0;

    private Bitmap(BufferedImage image, Config config, boolean mutable, boolean hasAlpha) {
        this.id = NEXT_ID.getAndIncrement();
        this.image = image;
        this.width = image.getWidth();
        this.height = image.getHeight();
        this.config = config != null ? config : Config.ARGB_8888;
        this.mutable = mutable;
        this.hasAlpha = hasAlpha;
    }

    /** Wrap an arbitrary {@link BufferedImage}, normalizing to managed {@code TYPE_INT_ARGB}. */
    static Bitmap fromBufferedImage(BufferedImage src, Config config, boolean mutable) {
        Config effectiveConfig = (config != null) ? config : Config.ARGB_8888;
        boolean alpha = effectiveConfig != Config.RGB_565 && src.getColorModel().hasAlpha();
        BufferedImage argb;
        if (effectiveConfig == Config.RGB_565) {
            argb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = argb.createGraphics();
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, src.getWidth(), src.getHeight());
            g.drawImage(src, 0, 0, null);
            g.dispose();
        } else {
            argb = toIntArgb(src);
        }
        return new Bitmap(argb, effectiveConfig, mutable, alpha);
    }

    static BufferedImage toIntArgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) {
            return src;
        }
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    public static Bitmap createBitmap(int width, int height, Config config) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width and height must be > 0");
        }
        Config effective = (config != null) ? config : Config.ARGB_8888;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        boolean alpha = effective != Config.RGB_565;
        if (!alpha) {
            Graphics2D g = img.createGraphics();
            g.setComposite(AlphaComposite.Src);
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, width, height);
            g.dispose();
        }
        return new Bitmap(img, effective, true, alpha);
    }

    public static Bitmap createBitmap(Bitmap src) {
        return createBitmap(src, 0, 0, src.getWidth(), src.getHeight());
    }

    public static Bitmap createBitmap(Bitmap source, int x, int y, int width, int height) {
        return createBitmap(source, x, y, width, height, null, false);
    }

    public static Bitmap createBitmap(Bitmap source, int x, int y, int width, int height,
                                      Matrix m, boolean filter) {
        source.checkNotRecycled();
        if (x < 0 || y < 0 || width <= 0 || height <= 0
                || x + width > source.width || y + height > source.height) {
            throw new IllegalArgumentException("Invalid crop region");
        }
        if (m == null || m.isIdentity()) {
            BufferedImage dst = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = dst.createGraphics();
            g.setComposite(AlphaComposite.Src);
            g.drawImage(source.image, 0, 0, width, height, x, y, x + width, y + height, null);
            g.dispose();
            return new Bitmap(dst, source.config, false, source.hasAlpha);
        }
        RectF srcRect = new RectF(0, 0, width, height);
        RectF dstRect = new RectF();
        m.mapRect(dstRect, srcRect);
        int newW = Math.max(1, Math.round(dstRect.width()));
        int newH = Math.max(1, Math.round(dstRect.height()));

        BufferedImage dst = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                filter ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                       : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        AffineTransform at = new AffineTransform();
        at.translate(-dstRect.left, -dstRect.top);
        at.concatenate(m.toAffineTransform());
        g.setTransform(at);
        g.drawImage(source.image, 0, 0, width, height, x, y, x + width, y + height, null);
        g.dispose();
        return new Bitmap(dst, source.config, false, true);
    }

    public static Bitmap createBitmap(int[] colors, int width, int height, Config config) {
        return createBitmap(colors, 0, width, width, height, config);
    }

    public static Bitmap createBitmap(int[] colors, int offset, int stride,
                                      int width, int height, Config config) {
        Bitmap bmp = createBitmap(width, height, config);
        bmp.setPixels(colors, offset, stride, 0, 0, width, height);
        return new Bitmap(bmp.image, bmp.config, false, bmp.hasAlpha);
    }

    public static Bitmap createScaledBitmap(Bitmap src, int dstWidth, int dstHeight, boolean filter) {
        src.checkNotRecycled();
        if (dstWidth <= 0 || dstHeight <= 0) {
            throw new IllegalArgumentException("dstWidth and dstHeight must be > 0");
        }
        if (src.width == dstWidth && src.height == dstHeight) {
            return src;
        }
        BufferedImage dst = new BufferedImage(dstWidth, dstHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                filter ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                       : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src.image, 0, 0, dstWidth, dstHeight, null);
        g.dispose();
        return new Bitmap(dst, src.config, false, src.hasAlpha);
    }

    public Bitmap copy(Config config, boolean isMutable) {
        checkNotRecycled();
        Config target = (config != null) ? config : this.config;
        BufferedImage copyImg = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copyImg.createGraphics();
        if (target == Config.RGB_565) {
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, width, height);
            g.drawImage(this.image, 0, 0, null);
        } else {
            g.setComposite(AlphaComposite.Src);
            g.drawImage(this.image, 0, 0, null);
        }
        g.dispose();
        return new Bitmap(copyImg, target, isMutable, target != Config.RGB_565 && this.hasAlpha);
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public Config getConfig() {
        return config;
    }

    public boolean isMutable() {
        return mutable;
    }

    public boolean hasAlpha() {
        return hasAlpha;
    }

    public void setHasAlpha(boolean hasAlpha) {
        this.hasAlpha = hasAlpha;
    }

    public int getDensity() {
        return density;
    }

    public void setDensity(int density) {
        this.density = density;
    }

    public int getRowBytes() {
        return width * 4;
    }

    public int getByteCount() {
        return width * height * 4;
    }

    public int getAllocationByteCount() {
        return getByteCount();
    }

    public void eraseColor(int c) {
        checkNotRecycled();
        if (!mutable) {
            throw new IllegalStateException("Cannot erase immutable bitmap");
        }
        int fill = (config == Config.RGB_565) ? (c | 0xFF000000) : c;
        Graphics2D g = image.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.setColor(new Color(fill, true));
        g.fillRect(0, 0, width, height);
        g.dispose();
        mutationVersion++;
    }

    public int getPixel(int x, int y) {
        checkNotRecycled();
        checkBounds(x, y);
        return image.getRGB(x, y);
    }

    public void setPixel(int x, int y, int color) {
        checkNotRecycled();
        if (!mutable) {
            throw new IllegalStateException("Cannot modify immutable bitmap");
        }
        checkBounds(x, y);
        image.setRGB(x, y, (config == Config.RGB_565) ? (color | 0xFF000000) : color);
        mutationVersion++;
    }

    public void getPixels(int[] pixelsOut, int offset, int stride,
                          int x, int y, int width, int height) {
        checkNotRecycled();
        if (width == 0 || height == 0) return;
        checkRegion(x, y, width, height);
        image.getRGB(x, y, width, height, pixelsOut, offset, stride);
    }

    public void setPixels(int[] pixelsIn, int offset, int stride,
                          int x, int y, int width, int height) {
        checkNotRecycled();
        if (!mutable) {
            throw new IllegalStateException("Cannot modify immutable bitmap");
        }
        if (width == 0 || height == 0) return;
        checkRegion(x, y, width, height);
        if (config != Config.RGB_565) {
            image.setRGB(x, y, width, height, pixelsIn, offset, stride);
        } else {
            int[] opaque = new int[width * height];
            for (int row = 0; row < height; row++) {
                int srcPos = offset + row * stride;
                int dstPos = row * width;
                for (int col = 0; col < width; col++) {
                    opaque[dstPos + col] = pixelsIn[srcPos + col] | 0xFF000000;
                }
            }
            image.setRGB(x, y, width, height, opaque, 0, width);
        }
        mutationVersion++;
    }

    public boolean compress(CompressFormat format, int quality, OutputStream stream) {
        checkNotRecycled();
        if (stream == null || format == null) {
            throw new NullPointerException();
        }
        if (quality < 0 || quality > 100) {
            throw new IllegalArgumentException("quality must be 0..100");
        }
        try {
            if (format == CompressFormat.JPEG) {
                BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = rgb.createGraphics();
                g.drawImage(image, 0, 0, Color.BLACK, null);
                g.dispose();

                Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
                if (!writers.hasNext()) return false;
                ImageWriter writer = writers.next();
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(stream)) {
                    writer.setOutput(ios);
                    ImageWriteParam param = writer.getDefaultWriteParam();
                    if (param.canWriteCompressed()) {
                        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                        param.setCompressionQuality(quality / 100.0f);
                    }
                    writer.write(null, new IIOImage(rgb, null, null), param);
                    ios.flush();
                } finally {
                    writer.dispose();
                }
                return true;
            }
            return ImageIO.write(image, "png", stream);
        } catch (IOException e) {
            return false;
        }
    }

    public boolean sameAs(Bitmap other) {
        if (this == other) return true;
        if (other == null || this.recycled || other.recycled) return false;
        if (this.width != other.width || this.height != other.height || this.config != other.config) {
            return false;
        }
        return Arrays.equals(this.internalReadPixelsCopy(), other.internalReadPixelsCopy());
    }

    public void recycle() {
        if (!recycled) {
            recycled = true;
            BitmapFilterCache.evictBitmap(id);
            image = null;
        }
    }

    public boolean isRecycled() {
        return recycled;
    }

    private void checkNotRecycled() {
        if (recycled) {
            throw new IllegalStateException("Can't use a recycled bitmap");
        }
    }

    private void checkBounds(int x, int y) {
        if (x < 0 || x >= width) throw new IllegalArgumentException("x out of bounds: " + x);
        if (y < 0 || y >= height) throw new IllegalArgumentException("y out of bounds: " + y);
    }

    private void checkRegion(int x, int y, int w, int h) {
        if (x < 0 || y < 0 || w < 0 || h < 0 || x + w > width || y + h > height) {
            throw new IllegalArgumentException("Region out of bounds");
        }
    }

    /** Internal accessor for Java2D rendering. */
    public BufferedImage internalGetBufferedImage() {
        checkNotRecycled();
        return image;
    }

    /** Returns a fresh ARGB pixel array copy without marking the underlying BufferedImage untrackable. */
    int[] internalReadPixelsCopy() {
        checkNotRecycled();
        int[] out = new int[width * height];
        image.getRGB(0, 0, width, height, out, 0, width);
        return out;
    }

    /** Legacy internal accessor kept for compatibility. */
    int[] internalGetPixels() {
        return internalReadPixelsCopy();
    }

    long internalGetId() {
        return id;
    }

    int internalGetMutationVersion() {
        return mutationVersion;
    }

    /** Called by {@link Canvas} whenever drawing mutates this bitmap's pixels. */
    void internalMarkMutated() {
        mutationVersion++;
    }
}
