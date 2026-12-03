package android.widget;

import android.content.Context;
import pou.pc.core.PouRuntimeConfig;

/** Android Toast notification shim dispatching messages to {@link PouRuntimeConfig}. */
public class Toast {
    public static final int LENGTH_SHORT = 0;
    public static final int LENGTH_LONG = 1;

    private final Context context;
    private final CharSequence text;
    private final int duration;

    public Toast() {
        this(null, "", LENGTH_SHORT);
    }

    private Toast(Context context, CharSequence text, int duration) {
        this.context = context;
        this.text = text != null ? text : "";
        this.duration = duration;
    }

    public static Toast makeText(Context context, CharSequence text, int duration) {
        return new Toast(context, text, duration);
    }

    public static Toast makeText(Context context, int resId, int duration) {
        String text = context != null ? context.getString(resId) : "";
        return new Toast(context, text, duration);
    }

    public CharSequence getText() {
        return text;
    }

    public int getDuration() {
        return duration;
    }

    public void show() {
        PouRuntimeConfig cfg = context != null ? context.getRuntimeConfig() : PouRuntimeConfig.getDefault();
        cfg.notifyToastShown(text, duration);
    }
}
