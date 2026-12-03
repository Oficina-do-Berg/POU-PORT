package android.graphics;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Image decoding factory backed by {@link ImageIO}, compatible with {@code android.graphics.BitmapFactory}.
 */
public class BitmapFactory {

    public static class Options {
        public Bitmap inBitmap;
        public int inDensity;
        public boolean inDither;
        public boolean inInputShareable;
        public boolean inJustDecodeBounds;
        public boolean inMutable;
        public Bitmap.Config inPreferredConfig = Bitmap.Config.ARGB_8888;
        public boolean inPurgeable;
        public int inSampleSize = 1;
        public boolean inScaled = true;
        public int inScreenDensity;
        public int inTargetDensity;
        public byte[] inTempStorage;
        public boolean mCancel;
        public int outHeight = -1;
        public String outMimeType;
        public int outWidth = -1;
        public Bitmap.Config outConfig;
    }

    public static Bitmap decodeStream(InputStream is) {
        return decodeStream(is, null, null);
    }

    public static Bitmap decodeStream(InputStream is, Rect outPadding, Options opts) {
        if (outPadding != null) {
            outPadding.set(-1, -1, -1, -1);
        }
        if (is == null) {
            resetOutBounds(opts);
            return null;
        }
        try (ImageInputStream iis = ImageIO.createImageInputStream(is)) {
            if (iis == null) {
                resetOutBounds(opts);
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                resetOutBounds(opts);
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                String format = reader.getFormatName();
                String mime = format != null ? "image/" + format.toLowerCase() : null;

                int sample = (opts != null && opts.inSampleSize > 1) ? opts.inSampleSize : 1;
                int outW = Math.max(1, w / sample);
                int outH = Math.max(1, h / sample);

                if (opts != null) {
                    opts.outWidth = outW;
                    opts.outHeight = outH;
                    opts.outMimeType = mime;
                }
                if (opts != null && opts.inJustDecodeBounds) {
                    return null;
                }

                BufferedImage decoded = reader.read(0);
                if (decoded == null) {
                    resetOutBounds(opts);
                    return null;
                }
                if (sample > 1) {
                    BufferedImage sub = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = sub.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(decoded, 0, 0, outW, outH, null);
                    g.dispose();
                    decoded = sub;
                }

                Bitmap.Config cfg = (opts != null && opts.inPreferredConfig != null)
                        ? opts.inPreferredConfig : Bitmap.Config.ARGB_8888;
                boolean mutable = opts != null && opts.inMutable;
                if (opts != null) {
                    opts.outConfig = cfg;
                }
                return Bitmap.fromBufferedImage(decoded, cfg, mutable);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            resetOutBounds(opts);
            return null;
        }
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length) {
        return decodeByteArray(data, offset, length, null);
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length, Options opts) {
        if (data == null || offset < 0 || length <= 0 || offset + length > data.length) {
            resetOutBounds(opts);
            return null;
        }
        try (ByteArrayInputStream bais = new ByteArrayInputStream(data, offset, length)) {
            return decodeStream(bais, null, opts);
        } catch (IOException e) {
            resetOutBounds(opts);
            return null;
        }
    }

    public static Bitmap decodeFile(String pathName) {
        return decodeFile(pathName, null);
    }

    public static Bitmap decodeFile(String pathName, Options opts) {
        if (pathName == null) {
            resetOutBounds(opts);
            return null;
        }
        File file = new File(pathName);
        if (!file.isFile()) {
            resetOutBounds(opts);
            return null;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            return decodeStream(fis, null, opts);
        } catch (IOException e) {
            resetOutBounds(opts);
            return null;
        }
    }

    public static Bitmap decodeFileDescriptor(FileDescriptor fd) {
        return decodeFileDescriptor(fd, null, null);
    }

    public static Bitmap decodeFileDescriptor(FileDescriptor fd, Rect outPadding, Options opts) {
        if (fd == null || !fd.valid()) {
            resetOutBounds(opts);
            return null;
        }
        try (FileInputStream fis = new FileInputStream(fd)) {
            return decodeStream(fis, outPadding, opts);
        } catch (IOException e) {
            resetOutBounds(opts);
            return null;
        }
    }

    private static void resetOutBounds(Options opts) {
        if (opts != null) {
            opts.outWidth = -1;
            opts.outHeight = -1;
            opts.outMimeType = null;
        }
    }
}
