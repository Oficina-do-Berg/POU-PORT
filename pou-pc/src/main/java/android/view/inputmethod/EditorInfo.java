package android.view.inputmethod;

/** Minimal Android EditorInfo matching fields set in {@code AppView.onCreateInputConnection}. */
public class EditorInfo {
    public CharSequence actionLabel;
    public int inputType;
    public int imeOptions;

    public EditorInfo() {}
}
