package android.app;

import android.content.Context;
import android.content.DialogInterface;
import android.view.Window;
import pou.pc.core.PouRuntimeConfig;

/** Base Android Dialog supporting window access, cancelable flag, show, dismiss, and cancel. */
public class Dialog implements DialogInterface {
    private final Context context;
    private final Window window;
    private boolean cancelable = true;
    private volatile boolean showing;

    public Dialog() {
        this(null);
    }

    public Dialog(Context context) {
        this.context = context;
        this.window = new Window(context);
    }

    public Context getContext() {
        return context;
    }

    public PouRuntimeConfig getRuntimeConfig() {
        return context != null ? context.getRuntimeConfig() : PouRuntimeConfig.getDefault();
    }

    public Window getWindow() {
        return window;
    }

    public void setCancelable(boolean flag) {
        this.cancelable = flag;
    }

    public boolean isCancelable() {
        return cancelable;
    }

    public boolean isShowing() {
        return showing;
    }

    protected void setShowing(boolean showing) {
        this.showing = showing;
    }

    public void show() {
        showing = true;
    }

    public void dismiss() {
        showing = false;
    }

    @Override
    public void cancel() {
        dismiss();
    }
}
