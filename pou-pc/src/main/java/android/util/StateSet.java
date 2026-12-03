package android.util;

/** Android StateSet / TypedValue / Xml utility helpers. */
public class StateSet {
    public static int[] trimStateSet(int[] states, int newSize) {
        if (states == null) {
            return new int[0];
        }
        if (states.length == newSize) {
            return states;
        }
        int[] trimmed = new int[newSize];
        System.arraycopy(states, 0, trimmed, 0, Math.min(states.length, newSize));
        return trimmed;
    }
}
