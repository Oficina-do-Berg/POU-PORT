package android.graphics;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Pure Java2D {@code android.graphics.Canvas} implementation supporting matrix/clip save stack,
 * offscreen {@code saveLayer}/{@code saveLayerAlpha}, {@link ColorMatrixColorFilter} bitmap caching,
 * {@link BitmapShader}, and true outlined {@code drawText} via {@link GlyphVector#getOutline}.
 */
public class Canvas {

    public static final int MATRIX_SAVE_FLAG = 0x01;
    public static final int CLIP_SAVE_FLAG = 0x02;
    public static final int HAS_ALPHA_LAYER_SAVE_FLAG = 0x04;
    public static final int FULL_COLOR_LAYER_SAVE_FLAG = 0x08;
    public static final int CLIP_TO_LAYER_SAVE_FLAG = 0x10;
    public static final int ALL_SAVE_FLAG = 0x1F;

    private static final class SaveState {
        final Graphics2D savedG2d;
        final AffineTransform savedTransform;
        final Shape savedClip;
        final BufferedImage layerImage;
        final int layerDevX;
        final int layerDevY;
        final int layerAlpha;
        final ColorFilter layerColorFilter;
        final Xfermode layerXfermode;

        SaveState(Graphics2D savedG2d, AffineTransform savedTransform, Shape savedClip,
                  BufferedImage layerImage, int layerDevX, int layerDevY,
                  int layerAlpha, ColorFilter layerColorFilter, Xfermode layerXfermode) {
            this.savedG2d = savedG2d;
            this.savedTransform = savedTransform;
            this.savedClip = savedClip;
            this.layerImage = layerImage;
            this.layerDevX = layerDevX;
            this.layerDevY = layerDevY;
            this.layerAlpha = layerAlpha;
            this.layerColorFilter = layerColorFilter;
            this.layerXfermode = layerXfermode;
        }
    }

    private Bitmap targetBitmap;
    private Graphics2D g2d;
    private int width;
    private int height;
    private AffineTransform baseTransform = new AffineTransform();
    private final Deque<SaveState> saveStack = new ArrayDeque<>();

    public Canvas() {
        this.targetBitmap = null;
        this.g2d = null;
        this.width = 0;
        this.height = 0;
    }

    public Canvas(Bitmap bitmap) {
        setBitmap(bitmap);
    }

    /** Wrap an external Java2D {@link Graphics2D} surface (e.g. PC game window buffer). */
    public Canvas(Graphics2D g2d, int width, int height) {
        this.targetBitmap = null;
        this.g2d = g2d;
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        this.baseTransform = (g2d != null) ? new AffineTransform(g2d.getTransform()) : new AffineTransform();
        if (this.g2d != null) {
            configureDefaultHints(this.g2d);
        }
    }

    public void setBitmap(Bitmap bitmap) {
        saveStack.clear();
        if (this.g2d != null && this.targetBitmap != null) {
            this.g2d.dispose();
        }
        if (bitmap == null) {
            this.targetBitmap = null;
            this.g2d = null;
            this.width = 0;
            this.height = 0;
            this.baseTransform = new AffineTransform();
            return;
        }
        if (!bitmap.isMutable()) {
            throw new IllegalStateException("Immutable bitmap passed to Canvas constructor");
        }
        this.targetBitmap = bitmap;
        this.width = bitmap.getWidth();
        this.height = bitmap.getHeight();
        this.g2d = bitmap.internalGetBufferedImage().createGraphics();
        this.baseTransform = new AffineTransform();
        configureDefaultHints(this.g2d);
    }

    private static void configureDefaultHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getSaveCount() {
        return saveStack.size() + 1;
    }

    public int save() {
        int countBefore = getSaveCount();
        if (g2d != null) {
            saveStack.push(new SaveState(
                    g2d,
                    new AffineTransform(g2d.getTransform()),
                    g2d.getClip(),
                    null, 0, 0, 255, null, null
            ));
        } else {
            saveStack.push(new SaveState(null, null, null, null, 0, 0, 255, null, null));
        }
        return countBefore;
    }

    public int save(int saveFlags) {
        return save();
    }

    public int saveLayer(RectF bounds, Paint paint) {
        return saveLayer(bounds, paint, ALL_SAVE_FLAG);
    }

    public int saveLayer(RectF bounds, Paint paint, int saveFlags) {
        if (bounds == null) {
            return saveLayer(0f, 0f, width, height, paint, saveFlags);
        }
        return saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, paint, saveFlags);
    }

    public int saveLayer(float left, float top, float right, float bottom, Paint paint) {
        return saveLayer(left, top, right, bottom, paint, ALL_SAVE_FLAG);
    }

    public int saveLayer(float left, float top, float right, float bottom, Paint paint, int saveFlags) {
        int alpha = (paint != null) ? paint.getAlpha() : 255;
        ColorFilter cf = (paint != null) ? paint.getColorFilter() : null;
        Xfermode xf = (paint != null) ? paint.getXfermode() : null;
        return pushOffscreenLayer(left, top, right, bottom, alpha, cf, xf);
    }

    public int saveLayerAlpha(RectF bounds, int alpha) {
        return saveLayerAlpha(bounds, alpha, ALL_SAVE_FLAG);
    }

    public int saveLayerAlpha(RectF bounds, int alpha, int saveFlags) {
        if (bounds == null) {
            return saveLayerAlpha(0f, 0f, width, height, alpha, saveFlags);
        }
        return saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, alpha, saveFlags);
    }

    public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha) {
        return saveLayerAlpha(left, top, right, bottom, alpha, ALL_SAVE_FLAG);
    }

    public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha, int saveFlags) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return pushOffscreenLayer(left, top, right, bottom, clamped, null, null);
    }

    private int pushOffscreenLayer(float left, float top, float right, float bottom,
                                   int alpha, ColorFilter cf, Xfermode xf) {
        int countBefore = getSaveCount();
        if (g2d == null) {
            saveStack.push(new SaveState(null, null, null, null, 0, 0, alpha, cf, xf));
            return countBefore;
        }

        AffineTransform savedTx = new AffineTransform(g2d.getTransform());
        Shape savedClip = g2d.getClip();

        Rectangle2D userRect = new Rectangle2D.Float(left, top, Math.max(0f, right - left), Math.max(0f, bottom - top));
        Rectangle2D devBounds = savedTx.createTransformedShape(userRect).getBounds2D();
        if (savedClip != null) {
            Rectangle2D clipDev = savedTx.createTransformedShape(savedClip).getBounds2D();
            Rectangle2D.intersect(devBounds, clipDev, devBounds);
        }
        Rectangle2D canvasBounds = baseTransform
                .createTransformedShape(new Rectangle2D.Float(0, 0, Math.max(1, width), Math.max(1, height)))
                .getBounds2D();
        Rectangle2D.intersect(devBounds, canvasBounds, devBounds);

        int dx = (int) Math.floor(devBounds.getMinX());
        int dy = (int) Math.floor(devBounds.getMinY());
        int dw = Math.max(1, (int) Math.ceil(devBounds.getMaxX()) - dx);
        int dh = Math.max(1, (int) Math.ceil(devBounds.getMaxY()) - dy);

        BufferedImage layerImg = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_ARGB);
        Graphics2D layerG2d = layerImg.createGraphics();
        configureDefaultHints(layerG2d);
        layerG2d.translate(-dx, -dy);
        layerG2d.transform(savedTx);
        if (savedClip != null) {
            layerG2d.clip(savedClip);
        }
        layerG2d.clip(userRect);

        saveStack.push(new SaveState(g2d, savedTx, savedClip, layerImg, dx, dy, alpha, cf, xf));
        this.g2d = layerG2d;
        return countBefore;
    }

    public void restore() {
        if (saveStack.isEmpty()) {
            throw new IllegalStateException("Underflow in restore");
        }
        SaveState state = saveStack.pop();
        if (state.layerImage != null) {
            if (g2d != null) {
                g2d.dispose();
            }
            Graphics2D parent = state.savedG2d;
            this.g2d = parent;
            if (parent != null) {
                BufferedImage layerImg = state.layerImage;
                if (state.layerColorFilter != null) {
                    int[] px = ((java.awt.image.DataBufferInt) layerImg.getRaster().getDataBuffer()).getData();
                    state.layerColorFilter.filterPixels(px, px, px.length);
                }
                AffineTransform prevTx = parent.getTransform();
                Shape prevClip = parent.getClip();
                Composite prevComp = parent.getComposite();
                Shape devClip = (state.savedClip != null)
                        ? state.savedTransform.createTransformedShape(state.savedClip)
                        : null;
                parent.setTransform(new AffineTransform());
                parent.setClip(devClip);
                parent.setComposite(resolveComposite(state.layerXfermode, state.layerAlpha / 255.0f));
                parent.drawImage(layerImg, state.layerDevX, state.layerDevY, null);
                parent.setComposite(prevComp);
                parent.setTransform(state.savedTransform);
                parent.setClip(state.savedClip);
                markTargetMutated();
            }
        } else if (g2d != null) {
            g2d.setTransform(state.savedTransform);
            g2d.setClip(state.savedClip);
        }
    }

    public void restoreToCount(int saveCount) {
        if (saveCount < 1) {
            throw new IllegalArgumentException("saveCount must be >= 1");
        }
        while (getSaveCount() > saveCount) {
            restore();
        }
    }

    public void translate(float dx, float dy) {
        if (g2d != null && (dx != 0f || dy != 0f)) {
            g2d.translate(dx, dy);
        }
    }

    public void scale(float sx, float sy) {
        if (g2d != null && (sx != 1f || sy != 1f)) {
            g2d.scale(sx, sy);
        }
    }

    public final void scale(float sx, float sy, float px, float py) {
        if (g2d != null && (sx != 1f || sy != 1f)) {
            g2d.translate(px, py);
            g2d.scale(sx, sy);
            g2d.translate(-px, -py);
        }
    }

    public void rotate(float degrees) {
        if (g2d != null && degrees != 0f) {
            g2d.rotate(Math.toRadians(degrees));
        }
    }

    public final void rotate(float degrees, float px, float py) {
        if (g2d != null && degrees != 0f) {
            g2d.rotate(Math.toRadians(degrees), px, py);
        }
    }

    public void skew(float sx, float sy) {
        if (g2d != null && (sx != 0f || sy != 0f)) {
            g2d.shear(sx, sy);
        }
    }

    public void concat(Matrix matrix) {
        if (g2d != null && matrix != null && !matrix.isIdentity()) {
            g2d.transform(matrix.toAffineTransform());
        }
    }

    public void setMatrix(Matrix matrix) {
        if (g2d == null) return;
        g2d.setTransform(baseTransform);
        if (matrix != null && !matrix.isIdentity()) {
            g2d.transform(matrix.toAffineTransform());
        }
    }

    public void getMatrix(Matrix ctm) {
        if (ctm == null) return;
        if (g2d == null) {
            ctm.reset();
            return;
        }
        AffineTransform current = new AffineTransform(g2d.getTransform());
        try {
            AffineTransform invBase = baseTransform.createInverse();
            invBase.concatenate(current);
            ctm.fromAffineTransform(invBase);
        } catch (Exception e) {
            ctm.fromAffineTransform(current);
        }
    }

    public final Matrix getMatrix() {
        Matrix m = new Matrix();
        getMatrix(m);
        return m;
    }

    public boolean clipRect(float left, float top, float right, float bottom) {
        if (g2d == null) return false;
        g2d.clip(new Rectangle2D.Float(left, top, right - left, bottom - top));
        return hasNonEmptyClip();
    }

    public boolean clipRect(int left, int top, int right, int bottom) {
        return clipRect((float) left, (float) top, (float) right, (float) bottom);
    }

    public boolean clipRect(Rect rect) {
        return rect != null && clipRect(rect.left, rect.top, rect.right, rect.bottom);
    }

    public boolean clipRect(RectF rect) {
        return rect != null && clipRect(rect.left, rect.top, rect.right, rect.bottom);
    }

    public boolean clipPath(Path path) {
        if (g2d == null || path == null) return false;
        g2d.clip(path.toShape());
        return hasNonEmptyClip();
    }

    private boolean hasNonEmptyClip() {
        java.awt.Rectangle r = g2d.getClipBounds();
        return r == null || (!r.isEmpty());
    }

    public boolean getClipBounds(Rect bounds) {
        if (bounds == null || g2d == null) return false;
        java.awt.Rectangle r = g2d.getClipBounds();
        if (r == null) {
            bounds.set(0, 0, width, height);
            return width > 0 && height > 0;
        }
        bounds.set(r.x, r.y, r.x + r.width, r.y + r.height);
        return !bounds.isEmpty();
    }

    public final Rect getClipBounds() {
        Rect r = new Rect();
        getClipBounds(r);
        return r;
    }

    public void drawColor(int color) {
        drawColor(color, PorterDuff.Mode.SRC_OVER);
    }

    public void drawColor(int color, PorterDuff.Mode mode) {
        if (g2d == null) return;
        AffineTransform savedTx = g2d.getTransform();
        Shape savedClip = g2d.getClip();
        Composite savedComp = g2d.getComposite();
        Shape devClip = (savedClip != null) ? savedTx.createTransformedShape(savedClip) : null;

        g2d.setTransform(new AffineTransform());
        g2d.setClip(devClip);
        int rule = (mode != null) ? toAwtCompositeRule(mode) : AlphaComposite.SRC_OVER;
        g2d.setComposite(AlphaComposite.getInstance(rule, 1.0f));
        g2d.setPaint(new java.awt.Color(color, true));
        Shape viewport = baseTransform.createTransformedShape(
                new Rectangle2D.Float(0, 0, Math.max(1, width), Math.max(1, height)));
        g2d.fill(viewport);

        g2d.setComposite(savedComp);
        g2d.setTransform(savedTx);
        g2d.setClip(savedClip);
        markTargetMutated();
    }

    public void drawARGB(int a, int r, int g, int b) {
        drawColor(Color.argb(a, r, g, b));
    }

    public void drawRGB(int r, int g, int b) {
        drawColor(Color.rgb(r, g, b));
    }

    public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
        if (g2d == null || paint == null) return;
        applyPaintHintsAndComposite(paint, false);
        g2d.setPaint(resolveSolidOrShaderPaint(paint));
        g2d.setStroke(paint.toAwtStroke());
        g2d.draw(new Line2D.Float(startX, startY, stopX, stopY));
        markTargetMutated();
    }

    public void drawLines(float[] pts, Paint paint) {
        if (pts != null) {
            drawLines(pts, 0, pts.length, paint);
        }
    }

    public void drawLines(float[] pts, int offset, int count, Paint paint) {
        if (g2d == null || paint == null || pts == null) return;
        if (offset < 0 || count < 0 || offset + count > pts.length) {
            throw new IndexOutOfBoundsException();
        }
        applyPaintHintsAndComposite(paint, false);
        g2d.setPaint(resolveSolidOrShaderPaint(paint));
        g2d.setStroke(paint.toAwtStroke());
        int pairs = count / 4;
        for (int i = 0; i < pairs; i++) {
            int idx = offset + i * 4;
            g2d.draw(new Line2D.Float(pts[idx], pts[idx + 1], pts[idx + 2], pts[idx + 3]));
        }
        markTargetMutated();
    }

    public void drawPoint(float x, float y, Paint paint) {
        if (g2d == null || paint == null) return;
        float w = Math.max(1.0f, paint.getStrokeWidth());
        applyPaintHintsAndComposite(paint, false);
        g2d.setPaint(resolveSolidOrShaderPaint(paint));
        if (paint.getStrokeCap() == Paint.Cap.ROUND && w > 1.0f) {
            float r = w * 0.5f;
            g2d.fill(new Ellipse2D.Float(x - r, y - r, w, w));
        } else {
            float r = w * 0.5f;
            g2d.fill(new Rectangle2D.Float(x - r, y - r, w, w));
        }
        markTargetMutated();
    }

    public void drawPoints(float[] pts, Paint paint) {
        if (pts != null) drawPoints(pts, 0, pts.length, paint);
    }

    public void drawPoints(float[] pts, int offset, int count, Paint paint) {
        if (pts == null || paint == null) return;
        int pairs = count / 2;
        for (int i = 0; i < pairs; i++) {
            drawPoint(pts[offset + i * 2], pts[offset + i * 2 + 1], paint);
        }
    }

    public void drawRect(float left, float top, float right, float bottom, Paint paint) {
        if (g2d == null || paint == null) return;
        float x = Math.min(left, right);
        float y = Math.min(top, bottom);
        float w = Math.abs(right - left);
        float h = Math.abs(bottom - top);
        drawShape(new Rectangle2D.Float(x, y, w, h), paint);
    }

    public void drawRect(RectF rect, Paint paint) {
        if (rect != null) {
            drawRect(rect.left, rect.top, rect.right, rect.bottom, paint);
        }
    }

    public void drawRect(Rect r, Paint paint) {
        if (r != null) {
            drawRect(r.left, r.top, r.right, r.bottom, paint);
        }
    }

    public void drawRoundRect(RectF rect, float rx, float ry, Paint paint) {
        if (rect != null) {
            drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, rx, ry, paint);
        }
    }

    public void drawRoundRect(float left, float top, float right, float bottom,
                              float rx, float ry, Paint paint) {
        if (g2d == null || paint == null) return;
        float x = Math.min(left, right);
        float y = Math.min(top, bottom);
        float w = Math.abs(right - left);
        float h = Math.abs(bottom - top);
        drawShape(new RoundRectangle2D.Float(x, y, w, h, rx * 2.0f, ry * 2.0f), paint);
    }

    public void drawCircle(float cx, float cy, float radius, Paint paint) {
        if (g2d == null || paint == null || radius < 0f) return;
        drawShape(new Ellipse2D.Float(cx - radius, cy - radius, radius * 2.0f, radius * 2.0f), paint);
    }

    public void drawOval(RectF oval, Paint paint) {
        if (oval != null) {
            drawOval(oval.left, oval.top, oval.right, oval.bottom, paint);
        }
    }

    public void drawOval(float left, float top, float right, float bottom, Paint paint) {
        if (g2d == null || paint == null) return;
        float x = Math.min(left, right);
        float y = Math.min(top, bottom);
        float w = Math.abs(right - left);
        float h = Math.abs(bottom - top);
        drawShape(new Ellipse2D.Float(x, y, w, h), paint);
    }

    public void drawArc(RectF oval, float startAngle, float sweepAngle, boolean useCenter, Paint paint) {
        if (oval != null) {
            drawArc(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, useCenter, paint);
        }
    }

    public void drawArc(float left, float top, float right, float bottom,
                        float startAngle, float sweepAngle, boolean useCenter, Paint paint) {
        if (g2d == null || paint == null) return;
        float x = Math.min(left, right);
        float y = Math.min(top, bottom);
        float w = Math.abs(right - left);
        float h = Math.abs(bottom - top);
        int type = useCenter ? Arc2D.PIE : Arc2D.OPEN;
        // Negate angles: Android positive angles go CW in Y-down space; Java2D Arc2D goes CCW.
        drawShape(new Arc2D.Float(x, y, w, h, -startAngle, -sweepAngle, type), paint);
    }

    public void drawPath(Path path, Paint paint) {
        if (g2d == null || path == null || paint == null) return;
        drawShape(path.toShape(), paint);
    }

    public void drawBitmap(Bitmap bitmap, float left, float top, Paint paint) {
        if (g2d == null || bitmap == null || bitmap.isRecycled()) return;
        BufferedImage img = prepareBitmapImage(bitmap, paint);
        applyBitmapHintsAndComposite(paint);
        g2d.drawImage(img, AffineTransform.getTranslateInstance(left, top), null);
        markTargetMutated();
    }

    public void drawBitmap(Bitmap bitmap, Matrix matrix, Paint paint) {
        if (g2d == null || bitmap == null || bitmap.isRecycled()) return;
        BufferedImage img = prepareBitmapImage(bitmap, paint);
        applyBitmapHintsAndComposite(paint);
        AffineTransform tx = (matrix != null && !matrix.isIdentity())
                ? matrix.toAffineTransform()
                : new AffineTransform();
        g2d.drawImage(img, tx, null);
        markTargetMutated();
    }

    public void drawBitmap(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
        if (dst == null) return;
        drawBitmap(bitmap, src, new RectF(dst), paint);
    }

    public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
        if (g2d == null || bitmap == null || bitmap.isRecycled() || dst == null || dst.isEmpty()) return;
        BufferedImage img = prepareBitmapImage(bitmap, paint);
        applyBitmapHintsAndComposite(paint);

        int bw = img.getWidth();
        int bh = img.getHeight();
        int sx1 = (src != null) ? Math.max(0, src.left) : 0;
        int sy1 = (src != null) ? Math.max(0, src.top) : 0;
        int sx2 = (src != null) ? Math.min(bw, src.right) : bw;
        int sy2 = (src != null) ? Math.min(bh, src.bottom) : bh;
        int sw = sx2 - sx1;
        int sh = sy2 - sy1;
        if (sw <= 0 || sh <= 0) return;

        AffineTransform tx = new AffineTransform();
        tx.translate(dst.left, dst.top);
        tx.scale(dst.width() / (double) sw, dst.height() / (double) sh);
        if (sx1 != 0 || sy1 != 0) {
            tx.translate(-sx1, -sy1);
        }

        if (src == null || (sx1 == 0 && sy1 == 0 && sx2 == bw && sy2 == bh)) {
            g2d.drawImage(img, tx, null);
        } else {
            BufferedImage sub = img.getSubimage(sx1, sy1, sw, sh);
            AffineTransform subTx = new AffineTransform();
            subTx.translate(dst.left, dst.top);
            subTx.scale(dst.width() / (double) sw, dst.height() / (double) sh);
            g2d.drawImage(sub, subTx, null);
        }
        markTargetMutated();
    }

    public void drawText(String text, float x, float y, Paint paint) {
        if (text == null) return;
        drawText(text, 0, text.length(), x, y, paint);
    }

    public void drawText(String text, int start, int end, float x, float y, Paint paint) {
        if (g2d == null || text == null || paint == null) return;
        if (start < 0 || end > text.length() || start > end) {
            throw new IndexOutOfBoundsException();
        }
        if (start == end) return;
        String sub = text.substring(start, end);
        GlyphVector gv = paint.createGlyphVector(sub);
        float advance = (float) gv.getGlyphPosition(gv.getNumGlyphs()).getX();

        float drawX = x;
        Paint.Align align = paint.getTextAlign();
        if (align == Paint.Align.CENTER) {
            drawX -= advance * 0.5f;
        } else if (align == Paint.Align.RIGHT) {
            drawX -= advance;
        }

        // Always render via GlyphVector.getOutline so Style.STROKE (and FILL_AND_STROKE)
        // respects strokeWidth/Cap/Join identically to Android Skia, and Style.FILL aligns subpixel-exact.
        Shape outline = gv.getOutline(drawX, y);
        drawShape(outline, paint);

        if (paint.isUnderlineText() || paint.isStrikeThruText()) {
            float strokeW = Math.max(1.0f, paint.getTextSize() * 0.06f);
            applyPaintHintsAndComposite(paint, false);
            g2d.setPaint(resolveSolidOrShaderPaint(paint));
            g2d.setStroke(new BasicStroke(strokeW));
            if (paint.isUnderlineText()) {
                float uy = y + strokeW * 1.5f;
                g2d.draw(new Line2D.Float(drawX, uy, drawX + advance, uy));
            }
            if (paint.isStrikeThruText()) {
                float sy = y - paint.getTextSize() * 0.3f;
                g2d.draw(new Line2D.Float(drawX, sy, drawX + advance, sy));
            }
            markTargetMutated();
        }
    }

    public void drawText(CharSequence text, int start, int end, float x, float y, Paint paint) {
        if (text == null) return;
        drawText(text.subSequence(start, end).toString(), x, y, paint);
    }

    public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
        if (text == null) return;
        if (index < 0 || count < 0 || index + count > text.length) {
            throw new IndexOutOfBoundsException();
        }
        if (count == 0) return;
        drawText(new String(text, index, count), x, y, paint);
    }

    private void drawShape(Shape shape, Paint paint) {
        applyPaintHintsAndComposite(paint, true);
        g2d.setPaint(resolveSolidOrShaderPaint(paint));

        Paint.Style style = paint.getStyle();
        if (style == Paint.Style.FILL || style == Paint.Style.FILL_AND_STROKE) {
            g2d.fill(shape);
        }
        if (style == Paint.Style.STROKE || style == Paint.Style.FILL_AND_STROKE) {
            g2d.setStroke(paint.toAwtStroke());
            g2d.draw(shape);
        }
        markTargetMutated();
    }

    private java.awt.Paint resolveSolidOrShaderPaint(Paint paint) {
        Shader shader = paint.getShader();
        if (shader instanceof BitmapShader bs) {
            return bs.toAwtPaint(paint.getColorFilter(), paint.isFilterBitmap());
        }
        int argb = paint.getColor();
        ColorFilter cf = paint.getColorFilter();
        if (cf != null) {
            argb = cf.filterColor(argb);
        }
        return new java.awt.Color(argb, true);
    }

    private BufferedImage prepareBitmapImage(Bitmap bitmap, Paint paint) {
        ColorFilter cf = (paint != null) ? paint.getColorFilter() : null;
        return BitmapFilterCache.getFiltered(bitmap, cf);
    }

    private void applyPaintHintsAndComposite(Paint paint, boolean shapeDraw) {
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                paint.isAntiAlias() ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                paint.isFilterBitmap() ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                                       : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Solid color already encodes paint alpha in Color(argb, true); only shaders need alpha multiplier.
        float alpha = (paint.getShader() != null) ? (paint.getAlpha() / 255.0f) : 1.0f;
        g2d.setComposite(resolveComposite(paint.getXfermode(), alpha));
    }

    private void applyBitmapHintsAndComposite(Paint paint) {
        boolean aa = paint != null && paint.isAntiAlias();
        boolean filter = paint != null && paint.isFilterBitmap();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                aa ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                filter ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                       : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        float alpha = (paint != null) ? (paint.getAlpha() / 255.0f) : 1.0f;
        Xfermode xf = (paint != null) ? paint.getXfermode() : null;
        g2d.setComposite(resolveComposite(xf, alpha));
    }

    private static Composite resolveComposite(Xfermode xf, float alpha) {
        float a = Math.max(0.0f, Math.min(1.0f, alpha));
        if (xf instanceof PorterDuffXfermode pd) {
            return pd.toAwtComposite(a);
        }
        return AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a);
    }

    private static int toAwtCompositeRule(PorterDuff.Mode mode) {
        return switch (mode) {
            case CLEAR -> AlphaComposite.CLEAR;
            case SRC -> AlphaComposite.SRC;
            case DST -> AlphaComposite.DST;
            case DST_OVER -> AlphaComposite.DST_OVER;
            case SRC_IN -> AlphaComposite.SRC_IN;
            case DST_IN -> AlphaComposite.DST_IN;
            case SRC_OUT -> AlphaComposite.SRC_OUT;
            case DST_OUT -> AlphaComposite.DST_OUT;
            case SRC_ATOP -> AlphaComposite.SRC_ATOP;
            case DST_ATOP -> AlphaComposite.DST_ATOP;
            case XOR -> AlphaComposite.XOR;
            default -> AlphaComposite.SRC_OVER;
        };
    }

    private void markTargetMutated() {
        if (targetBitmap != null && saveStack.stream().noneMatch(s -> s.layerImage != null)) {
            targetBitmap.internalMarkMutated();
        }
    }

    /** Internal accessor for tests or host integrations. */
    public Graphics2D internalGetGraphics2D() {
        return g2d;
    }
}
