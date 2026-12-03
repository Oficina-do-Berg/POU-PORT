package android.view;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import pou.pc.core.PouRuntimeConfig;

/**
 * Android View base class holding ID, layout params, visibility, padding, background,
 * click/UI-visibility listeners, and UI-thread posting.
 */
public class View {
    public static final int VISIBLE = 0;
    public static final int INVISIBLE = 4;
    public static final int GONE = 8;
    public static final int NO_ID = -1;

    public interface OnClickListener {
        void onClick(View v);
    }

    public interface OnSystemUiVisibilityChangeListener {
        void onSystemUiVisibilityChange(int visibility);
    }

    private Context context;
    private int id = NO_ID;
    private ViewParent parent;
    private ViewGroup.LayoutParams layoutParams;
    private int visibility = VISIBLE;
    private boolean clickable;
    private boolean focusable;
    private float elevation;
    private int paddingLeft;
    private int paddingTop;
    private int paddingRight;
    private int paddingBottom;
    private int systemUiVisibility;
    private Drawable background;
    private OnClickListener onClickListener;
    private OnSystemUiVisibilityChangeListener systemUiVisibilityChangeListener;

    public View() {}

    public View(Context context) {
        this.context = context;
    }

    public Context getContext() {
        return context;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    void setParent(ViewParent parent) {
        this.parent = parent;
    }

    public ViewParent getParent() {
        return parent;
    }

    public View findViewById(int id) {
        return (id != NO_ID && this.id == id) ? this : null;
    }

    public boolean post(Runnable action) {
        if (action == null) {
            return false;
        }
        PouRuntimeConfig cfg = context != null ? context.getRuntimeConfig() : PouRuntimeConfig.getDefault();
        cfg.postToUiThread(action);
        return true;
    }

    public void setLayoutParams(ViewGroup.LayoutParams params) {
        this.layoutParams = params;
    }

    public ViewGroup.LayoutParams getLayoutParams() {
        return layoutParams;
    }

    public void setVisibility(int visibility) {
        this.visibility = visibility;
    }

    public int getVisibility() {
        return visibility;
    }

    public void setClickable(boolean clickable) {
        this.clickable = clickable;
    }

    public boolean isClickable() {
        return clickable;
    }

    public void setFocusable(boolean focusable) {
        this.focusable = focusable;
    }

    public boolean isFocusable() {
        return focusable;
    }

    public void setElevation(float elevation) {
        this.elevation = elevation;
    }

    public float getElevation() {
        return elevation;
    }

    public void setPadding(int left, int top, int right, int bottom) {
        this.paddingLeft = left;
        this.paddingTop = top;
        this.paddingRight = right;
        this.paddingBottom = bottom;
    }

    public int getPaddingLeft() { return paddingLeft; }
    public int getPaddingTop() { return paddingTop; }
    public int getPaddingRight() { return paddingRight; }
    public int getPaddingBottom() { return paddingBottom; }

    public void setBackground(Drawable background) {
        this.background = background;
    }

    public void setBackgroundColor(int color) {
        this.background = new ColorDrawable(color);
    }

    public Drawable getBackground() {
        return background;
    }

    public void setOnClickListener(OnClickListener l) {
        this.onClickListener = l;
        if (l != null) {
            this.clickable = true;
        }
    }

    public OnClickListener getOnClickListener() {
        return onClickListener;
    }

    public boolean performClick() {
        OnClickListener listener = this.onClickListener;
        if (listener != null) {
            listener.onClick(this);
            return true;
        }
        return false;
    }

    public void setOnSystemUiVisibilityChangeListener(OnSystemUiVisibilityChangeListener l) {
        this.systemUiVisibilityChangeListener = l;
    }

    public void setSystemUiVisibility(int visibility) {
        this.systemUiVisibility = visibility;
        if (systemUiVisibilityChangeListener != null) {
            systemUiVisibilityChangeListener.onSystemUiVisibilityChange(visibility);
        }
    }

    public int getSystemUiVisibility() {
        return systemUiVisibility;
    }
}
