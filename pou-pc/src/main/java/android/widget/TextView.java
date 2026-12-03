package android.widget;

import android.content.Context;
import android.view.View;

/** Android TextView supporting string/resource text, hints, color, size, and gravity. */
public class TextView extends View {
    private CharSequence text = "";
    private CharSequence hint = "";
    private int textColor = 0xFF000000;
    private float textSize = 14.0f;
    private int textSizeUnit = 2;
    private int gravity;
    private int minHeight;
    private boolean linksClickable;

    public TextView() {
        super();
    }

    public TextView(Context context) {
        super(context);
    }

    public void setText(CharSequence text) {
        this.text = text != null ? text : "";
    }

    public void setText(int resid) {
        Context ctx = getContext();
        setText(ctx != null ? ctx.getString(resid) : "");
    }

    public CharSequence getText() {
        return text;
    }

    public void setHint(int resid) {
        Context ctx = getContext();
        setHint(ctx != null ? ctx.getString(resid) : "");
    }

    public void setHint(CharSequence hint) {
        this.hint = hint != null ? hint : "";
    }

    public CharSequence getHint() {
        return hint;
    }

    public void setTextColor(int color) {
        this.textColor = color;
    }

    public int getTextColor() {
        return textColor;
    }

    public void setTextSize(int unit, float size) {
        this.textSizeUnit = unit;
        this.textSize = size;
    }

    public float getTextSize() {
        return textSize;
    }

    public int getTextSizeUnit() {
        return textSizeUnit;
    }

    public void setGravity(int gravity) {
        this.gravity = gravity;
    }

    public int getGravity() {
        return gravity;
    }

    public void setMinHeight(int minHeight) {
        this.minHeight = minHeight;
    }

    public int getMinHeight() {
        return minHeight;
    }

    public void setLinksClickable(boolean whether) {
        this.linksClickable = whether;
    }

    public boolean getLinksClickable() {
        return linksClickable;
    }
}
