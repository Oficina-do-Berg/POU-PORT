package android.os;

import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal base key-value map for {@link Bundle}. */
public class BaseBundle {
    protected final Map<String, Object> map = new LinkedHashMap<>();

    public void putString(String key, String value) {
        map.put(key, value);
    }

    public String getString(String key) {
        Object v = map.get(key);
        return v instanceof String s ? s : null;
    }

    public void putInt(String key, int value) {
        map.put(key, value);
    }

    public int getInt(String key, int defaultValue) {
        Object v = map.get(key);
        return v instanceof Number n ? n.intValue() : defaultValue;
    }

    public boolean containsKey(String key) {
        return map.containsKey(key);
    }
}
