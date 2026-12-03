package android.widget;

import android.content.Context;

/** Android Button subclassing {@link TextView}. */
public class Button extends TextView {
    public Button() {
        super();
        setClickable(true);
    }

    public Button(Context context) {
        super(context);
        setClickable(true);
    }
}
