package android.view.inputmethod;

import android.view.View;

/** Minimal Android BaseInputConnection subclassing {@link InputConnection}. */
public class BaseInputConnection extends InputConnection {
    private final View targetView;
    private final boolean fullEditor;

    public BaseInputConnection() {
        this(null, false);
    }

    public BaseInputConnection(View targetView, boolean fullEditor) {
        this.targetView = targetView;
        this.fullEditor = fullEditor;
    }

    public View getTargetView() {
        return targetView;
    }

    public boolean isFullEditor() {
        return fullEditor;
    }
}
