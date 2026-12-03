package android.graphics.drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;

/**
 * Solid-color drawable compatible with {@code android.graphics.drawable.ColorDrawable}.
 */
public class ColorDrawable extends Drawable {
    private int baseColor;
    private int alpha = 0xFF;
    private final Paint paint = new Paint();

    public ColorDrawable() {
        this(0);
    }

    public ColorDrawable(int color) {
        setColor(color);
    }

    public int getColor() {
        return computeEffectiveColor();
    }

    public void setColor(int color) {
        this.baseColor = color;
        this.alpha = (color >>> 24) & 0xFF;
        paint.setColor(color);
    }

    private int computeEffectiveColor() {
        int baseA = (baseColor >>> 24) & 0xFF;
        int effA = (baseA * alpha) / 255;
        return (baseColor & 0x00FFFFFF) | (effA << 24);
    }

    @Override
    public void draw(Canvas canvas) {
        int eff = computeEffectiveColor();
        if ((eff >>> 24) != 0 || paint.getColorFilter() != null) {
            paint.setColor(eff);
            Rect bounds = getBounds();
            if (!bounds.isEmpty()) {
                canvas.drawRect(bounds, paint);
            } else {
                canvas.drawColor(eff);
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
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        int a = computeEffectiveColor() >>> 24;
        if (a == 0xFF) return PixelFormat.OPAQUE;
        if (a == 0) return PixelFormat.TRANSPARENT;
        return PixelFormat.TRANSLUCENT;
    }
}
