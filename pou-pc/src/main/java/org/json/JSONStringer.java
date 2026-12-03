package org.json;

import java.util.ArrayDeque;
import java.util.Deque;

/** Android-compatible {@code org.json.JSONStringer} streaming JSON builder. */
public class JSONStringer {
    private enum Scope {
        EMPTY_OBJECT,
        NONEMPTY_OBJECT,
        DANGLING_KEY,
        EMPTY_ARRAY,
        NONEMPTY_ARRAY
    }

    private final StringBuilder out = new StringBuilder();
    private final Deque<Scope> stack = new ArrayDeque<>();

    public JSONStringer() {}

    public JSONStringer object() throws JSONException {
        beforeValue();
        stack.push(Scope.EMPTY_OBJECT);
        out.append('{');
        return this;
    }

    public JSONStringer endObject() throws JSONException {
        if (stack.isEmpty()) {
            throw new JSONException("Nesting problem: no open object");
        }
        Scope top = stack.peek();
        if (top != Scope.EMPTY_OBJECT && top != Scope.NONEMPTY_OBJECT) {
            throw new JSONException("Nesting problem: expected object, found " + top);
        }
        stack.pop();
        out.append('}');
        return this;
    }

    public JSONStringer array() throws JSONException {
        beforeValue();
        stack.push(Scope.EMPTY_ARRAY);
        out.append('[');
        return this;
    }

    public JSONStringer endArray() throws JSONException {
        if (stack.isEmpty()) {
            throw new JSONException("Nesting problem: no open array");
        }
        Scope top = stack.peek();
        if (top != Scope.EMPTY_ARRAY && top != Scope.NONEMPTY_ARRAY) {
            throw new JSONException("Nesting problem: expected array, found " + top);
        }
        stack.pop();
        out.append(']');
        return this;
    }

    public JSONStringer key(String name) throws JSONException {
        if (name == null) {
            throw new JSONException("Names must be non-null");
        }
        if (stack.isEmpty()) {
            throw new JSONException("Nesting problem: not inside object");
        }
        Scope top = stack.peek();
        if (top == Scope.NONEMPTY_OBJECT) {
            out.append(',');
        } else if (top != Scope.EMPTY_OBJECT) {
            throw new JSONException("Nesting problem: key outside object");
        }
        stack.pop();
        stack.push(Scope.DANGLING_KEY);
        JsonCodec.appendEscapedString(out, name);
        out.append(':');
        return this;
    }

    public JSONStringer value(boolean value) throws JSONException {
        beforeValue();
        out.append(value);
        return this;
    }

    public JSONStringer value(double value) throws JSONException {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new JSONException("JSON forbids NaN/Infinity");
        }
        beforeValue();
        out.append(value);
        return this;
    }

    public JSONStringer value(long value) throws JSONException {
        beforeValue();
        out.append(value);
        return this;
    }

    public JSONStringer value(Object value) throws JSONException {
        if (value instanceof JSONObject obj) {
            beforeValue();
            out.append(obj.toString());
            return this;
        }
        if (value instanceof JSONArray arr) {
            beforeValue();
            out.append(arr.toString());
            return this;
        }
        beforeValue();
        JsonCodec.appendValue(out, value);
        return this;
    }

    private void beforeValue() throws JSONException {
        if (stack.isEmpty()) {
            return;
        }
        Scope top = stack.peek();
        switch (top) {
            case EMPTY_ARRAY -> {
                stack.pop();
                stack.push(Scope.NONEMPTY_ARRAY);
            }
            case NONEMPTY_ARRAY -> out.append(',');
            case DANGLING_KEY -> {
                stack.pop();
                stack.push(Scope.NONEMPTY_OBJECT);
            }
            default -> throw new JSONException("Nesting problem: value not allowed after " + top);
        }
    }

    @Override
    public String toString() {
        return out.toString();
    }
}
