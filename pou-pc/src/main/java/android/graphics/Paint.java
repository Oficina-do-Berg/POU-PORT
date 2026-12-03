package android.graphics;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;

/**
 * Styling, color, stroke, shader, and text metrics configuration compatible with {@code android.graphics.Paint}.
 */
public class Paint {

    public static final int ANTI_ALIAS_FLAG = 0x01;
    public static final int FILTER_BITMAP_FLAG = 0x02;
    public static final int DITHER_FLAG = 0x04;
    public static final int UNDERLINE_TEXT_FLAG = 0x08;
    public static final int STRIKE_THRU_TEXT_FLAG = 0x10;
    public static final int FAKE_BOLD_TEXT_FLAG = 0x20;
    public static final int LINEAR_TEXT_FLAG = 0x40;
    public static final int SUBPIXEL_TEXT_FLAG = 0x80;
    public static final int DEV_KERN_TEXT_FLAG = 0x100;
    public static final int EMBEDDED_BITMAP_TEXT_FLAG = 0x400;

    public enum Style {
        FILL,
        STROKE,
        FILL_AND_STROKE
    }

    public enum Cap {
        BUTT,
        ROUND,
        SQUARE
    }

    public enum Join {
        MITER,
        ROUND,
        BEVEL
    }

    public enum Align {
        LEFT,
        CENTER,
        RIGHT
    }

    public static class FontMetrics {
        public float top;
        public float ascent;
        public float descent;
        public float bottom;
        public float leading;
    }

    public static class FontMetricsInt {
        public int top;
        public int ascent;
        public int descent;
        public int bottom;
        public int leading;

        @Override
        public String toString() {
            return "FontMetricsInt: top=" + top + " ascent=" + ascent
                    + " descent=" + descent + " bottom=" + bottom + " leading=" + leading;
        }
    }

    private int flags;
    private int color;
    private Style style;
    private float strokeWidth;
    private Cap strokeCap;
    private Join strokeJoin;
    private float strokeMiter;
    private Shader shader;
    private ColorFilter colorFilter;
    private Xfermode xfermode;
    private Typeface typeface;
    private float textSize;
    private Align textAlign;
    private float textScaleX;
    private float textSkewX;
    private float letterSpacing;

    public Paint() {
        this(0);
    }

    public Paint(int flags) {
        reset();
        this.flags = flags;
    }

    public Paint(Paint paint) {
        if (paint == null) {
            reset();
        } else {
            set(paint);
        }
    }

    public void reset() {
        flags = 0;
        color = Color.BLACK;
        style = Style.FILL;
        strokeWidth = 0.0f;
        strokeCap = Cap.BUTT;
        strokeJoin = Join.MITER;
        strokeMiter = 4.0f;
        shader = null;
        colorFilter = null;
        xfermode = null;
        typeface = Typeface.DEFAULT;
        textSize = 12.0f;
        textAlign = Align.LEFT;
        textScaleX = 1.0f;
        textSkewX = 0.0f;
        letterSpacing = 0.0f;
    }

    public void set(Paint src) {
        if (this == src || src == null) return;
        this.flags = src.flags;
        this.color = src.color;
        this.style = src.style;
        this.strokeWidth = src.strokeWidth;
        this.strokeCap = src.strokeCap;
        this.strokeJoin = src.strokeJoin;
        this.strokeMiter = src.strokeMiter;
        this.shader = src.shader;
        this.colorFilter = src.colorFilter;
        this.xfermode = src.xfermode;
        this.typeface = src.typeface;
        this.textSize = src.textSize;
        this.textAlign = src.textAlign;
        this.textScaleX = src.textScaleX;
        this.textSkewX = src.textSkewX;
        this.letterSpacing = src.letterSpacing;
    }

    public int getFlags() {
        return flags;
    }

    public void setFlags(int flags) {
        this.flags = flags;
    }

    public boolean isAntiAlias() {
        return (flags & ANTI_ALIAS_FLAG) != 0;
    }

    public void setAntiAlias(boolean aa) {
        if (aa) flags |= ANTI_ALIAS_FLAG;
        else flags &= ~ANTI_ALIAS_FLAG;
    }

    public boolean isFilterBitmap() {
        return (flags & FILTER_BITMAP_FLAG) != 0;
    }

    public void setFilterBitmap(boolean filter) {
        if (filter) flags |= FILTER_BITMAP_FLAG;
        else flags &= ~FILTER_BITMAP_FLAG;
    }

    public boolean isDither() {
        return (flags & DITHER_FLAG) != 0;
    }

    public void setDither(boolean dither) {
        if (dither) flags |= DITHER_FLAG;
        else flags &= ~DITHER_FLAG;
    }

    public boolean isFakeBoldText() {
        return (flags & FAKE_BOLD_TEXT_FLAG) != 0;
    }

    public void setFakeBoldText(boolean fakeBoldText) {
        if (fakeBoldText) flags |= FAKE_BOLD_TEXT_FLAG;
        else flags &= ~FAKE_BOLD_TEXT_FLAG;
    }

    public boolean isUnderlineText() {
        return (flags & UNDERLINE_TEXT_FLAG) != 0;
    }

    public void setUnderlineText(boolean underlineText) {
        if (underlineText) flags |= UNDERLINE_TEXT_FLAG;
        else flags &= ~UNDERLINE_TEXT_FLAG;
    }

    public boolean isStrikeThruText() {
        return (flags & STRIKE_THRU_TEXT_FLAG) != 0;
    }

    public void setStrikeThruText(boolean strikeThruText) {
        if (strikeThruText) flags |= STRIKE_THRU_TEXT_FLAG;
        else flags &= ~STRIKE_THRU_TEXT_FLAG;
    }

    public int getColor() {
        return color;
    }

    public void setColor(int color) {
        this.color = color;
    }

    public int getAlpha() {
        return (color >>> 24) & 0xFF;
    }

    public void setAlpha(int a) {
        this.color = (this.color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public void setARGB(int a, int r, int g, int b) {
        setColor(Color.argb(a, r, g, b));
    }

    public Style getStyle() {
        return style;
    }

    public void setStyle(Style style) {
        this.style = (style != null) ? style : Style.FILL;
    }

    public float getStrokeWidth() {
        return strokeWidth;
    }

    public void setStrokeWidth(float width) {
        this.strokeWidth = Math.max(0.0f, width);
    }

    public Cap getStrokeCap() {
        return strokeCap;
    }

    public void setStrokeCap(Cap cap) {
        this.strokeCap = (cap != null) ? cap : Cap.BUTT;
    }

    public Join getStrokeJoin() {
        return strokeJoin;
    }

    public void setStrokeJoin(Join join) {
        this.strokeJoin = (join != null) ? join : Join.MITER;
    }

    public float getStrokeMiter() {
        return strokeMiter;
    }

    public void setStrokeMiter(float miter) {
        if (miter >= 0.0f) {
            this.strokeMiter = miter;
        }
    }

    public Shader getShader() {
        return shader;
    }

    public Shader setShader(Shader shader) {
        this.shader = shader;
        return shader;
    }

    public ColorFilter getColorFilter() {
        return colorFilter;
    }

    public ColorFilter setColorFilter(ColorFilter filter) {
        this.colorFilter = filter;
        return filter;
    }

    public Xfermode getXfermode() {
        return xfermode;
    }

    public Xfermode setXfermode(Xfermode xfermode) {
        this.xfermode = xfermode;
        return xfermode;
    }

    public Typeface getTypeface() {
        return typeface;
    }

    public Typeface setTypeface(Typeface typeface) {
        this.typeface = (typeface != null) ? typeface : Typeface.DEFAULT;
        return this.typeface;
    }

    public float getTextSize() {
        return textSize;
    }

    public void setTextSize(float textSize) {
        if (textSize >= 0.0f) {
            this.textSize = textSize;
        }
    }

    public Align getTextAlign() {
        return textAlign;
    }

    public void setTextAlign(Align align) {
        this.textAlign = (align != null) ? align : Align.LEFT;
    }

    public float getTextScaleX() {
        return textScaleX;
    }

    public void setTextScaleX(float scaleX) {
        this.textScaleX = scaleX;
    }

    public float getTextSkewX() {
        return textSkewX;
    }

    public void setTextSkewX(float skewX) {
        this.textSkewX = skewX;
    }

    public float getLetterSpacing() {
        return letterSpacing;
    }

    public void setLetterSpacing(float letterSpacing) {
        this.letterSpacing = letterSpacing;
    }

    public float measureText(String text) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        return measureText(text, 0, text.length());
    }

    public float measureText(String text, int start, int end) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        if (start < 0 || end > text.length() || start > end) {
            throw new IndexOutOfBoundsException();
        }
        if (start == end) return 0.0f;
        GlyphVector gv = createGlyphVector(text.substring(start, end));
        return (float) gv.getGlyphPosition(gv.getNumGlyphs()).getX();
    }

    public float measureText(CharSequence text, int start, int end) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        return measureText(text.subSequence(start, end).toString());
    }

    public float measureText(char[] text, int index, int count) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        if (index < 0 || count < 0 || index + count > text.length) {
            throw new IndexOutOfBoundsException();
        }
        if (count == 0) return 0.0f;
        return measureText(new String(text, index, count));
    }

    public int getTextWidths(String text, float[] widths) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        return getTextWidths(text, 0, text.length(), widths);
    }

    public int getTextWidths(String text, int start, int end, float[] widths) {
        if (text == null || widths == null) throw new IllegalArgumentException("text and widths cannot be null");
        if (start < 0 || end > text.length() || start > end) {
            throw new IndexOutOfBoundsException();
        }
        int len = end - start;
        if (widths.length < len) {
            throw new ArrayIndexOutOfBoundsException();
        }
        if (len == 0) return 0;
        String sub = text.substring(start, end);
        GlyphVector gv = createGlyphVector(sub);
        int numGlyphs = gv.getNumGlyphs();
        int count = Math.min(len, numGlyphs);
        for (int i = 0; i < count; i++) {
            widths[i] = gv.getGlyphMetrics(i).getAdvanceX();
        }
        for (int i = count; i < len; i++) {
            widths[i] = 0.0f;
        }
        return len;
    }

    public int getTextWidths(CharSequence text, int start, int end, float[] widths) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        return getTextWidths(text.subSequence(start, end).toString(), widths);
    }

    public int getTextWidths(char[] text, int index, int count, float[] widths) {
        if (text == null) throw new IllegalArgumentException("text cannot be null");
        return getTextWidths(new String(text, index, count), widths);
    }

    public void getTextBounds(String text, int start, int end, Rect bounds) {
        if (text == null || bounds == null) {
            throw new NullPointerException("text and bounds must not be null");
        }
        if ((start | end | (end - start) | (text.length() - end)) < 0) {
            throw new IndexOutOfBoundsException();
        }
        if (start == end) {
            bounds.set(0, 0, 0, 0);
            return;
        }
        GlyphVector gv = createGlyphVector(text.substring(start, end));
        Rectangle2D vb = gv.getVisualBounds();
        if (vb.isEmpty()) {
            // Whitespace-only strings have empty visual bounds; use advance width on baseline
            float adv = (float) gv.getGlyphPosition(gv.getNumGlyphs()).getX();
            bounds.set(0, 0, Math.round(adv), 0);
            return;
        }
        bounds.set(
                (int) Math.floor(vb.getMinX()),
                (int) Math.floor(vb.getMinY()),
                (int) Math.ceil(vb.getMaxX()),
                (int) Math.ceil(vb.getMaxY())
        );
    }

    public void getTextBounds(char[] text, int index, int count, Rect bounds) {
        if (text == null || bounds == null) {
            throw new NullPointerException("text and bounds must not be null");
        }
        if ((index | count | (index + count) | (text.length - (index + count))) < 0) {
            throw new IndexOutOfBoundsException();
        }
        getTextBounds(new String(text, index, count), 0, count, bounds);
    }

    public float getFontMetrics(FontMetrics metrics) {
        Font font = getEffectiveAwtFont();
        FontRenderContext frc = getFontRenderContext();
        LineMetrics lm = font.getLineMetrics("Ag", frc);
        float ascent = -lm.getAscent();
        float descent = lm.getDescent();
        float leading = lm.getLeading();
        float top = ascent * 1.15f;
        float bottom = descent * 1.15f;
        if (metrics != null) {
            metrics.top = top;
            metrics.ascent = ascent;
            metrics.descent = descent;
            metrics.bottom = bottom;
            metrics.leading = leading;
        }
        return descent - ascent + leading;
    }

    public FontMetrics getFontMetrics() {
        FontMetrics fm = new FontMetrics();
        getFontMetrics(fm);
        return fm;
    }

    public int getFontMetricsInt(FontMetricsInt fmi) {
        FontMetrics fm = getFontMetrics();
        int top = (int) Math.floor(fm.top);
        int ascent = (int) Math.round(fm.ascent);
        int descent = (int) Math.round(fm.descent);
        int bottom = (int) Math.ceil(fm.bottom);
        int leading = (int) Math.round(fm.leading);
        if (fmi != null) {
            fmi.top = top;
            fmi.ascent = ascent;
            fmi.descent = descent;
            fmi.bottom = bottom;
            fmi.leading = leading;
        }
        return descent - ascent + leading;
    }

    public FontMetricsInt getFontMetricsInt() {
        FontMetricsInt fmi = new FontMetricsInt();
        getFontMetricsInt(fmi);
        return fmi;
    }

    FontRenderContext getFontRenderContext() {
        return new FontRenderContext(null, isAntiAlias(), true);
    }

    Font getEffectiveAwtFont() {
        Typeface tf = (typeface != null) ? typeface : Typeface.DEFAULT;
        if (isFakeBoldText() && !tf.isBold()) {
            tf = Typeface.create(tf, tf.getStyle() | Typeface.BOLD);
        }
        Font font = tf.getAwtFont(Math.max(0.01f, textSize));
        if (textScaleX != 1.0f || textSkewX != 0.0f) {
            AffineTransform tx = new AffineTransform();
            tx.scale(textScaleX, 1.0);
            if (textSkewX != 0.0f) {
                tx.shear(-textSkewX, 0.0);
            }
            font = font.deriveFont(tx);
        }
        return font;
    }

    GlyphVector createGlyphVector(String text) {
        return getEffectiveAwtFont().createGlyphVector(getFontRenderContext(), text);
    }

    BasicStroke toAwtStroke() {
        int cap = switch (strokeCap) {
            case ROUND -> BasicStroke.CAP_ROUND;
            case SQUARE -> BasicStroke.CAP_SQUARE;
            default -> BasicStroke.CAP_BUTT;
        };
        int join = switch (strokeJoin) {
            case ROUND -> BasicStroke.JOIN_ROUND;
            case BEVEL -> BasicStroke.JOIN_BEVEL;
            default -> BasicStroke.JOIN_MITER;
        };
        float miter = Math.max(1.0f, strokeMiter);
        return new BasicStroke(strokeWidth, cap, join, miter);
    }
}
