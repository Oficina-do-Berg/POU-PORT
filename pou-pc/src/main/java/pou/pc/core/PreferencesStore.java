package pou.pc.core;

import android.content.SharedPreferences;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Atomic file-backed {@link SharedPreferences} implementation persisting typed entries
 * (`String`, `Boolean`, `Integer`, `Long`, `Float`, `Set<String>`) to JSON inside
 * {@code <saveRoot>/prefs/<name>.json}. Ensures Pou's save game keys
 * ({@code state}, {@code version}, {@code revision}, {@code session}, {@code check})
 * survive crashes and restarts cleanly.
 */
public final class PreferencesStore implements SharedPreferences {

    /** Per-runtime store cache keyed by canonical file path. */
    public static final class Registry {
        private final PouRuntimeConfig config;
        private final Map<Path, PreferencesStore> stores = new LinkedHashMap<>();

        Registry(PouRuntimeConfig config) {
            this.config = config;
        }

        public synchronized PreferencesStore getSharedPreferences(String name) {
            String safeName = (name == null || name.isBlank()) ? "me.pou.app_preferences" : name;
            safeName = safeName.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path file = config.getPrefsDir().resolve(safeName + ".json").toAbsolutePath().normalize();
            return stores.computeIfAbsent(file, PreferencesStore::new);
        }
    }

    private record TypedEntry(String type, Object value) {}

    private final Path file;
    private final Object lock = new Object();
    private final Map<String, TypedEntry> data = new LinkedHashMap<>();
    private long stateCommitSequence = 0L;

    public PreferencesStore(Path file) {
        this.file = Objects.requireNonNull(file, "file");
        loadFromDisk();
    }

    public Path getFile() {
        return file;
    }

    /** Monotonic counter incremented whenever key {@code "state"} is durably committed to disk. */
    public long getStateCommitSequence() {
        synchronized (lock) {
            return stateCommitSequence;
        }
    }

    /**
     * Blocks until {@link #getStateCommitSequence()} advances past {@code previousSequence},
     * or until {@code timeoutMs} elapses. Used on shutdown/hot-reload so Pou's async {@code App$k}
     * save thread finishes writing {@code state} and wall-clock {@code time} before JVM exit.
     */
    public boolean awaitStateCommitAfter(long previousSequence, long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(1L, timeoutMs);
        synchronized (lock) {
            while (stateCommitSequence <= previousSequence) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0L) {
                    return false;
                }
                try {
                    lock.wait(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return stateCommitSequence > previousSequence;
                }
            }
            return true;
        }
    }

    @Override
    public boolean contains(String key) {
        if (key == null) {
            return false;
        }
        synchronized (lock) {
            return data.containsKey(key);
        }
    }

    @Override
    public String getString(String key, String defValue) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValue;
            }
            if (e.value instanceof String s) {
                return s;
            }
            return String.valueOf(e.value);
        }
    }

    @Override
    public int getInt(String key, int defValue) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValue;
            }
            if (e.value instanceof Number n) {
                return n.intValue();
            }
            if (e.value instanceof String s) {
                try {
                    return Integer.parseInt(s);
                } catch (NumberFormatException ignored) {
                }
            }
            throw new ClassCastException("Preference " + key + " is not an int: " + e.type);
        }
    }

    @Override
    public long getLong(String key, long defValue) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValue;
            }
            if (e.value instanceof Number n) {
                return n.longValue();
            }
            if (e.value instanceof String s) {
                try {
                    return Long.parseLong(s);
                } catch (NumberFormatException ignored) {
                }
            }
            throw new ClassCastException("Preference " + key + " is not a long: " + e.type);
        }
    }

    @Override
    public float getFloat(String key, float defValue) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValue;
            }
            if (e.value instanceof Number n) {
                return n.floatValue();
            }
            if (e.value instanceof String s) {
                try {
                    return Float.parseFloat(s);
                } catch (NumberFormatException ignored) {
                }
            }
            throw new ClassCastException("Preference " + key + " is not a float: " + e.type);
        }
    }

    @Override
    public boolean getBoolean(String key, boolean defValue) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValue;
            }
            if (e.value instanceof Boolean b) {
                return b;
            }
            if (e.value instanceof String s) {
                return Boolean.parseBoolean(s);
            }
            throw new ClassCastException("Preference " + key + " is not a boolean: " + e.type);
        }
    }

    @SuppressWarnings("unchecked")
    public Set<String> getStringSet(String key, Set<String> defValues) {
        synchronized (lock) {
            TypedEntry e = data.get(key);
            if (e == null) {
                return defValues;
            }
            if (e.value instanceof Set<?> set) {
                Set<String> copy = new LinkedHashSet<>();
                for (Object item : set) {
                    if (item != null) {
                        copy.add(item.toString());
                    }
                }
                return copy;
            }
            throw new ClassCastException("Preference " + key + " is not a StringSet");
        }
    }

    public Map<String, ?> getAll() {
        synchronized (lock) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (var entry : data.entrySet()) {
                copy.put(entry.getKey(), entry.getValue().value());
            }
            return copy;
        }
    }

    @Override
    public SharedPreferences.Editor edit() {
        return new EditorImpl();
    }

    private void loadFromDisk() {
        synchronized (lock) {
            data.clear();
            if (!Files.isRegularFile(file)) {
                return;
            }
            try {
                String jsonText = Files.readString(file, StandardCharsets.UTF_8);
                if (jsonText.isBlank()) {
                    return;
                }
                JSONObject root = new JSONObject(jsonText);
                for (String key : root.keySet()) {
                    Object raw = root.get(key);
                    if (raw instanceof JSONObject obj && obj.has("t") && obj.has("v")) {
                        String type = obj.optString("t");
                        TypedEntry decoded = decodeTypedEntry(type, obj.get("v"));
                        if (decoded != null) {
                            data.put(key, decoded);
                        }
                    }
                }
            } catch (Exception ignored) {
                // Keep empty map if unreadable rather than crashing game startup
            }
        }
    }

    private static TypedEntry decodeTypedEntry(String type, Object val) throws JSONException {
        return switch (type) {
            case "S" -> new TypedEntry("S", val == JSONObject.NULL ? "" : String.valueOf(val));
            case "B" -> new TypedEntry("B", (val instanceof Boolean b) ? b : Boolean.parseBoolean(String.valueOf(val)));
            case "I" -> new TypedEntry("I", (val instanceof Number n) ? n.intValue() : Integer.parseInt(String.valueOf(val)));
            case "L" -> new TypedEntry("L", (val instanceof Number n) ? n.longValue() : Long.parseLong(String.valueOf(val)));
            case "F" -> new TypedEntry("F", (val instanceof Number n) ? n.floatValue() : Float.parseFloat(String.valueOf(val)));
            case "SS" -> {
                Set<String> set = new LinkedHashSet<>();
                if (val instanceof JSONArray arr) {
                    for (int i = 0; i < arr.length(); i++) {
                        set.add(arr.optString(i));
                    }
                }
                yield new TypedEntry("SS", set);
            }
            default -> null;
        };
    }

    private void writeToDiskLocked() throws IOException {
        Files.createDirectories(file.getParent());
        JSONObject root = new JSONObject();
        for (var entry : data.entrySet()) {
            TypedEntry te = entry.getValue();
            try {
                JSONObject wrapper = new JSONObject();
                wrapper.put("t", te.type());
                if ("SS".equals(te.type()) && te.value() instanceof Set<?> set) {
                    JSONArray arr = new JSONArray();
                    for (Object o : set) {
                        arr.put(o != null ? o.toString() : null);
                    }
                    wrapper.put("v", arr);
                } else {
                    wrapper.put("v", te.value());
                }
                root.put(entry.getKey(), wrapper);
            } catch (JSONException e) {
                throw new IOException("Failed serializing preference " + entry.getKey(), e);
            }
        }

        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, root.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private final class EditorImpl implements SharedPreferences.Editor {
        private final Object editorLock = new Object();
        private final Map<String, TypedEntry> modified = new LinkedHashMap<>();
        private final List<String> removed = new ArrayList<>();
        private boolean clear = false;

        @Override
        public SharedPreferences.Editor putString(String key, String value) {
            synchronized (editorLock) {
                if (value == null) {
                    removed.add(key);
                    modified.remove(key);
                } else {
                    modified.put(key, new TypedEntry("S", value));
                    removed.remove(key);
                }
                return this;
            }
        }

        @Override
        public SharedPreferences.Editor putInt(String key, int value) {
            synchronized (editorLock) {
                modified.put(key, new TypedEntry("I", value));
                removed.remove(key);
                return this;
            }
        }

        @Override
        public SharedPreferences.Editor putLong(String key, long value) {
            synchronized (editorLock) {
                modified.put(key, new TypedEntry("L", value));
                removed.remove(key);
                return this;
            }
        }

        @Override
        public SharedPreferences.Editor putFloat(String key, float value) {
            synchronized (editorLock) {
                modified.put(key, new TypedEntry("F", value));
                removed.remove(key);
                return this;
            }
        }

        @Override
        public SharedPreferences.Editor putBoolean(String key, boolean value) {
            synchronized (editorLock) {
                modified.put(key, new TypedEntry("B", value));
                removed.remove(key);
                return this;
            }
        }

        @Override
        public SharedPreferences.Editor remove(String key) {
            synchronized (editorLock) {
                removed.add(key);
                modified.remove(key);
                return this;
            }
        }

        public SharedPreferences.Editor clear() {
            synchronized (editorLock) {
                clear = true;
                modified.clear();
                removed.clear();
                return this;
            }
        }

        @Override
        public boolean commit() {
            synchronized (lock) {
                boolean touchedState;
                synchronized (editorLock) {
                    touchedState = modified.containsKey("state");
                    if (clear) {
                        data.clear();
                        clear = false;
                    }
                    for (String k : removed) {
                        data.remove(k);
                    }
                    data.putAll(modified);
                    removed.clear();
                    modified.clear();
                }
                try {
                    writeToDiskLocked();
                    if (touchedState) {
                        stateCommitSequence++;
                        lock.notifyAll();
                    }
                    return true;
                } catch (IOException e) {
                    return false;
                }
            }
        }

        @Override
        public void apply() {
            commit();
        }
    }
}
