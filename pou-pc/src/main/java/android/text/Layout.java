package android.text;

import android.graphics.Canvas;

/** Base Android text Layout providing line-count/height queries and Canvas rendering. */
public abstract class Layout {
    public enum Alignment {
        ALIGN_NORMAL,
        ALIGN_OPPOSITE,
        ALIGN_CENTER
    }

    public int getHeight() {
        return 0;
    }

    public int getLineCount() {
        return 0;
    }

    public void draw(Canvas canvas) {}
}
