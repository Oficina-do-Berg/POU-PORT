package android.text;

/** Android Editable mutable text interface implemented by {@link SimpleEditable}. */
public interface Editable extends CharSequence, Appendable {
    Editable replace(int st, int en, CharSequence text);
    void clear();
}
