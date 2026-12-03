package android.graphics.drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;

/**
 * Shape and rounded-rect drawable compatible with {@code android.graphics.drawable.GradientDrawable}.
 */
public class GradientDrawable extends Drawable {

    public static final int RECTANGLE = 0;
    public static final int OVAL = 1;
    public static final int LINE = 2;
    public static final int RING = 3;

    public enum Orientation {
        TOP_BOTTOM,
        TR_BL,
        RIGHT_LEFT,
        BR_TL,
        BOTTOM_TOP,
        BL_TR,
        LEFT_RIGHT,
        TL_BR
    }

    private int shape = RECTANGLE;
    private int fillColor = 0;
    private boolean hasFill = false;
    private float cornerRadius = 0.0f;
    private int strokeWidth = 0;
    private int strokeColor = 0;
    private int alpha = 0xFF;
    private int intrinsicWidth = -1;
    private int intrinsicHeight = -1;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GradientDrawable() {
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public GradientDrawable(Orientation orientation, int[] colors) {
        this();
        if (colors != null && colors.length > 0) {
            setColor(colors[0]);
        }
    }

    public void setShape(int shape) {
        this.shape = shape;
    }

    public int getShape() {
        return shape;
    }

    public void setColor(int argb) {
        this.fillColor = argb;
        this.hasFill = true;
    }

    public void setColors(int[] colors) {
        if (colors != null && colors.length > 0) {
            setColor(colors[0]);
        }
    }

    public void setCornerRadius(float radius) {
        this.cornerRadius = Math.max(0.0f, radius);
    }

    public float getCornerRadius() {
        return cornerRadius;
    }

    public void setCornerRadii(float[] radii) {
        if (radii != null && radii.length > 0) {
            this.cornerRadius = Math.max(0.0f, radii[0]);
        }
    }

    public void setStroke(int width, int color) {
        this.strokeWidth = Math.max(0, width);
        this.strokeColor = color;
    }

    public void setSize(int width, int height) {
        this.intrinsicWidth = width;
        this.intrinsicHeight = height;
    }

    @Override
    public int getIntrinsicWidth() {
        return intrinsicWidth;
    }

    @Override
    public int getIntrinsicHeight() {
        return intrinsicHeight;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        RectF rf = new RectF(bounds);

        if (hasFill) {
            int effA = (((fillColor >>> 24) & 0xFF) * alpha) / 255;
            fillPaint.setColor((fillColor & 0x00FFFFFF) | (effA << 24));
            if (shape == OVAL) {
                canvas.drawOval(rf, fillPaint);
            } else if (cornerRadius > 0.0f) {
                canvas.drawRoundRect(rf, cornerRadius, cornerRadius, fillPaint);
            } else {
                canvas.drawRect(rf, fillPaint);
            }
        }

        if (strokeWidth > 0) {
            int effA = (((strokeColor >>> 24) & 0xFF) * alpha) / 255;
            strokePaint.setColor((strokeColor & 0x00FFFFFF) | (effA << 24));
            strokePaint.setStrokeWidth(strokeWidth);
            if (shape == OVAL) {
                canvas.drawOval(rf, strokePaint);
            } else if (cornerRadius > 0.0f) {
                canvas.drawRoundRect(rf, cornerRadius, cornerRadius, strokePaint);
            } else {
                canvas.drawRect(rf, strokePaint);
            }
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        strokePaint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
