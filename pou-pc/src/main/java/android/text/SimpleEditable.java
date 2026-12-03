package android.text;

import java.util.Objects;

/** Concrete mutable {@link Editable} backed by a {@link StringBuilder}. */
public class SimpleEditable implements Editable {
    private final StringBuilder sb;

    public SimpleEditable() {
        this("");
    }

    public SimpleEditable(CharSequence initial) {
        this.sb = new StringBuilder(initial != null ? initial : "");
    }

    public synchronized void setText(CharSequence text) {
        sb.setLength(0);
        if (text != null) {
            sb.append(text);
        }
    }

    @Override
    public synchronized Editable replace(int st, int en, CharSequence text) {
        int start = Math.max(0, Math.min(st, sb.length()));
        int end = Math.max(start, Math.min(en, sb.length()));
        sb.replace(start, end, text != null ? text.toString() : "");
        return this;
    }

    @Override
    public synchronized void clear() {
        sb.setLength(0);
    }

    @Override
    public synchronized int length() {
        return sb.length();
    }

    @Override
    public synchronized char charAt(int index) {
        return sb.charAt(index);
    }

    @Override
    public synchronized CharSequence subSequence(int start, int end) {
        return sb.subSequence(start, end);
    }

    @Override
    public synchronized Editable append(CharSequence csq) {
        sb.append(csq != null ? csq : "");
        return this;
    }

    @Override
    public synchronized Editable append(CharSequence csq, int start, int end) {
        sb.append(csq, start, end);
        return this;
    }

    @Override
    public synchronized Editable append(char c) {
        sb.append(c);
        return this;
    }

    @Override
    public synchronized String toString() {
        return sb.toString();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof CharSequence cs && Objects.equals(toString(), cs.toString());
    }

    @Override
    public int hashCode() {
        return toString().hashCode();
    }
}
