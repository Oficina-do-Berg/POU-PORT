package android.text;

import android.graphics.Paint;

/** Android TextPaint extending {@link Paint}. */
public class TextPaint extends Paint {
    public TextPaint() {
        super();
    }

    public TextPaint(int flags) {
        super(flags);
    }

    public TextPaint(Paint p) {
        super(p);
    }
}
