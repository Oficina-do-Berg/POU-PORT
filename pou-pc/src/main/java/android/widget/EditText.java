package android.widget;

import android.content.Context;
import android.text.Editable;
import android.text.SimpleEditable;
import java.util.function.Consumer;

/**
 * Android EditText returning a live mutable {@link Editable} and optionally syncing
 * bidirectionally with an active Swing text component inside dialogs.
 */
public class EditText extends TextView {
    private final SimpleEditable editable = new SimpleEditable();
    private int inputType = 1;
    private volatile Consumer<String> externalTextSync;

    public EditText() {
        super();
        setFocusable(true);
    }

    public EditText(Context context) {
        super(context);
        setFocusable(true);
    }

    @Override
    public Editable getText() {
        return editable;
    }

    @Override
    public void setText(CharSequence text) {
        super.setText(text);
        editable.setText(text);
        Consumer<String> sync = this.externalTextSync;
        if (sync != null) {
            sync.accept(editable.toString());
        }
    }

    public void setTextFromExternal(String text) {
        editable.setText(text);
        super.setText(text);
    }

    public void setExternalTextSync(Consumer<String> externalTextSync) {
        this.externalTextSync = externalTextSync;
    }

    public void setInputType(int type) {
        this.inputType = type;
    }

    public int getInputType() {
        return inputType;
    }
}
