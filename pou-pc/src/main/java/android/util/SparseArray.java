package android.util;

import java.util.Arrays;

/** Android SparseArray mapping primitive {@code int} keys to object values via binary search. */
public class SparseArray<E> implements Cloneable {
    private int[] keys;
    private Object[] values;
    private int size;

    public SparseArray() {
        this(10);
    }

    public SparseArray(int initialCapacity) {
        int cap = Math.max(0, initialCapacity);
        this.keys = cap == 0 ? new int[0] : new int[cap];
        this.values = cap == 0 ? new Object[0] : new Object[cap];
        this.size = 0;
    }

    @SuppressWarnings("unchecked")
    public E get(int key) {
        return get(key, null);
    }

    @SuppressWarnings("unchecked")
    public E get(int key, E valueIfKeyNotFound) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        return i >= 0 ? (E) values[i] : valueIfKeyNotFound;
    }

    public void delete(int key) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        if (i >= 0) {
            System.arraycopy(keys, i + 1, keys, i, size - i - 1);
            System.arraycopy(values, i + 1, values, i, size - i - 1);
            size--;
            values[size] = null;
        }
    }

    public void remove(int key) {
        delete(key);
    }

    public void put(int key, E value) {
        int i = Arrays.binarySearch(keys, 0, size, key);
        if (i >= 0) {
            values[i] = value;
            return;
        }
        int insertAt = ~i;
        ensureCapacity(size + 1);
        if (insertAt < size) {
            System.arraycopy(keys, insertAt, keys, insertAt + 1, size - insertAt);
            System.arraycopy(values, insertAt, values, insertAt + 1, size - insertAt);
        }
        keys[insertAt] = key;
        values[insertAt] = value;
        size++;
    }

    public void append(int key, E value) {
        if (size != 0 && key <= keys[size - 1]) {
            put(key, value);
            return;
        }
        ensureCapacity(size + 1);
        keys[size] = key;
        values[size] = value;
        size++;
    }

    public int size() {
        return size;
    }

    public int keyAt(int index) {
        return keys[index];
    }

    @SuppressWarnings("unchecked")
    public E valueAt(int index) {
        return (E) values[index];
    }

    public void clear() {
        Arrays.fill(values, 0, size, null);
        size = 0;
    }

    private void ensureCapacity(int minCap) {
        if (minCap <= keys.length) {
            return;
        }
        int newCap = Math.max(minCap, Math.max(4, keys.length * 2));
        keys = Arrays.copyOf(keys, newCap);
        values = Arrays.copyOf(values, newCap);
    }
}
