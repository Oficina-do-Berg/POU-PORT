package android.os;

/** Android StrictMode no-op shim for desktop JVM. */
public final class StrictMode {
    public static final class ThreadPolicy {
        public ThreadPolicy() {}
    }

    public static ThreadPolicy allowThreadDiskWrites() {
        return new ThreadPolicy();
    }

    public static void setThreadPolicy(ThreadPolicy policy) {}
}
