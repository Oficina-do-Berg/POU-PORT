package android.graphics.drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import java.util.Arrays;

/**
 * Base drawable abstraction compatible with {@code android.graphics.drawable.Drawable}.
 */
public abstract class Drawable {

    public interface Callback {
        void invalidateDrawable(Drawable who);
        void scheduleDrawable(Drawable who, Runnable what, long when);
        void unscheduleDrawable(Drawable who, Runnable what);
    }

    public abstract static class ConstantState {
        public abstract Drawable newDrawable();
        public int getChangingConfigurations() {
            return 0;
        }
    }

    private final Rect mBounds = new Rect();
    private int[] mStateSet = new int[0];
    private int mLevel = 0;
    private boolean mVisible = true;
    private int mChangingConfigurations = 0;
    private Callback mCallback = null;

    public abstract void draw(Canvas canvas);

    public void setBounds(int left, int top, int right, int bottom) {
        if (mBounds.left != left || mBounds.top != top || mBounds.right != right || mBounds.bottom != bottom) {
            mBounds.set(left, top, right, bottom);
            onBoundsChange(mBounds);
        }
    }

    public void setBounds(Rect bounds) {
        if (bounds != null) {
            setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom);
        }
    }

    public final Rect getBounds() {
        return mBounds;
    }

    public final Rect copyBounds() {
        return new Rect(mBounds);
    }

    public final void copyBounds(Rect bounds) {
        bounds.set(mBounds);
    }

    protected void onBoundsChange(Rect bounds) {}

    public int getIntrinsicWidth() {
        return -1;
    }

    public int getIntrinsicHeight() {
        return -1;
    }

    public int getMinimumWidth() {
        int intrinsic = getIntrinsicWidth();
        return Math.max(intrinsic, 0);
    }

    public int getMinimumHeight() {
        int intrinsic = getIntrinsicHeight();
        return Math.max(intrinsic, 0);
    }

    public abstract void setAlpha(int alpha);

    public int getAlpha() {
        return 0xFF;
    }

    public abstract void setColorFilter(ColorFilter colorFilter);

    public void setColorFilter(int color, PorterDuff.Mode mode) {
        setColorFilter(new PorterDuffColorFilter(color, mode));
    }

    public void clearColorFilter() {
        setColorFilter(null);
    }

    public void setTint(int tintColor) {
        setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));
    }

    public void setTintMode(PorterDuff.Mode tintMode) {}

    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    public boolean getPadding(Rect padding) {
        if (padding != null) {
            padding.set(0, 0, 0, 0);
        }
        return false;
    }

    public boolean isStateful() {
        return false;
    }

    public boolean setState(int[] stateSet) {
        if (stateSet == null) return false;
        if (!Arrays.equals(mStateSet, stateSet)) {
            mStateSet = stateSet.clone();
            return onStateChange(mStateSet);
        }
        return false;
    }

    public int[] getState() {
        return mStateSet;
    }

    protected boolean onStateChange(int[] state) {
        return false;
    }

    public final boolean setLevel(int level) {
        if (mLevel != level) {
            mLevel = level;
            return onLevelChange(level);
        }
        return false;
    }

    public final int getLevel() {
        return mLevel;
    }

    protected boolean onLevelChange(int level) {
        return false;
    }

    public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = mVisible != visible;
        mVisible = visible;
        return changed;
    }

    public final boolean isVisible() {
        return mVisible;
    }

    public Drawable mutate() {
        return this;
    }

    public void jumpToCurrentState() {}

    public int getChangingConfigurations() {
        return mChangingConfigurations;
    }

    public void setChangingConfigurations(int configs) {
        mChangingConfigurations = configs;
    }

    public ConstantState getConstantState() {
        return null;
    }

    public final void setCallback(Callback cb) {
        mCallback = cb;
    }

    public Callback getCallback() {
        return mCallback;
    }

    public void invalidateSelf() {
        if (mCallback != null) {
            mCallback.invalidateDrawable(this);
        }
    }

    public void scheduleSelf(Runnable what, long when) {
        if (mCallback != null) {
            mCallback.scheduleDrawable(this, what, when);
        }
    }

    public void unscheduleSelf(Runnable what) {
        if (mCallback != null) {
            mCallback.unscheduleDrawable(this, what);
        }
    }
}
