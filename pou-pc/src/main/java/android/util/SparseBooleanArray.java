package android.util;

import java.util.Arrays;

/** Android SparseBooleanArray mapping primitive {@code int} keys to {@code boolean} values. */
public class SparseBooleanArray implements Cloneable {
    private int[] keys;
    private boolean[] values;
    private int size;

    public SparseBooleanArray() {
        this(10);
    }

    public SparseBooleanArray(int initialCapacity) {
        int cap = Math.max(0, initialCapacity);
        this.keys = new int[cap];
        this.values = new boolean[cap];
    }

    public void put(int key, boolean value) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        if (i >= 0) {
            values[i] = value;
            return;
        }
        int insertAt = ~i;
        if (size + 1 > keys.length) {
            int newCap = Math.max(size + 1, Math.max(4, keys.length * 2));
            keys = Arrays.copyOf(keys, newCap);
            values = Arrays.copyOf(values, newCap);
        }
        if (insertAt < size) {
            System.arraycopy(keys, insertAt, keys, insertAt + 1, size - insertAt);
            System.arraycopy(values, insertAt, values, insertAt + 1, size - insertAt);
        }
        keys[insertAt] = key;
        values[insertAt] = value;
        size++;
    }

    public boolean get(int key) {
        return get(key, false);
    }

    public boolean get(int key, boolean valueIfKeyNotFound) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        return i >= 0 ? values[i] : valueIfKeyNotFound;
    }

    public void delete(int key) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        if (i >= 0) {
            System.arraycopy(keys, i + 1, keys, i, size - i - 1);
            System.arraycopy(values, i + 1, values, i, size - i - 1);
            size--;
        }
    }

    public void clear() {
        size = 0;
    }

    public int size() {
        return size;
    }

    public int keyAt(int index) {
        return keys[index];
    }

    public boolean valueAt(int index) {
        return values[index];
    }
}
