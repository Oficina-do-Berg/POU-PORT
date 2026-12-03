package org.json;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Android-compatible {@code org.json.JSONObject} implementation. */
public class JSONObject {
    public static final Object NULL = new Object() {
        @Override
        public boolean equals(Object o) {
            return o == this || o == null;
        }

        @Override
        public String toString() {
            return "null";
        }
    };

    final Map<String, Object> map = new LinkedHashMap<>();

    public JSONObject() {}

    @SuppressWarnings("unchecked")
    public JSONObject(String json) throws JSONException {
        Object parsed = JsonCodec.parseRoot(json);
        if (!(parsed instanceof Map<?, ?> parsedMap)) {
            throw new JSONException("Value is not a JSONObject");
        }
        for (var e : parsedMap.entrySet()) {
            this.map.put((String) e.getKey(), JsonCodec.wrap(e.getValue()));
        }
    }

    public boolean has(String name) {
        return name != null && map.containsKey(name);
    }

    public int length() {
        return map.size();
    }

    public Set<String> keySet() {
        return map.keySet();
    }

    public Iterator<String> keys() {
        return map.keySet().iterator();
    }

    public Object remove(String name) {
        return map.remove(name);
    }

    public Object get(String name) throws JSONException {
        if (name == null || !map.containsKey(name)) {
            throw new JSONException("No value for " + name);
        }
        return map.get(name);
    }

    public Object opt(String name) {
        return name == null ? null : map.get(name);
    }

    public boolean getBoolean(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof String s) {
            if ("true".equalsIgnoreCase(s)) return true;
            if ("false".equalsIgnoreCase(s)) return false;
        }
        throw new JSONException("Value " + v + " at " + name + " cannot be converted to boolean");
    }

    public boolean optBoolean(String name) {
        return optBoolean(name, false);
    }

    public boolean optBoolean(String name, boolean fallback) {
        Object v = opt(name);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof String s) {
            if ("true".equalsIgnoreCase(s)) return true;
            if ("false".equalsIgnoreCase(s)) return false;
        }
        return fallback;
    }

    public double getDouble(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        throw new JSONException("Value " + v + " at " + name + " cannot be converted to double");
    }

    public double optDouble(String name) {
        return optDouble(name, Double.NaN);
    }

    public double optDouble(String name, double fallback) {
        Object v = opt(name);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    public int getInt(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s) {
            try {
                return (int) Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        throw new JSONException("Value " + v + " at " + name + " cannot be converted to int");
    }

    public int optInt(String name) {
        return optInt(name, 0);
    }

    public int optInt(String name, int fallback) {
        Object v = opt(name);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s) {
            try {
                return (int) Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    public long getLong(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException e) {
                try {
                    return (long) Double.parseDouble(s);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        throw new JSONException("Value " + v + " at " + name + " cannot be converted to long");
    }

    public long optLong(String name) {
        return optLong(name, 0L);
    }

    public long optLong(String name, long fallback) {
        Object v = opt(name);
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    public String getString(String name) throws JSONException {
        Object v = get(name);
        if (v == NULL) {
            throw new JSONException("Value is null at " + name);
        }
        return String.valueOf(v);
    }

    public String optString(String name) {
        return optString(name, "");
    }

    public String optString(String name, String fallback) {
        Object v = opt(name);
        if (v == null || v == NULL) {
            return fallback;
        }
        return String.valueOf(v);
    }

    public JSONArray getJSONArray(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof JSONArray arr) {
            return arr;
        }
        throw new JSONException("Value at " + name + " is not a JSONArray");
    }

    public JSONArray optJSONArray(String name) {
        Object v = opt(name);
        return v instanceof JSONArray arr ? arr : null;
    }

    public JSONObject getJSONObject(String name) throws JSONException {
        Object v = get(name);
        if (v instanceof JSONObject obj) {
            return obj;
        }
        throw new JSONException("Value at " + name + " is not a JSONObject");
    }

    public JSONObject optJSONObject(String name) {
        Object v = opt(name);
        return v instanceof JSONObject obj ? obj : null;
    }

    public JSONObject put(String name, boolean value) throws JSONException {
        return put(name, Boolean.valueOf(value));
    }

    public JSONObject put(String name, double value) throws JSONException {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new JSONException("Forbidden numeric value: " + value);
        }
        return put(name, Double.valueOf(value));
    }

    public JSONObject put(String name, int value) throws JSONException {
        return put(name, Integer.valueOf(value));
    }

    public JSONObject put(String name, long value) throws JSONException {
        return put(name, Long.valueOf(value));
    }

    public JSONObject put(String name, Object value) throws JSONException {
        if (name == null) {
            throw new JSONException("Names must be non-null");
        }
        if (value == null) {
            map.remove(name);
            return this;
        }
        if (value instanceof Double d && (d.isNaN() || d.isInfinite())) {
            throw new JSONException("Forbidden numeric value: " + d);
        }
        if (value instanceof Float f && (f.isNaN() || f.isInfinite())) {
            throw new JSONException("Forbidden numeric value: " + f);
        }
        map.put(name, value);
        return this;
    }

    @Override
    public String toString() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append('{');
            boolean first = true;
            for (var entry : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                JsonCodec.appendEscapedString(sb, entry.getKey());
                sb.append(':');
                JsonCodec.appendValue(sb, entry.getValue());
            }
            sb.append('}');
            return sb.toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    @SuppressWarnings("unchecked")
    static JSONObject fromParsedListElement(Map<?, ?> m) {
        JSONObject obj = new JSONObject();
        for (var e : m.entrySet()) {
            if (e.getKey() != null) {
                obj.map.put(e.getKey().toString(), JsonCodec.wrap(e.getValue()));
            }
        }
        return obj;
    }

    static JSONArray wrapList(List<?> list) {
        JSONArray arr = new JSONArray();
        for (Object item : list) {
            arr.list.add(JsonCodec.wrap(item));
        }
        return arr;
    }
}
