package android.os;

/** Android Trace no-op shim. */
public final class Trace {
    public static void beginSection(String sectionName) {}
    public static void endSection() {}
    public static boolean isEnabled() {
        return false;
    }
}
