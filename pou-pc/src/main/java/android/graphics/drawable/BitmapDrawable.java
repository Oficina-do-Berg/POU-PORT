package android.graphics.drawable;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;

/**
 * Drawable wrapping a {@link Bitmap}, compatible with {@code android.graphics.drawable.BitmapDrawable}.
 */
public class BitmapDrawable extends Drawable {
    private Bitmap bitmap;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Shader.TileMode tileModeX;
    private Shader.TileMode tileModeY;

    public BitmapDrawable() {
        this.bitmap = null;
    }

    public BitmapDrawable(Bitmap bitmap) {
        setBitmap(bitmap);
    }

    public final Bitmap getBitmap() {
        return bitmap;
    }

    public void setBitmap(Bitmap bitmap) {
        this.bitmap = bitmap;
        if (bitmap != null && getBounds().isEmpty()) {
            setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        }
        rebuildShader();
    }

    public final Paint getPaint() {
        return paint;
    }

    public void setAntiAlias(boolean aa) {
        paint.setAntiAlias(aa);
    }

    public void setFilterBitmap(boolean filter) {
        paint.setFilterBitmap(filter);
    }

    public void setTileModeX(Shader.TileMode mode) {
        setTileModeXY(mode, tileModeY);
    }

    public void setTileModeY(Shader.TileMode mode) {
        setTileModeXY(tileModeX, mode);
    }

    public void setTileModeXY(Shader.TileMode xmode, Shader.TileMode ymode) {
        this.tileModeX = xmode;
        this.tileModeY = ymode;
        rebuildShader();
    }

    private void rebuildShader() {
        if (bitmap != null && (tileModeX != null || tileModeY != null)) {
            Shader.TileMode tx = (tileModeX != null) ? tileModeX : Shader.TileMode.CLAMP;
            Shader.TileMode ty = (tileModeY != null) ? tileModeY : Shader.TileMode.CLAMP;
            paint.setShader(new BitmapShader(bitmap, tx, ty));
        } else {
            paint.setShader(null);
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (bitmap == null || bitmap.isRecycled()) return;
        Rect bounds = getBounds();
        if (paint.getShader() != null) {
            canvas.drawRect(bounds, paint);
        } else {
            canvas.drawBitmap(bitmap, null, bounds, paint);
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return (bitmap != null) ? bitmap.getWidth() : -1;
    }

    @Override
    public int getIntrinsicHeight() {
        return (bitmap != null) ? bitmap.getHeight() : -1;
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public int getAlpha() {
        return paint.getAlpha();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        if (bitmap == null || bitmap.hasAlpha() || paint.getAlpha() < 255) {
            return PixelFormat.TRANSLUCENT;
        }
        return PixelFormat.OPAQUE;
    }
}
