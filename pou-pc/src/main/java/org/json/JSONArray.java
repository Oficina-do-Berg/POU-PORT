package org.json;

import java.util.ArrayList;
import java.util.List;

/** Android-compatible {@code org.json.JSONArray} implementation. */
public class JSONArray {
    final List<Object> list = new ArrayList<>();

    public JSONArray() {}

    public JSONArray(String json) throws JSONException {
        Object parsed = JsonCodec.parseRoot(json);
        if (!(parsed instanceof List<?> parsedList)) {
            throw new JSONException("Value is not a JSONArray");
        }
        for (Object item : parsedList) {
            this.list.add(JsonCodec.wrap(item));
        }
    }

    public int length() {
        return list.size();
    }

    public Object get(int index) throws JSONException {
        if (index < 0 || index >= list.size()) {
            throw new JSONException("Index " + index + " out of range");
        }
        return list.get(index);
    }

    public Object opt(int index) {
        if (index < 0 || index >= list.size()) {
            return null;
        }
        return list.get(index);
    }

    public boolean getBoolean(int index) throws JSONException {
        Object v = get(index);
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) {
            if ("true".equalsIgnoreCase(s)) return true;
            if ("false".equalsIgnoreCase(s)) return false;
        }
        throw new JSONException("Value at " + index + " is not a boolean");
    }

    public double getDouble(int index) throws JSONException {
        Object v = get(index);
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        throw new JSONException("Value at " + index + " is not a double");
    }

    public int getInt(int index) throws JSONException {
        Object v = get(index);
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try {
                return (int) Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        throw new JSONException("Value at " + index + " is not an int");
    }

    public int optInt(int index) {
        return optInt(index, 0);
    }

    public int optInt(int index, int fallback) {
        Object v = opt(index);
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try {
                return (int) Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    public String getString(int index) throws JSONException {
        Object v = get(index);
        if (v == JSONObject.NULL) {
            throw new JSONException("Null value at " + index);
        }
        return String.valueOf(v);
    }

    public String optString(int index) {
        return optString(index, "");
    }

    public String optString(int index, String fallback) {
        Object v = opt(index);
        return (v == null || v == JSONObject.NULL) ? fallback : String.valueOf(v);
    }

    public JSONObject getJSONObject(int index) throws JSONException {
        Object v = get(index);
        if (v instanceof JSONObject obj) {
            return obj;
        }
        throw new JSONException("Value at " + index + " is not a JSONObject");
    }

    public JSONObject optJSONObject(int index) {
        Object v = opt(index);
        return v instanceof JSONObject obj ? obj : null;
    }

    public JSONArray getJSONArray(int index) throws JSONException {
        Object v = get(index);
        if (v instanceof JSONArray arr) {
            return arr;
        }
        throw new JSONException("Value at " + index + " is not a JSONArray");
    }

    public JSONArray optJSONArray(int index) {
        Object v = opt(index);
        return v instanceof JSONArray arr ? arr : null;
    }

    public JSONArray put(boolean value) {
        list.add(Boolean.valueOf(value));
        return this;
    }

    public JSONArray put(double value) throws JSONException {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new JSONException("Forbidden numeric value: " + value);
        }
        list.add(Double.valueOf(value));
        return this;
    }

    public JSONArray put(int value) {
        list.add(Integer.valueOf(value));
        return this;
    }

    public JSONArray put(long value) {
        list.add(Long.valueOf(value));
        return this;
    }

    public JSONArray put(Object value) {
        list.add(value == null ? JSONObject.NULL : value);
        return this;
    }

    @Override
    public String toString() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                JsonCodec.appendValue(sb, list.get(i));
            }
            sb.append(']');
            return sb.toString();
        } catch (JSONException e) {
            return "[]";
        }
    }
}
