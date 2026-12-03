package android.view;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.FrameLayout;

/** Android Window shim holding decor view, flags, and background drawable. */
public class Window {
    private View decorView;
    private int flags;
    private Drawable backgroundDrawable;

    public Window() {
        this.decorView = new View();
    }

    public Window(Context context) {
        this.decorView = new FrameLayout(context);
    }

    public View getDecorView() {
        if (decorView == null) {
            decorView = new View();
        }
        return decorView;
    }

    public void setDecorView(View decorView) {
        if (decorView != null) {
            this.decorView = decorView;
        }
    }

    public void setFlags(int flags, int mask) {
        this.flags = (this.flags & ~mask) | (flags & mask);
    }

    public void clearFlags(int flags) {
        this.flags &= ~flags;
    }

    public int getFlags() {
        return flags;
    }

    public void setBackgroundDrawable(Drawable drawable) {
        this.backgroundDrawable = drawable;
    }

    public Drawable getBackgroundDrawable() {
        return backgroundDrawable;
    }
}
