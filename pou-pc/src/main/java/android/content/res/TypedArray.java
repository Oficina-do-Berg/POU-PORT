package android.content.res;

/** Minimal Android TypedArray shim. */
public class TypedArray {
    public int length() {
        return 0;
    }

    public boolean hasValue(int index) {
        return false;
    }

    public int getType(int index) {
        return 0;
    }

    public int getResourceId(int index, int defValue) {
        return defValue;
    }

    public String getString(int index) {
        return null;
    }

    public int getInteger(int index, int defValue) {
        return defValue;
    }

    public int getInt(int index, int defValue) {
        return defValue;
    }

    public int getColor(int index, int defValue) {
        return defValue;
    }

    public float getFloat(int index, float defValue) {
        return defValue;
    }

    public void recycle() {}
}
