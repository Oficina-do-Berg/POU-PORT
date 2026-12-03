package android.os;

/** Monotonic clock backed by {@link System#nanoTime()}. Never returns <= 0. */
public final class SystemClock {
    private static final long START_NANOS = System.nanoTime() - 1_000_000_000L;

    private SystemClock() {}

    public static long elapsedRealtime() {
        return Math.max(1L, (System.nanoTime() - START_NANOS) / 1_000_000L);
    }

    /**
     * Sub-millisecond monotonic clock sharing the exact same epoch as {@link #elapsedRealtime()},
     * used by the patched Pou render loop to compute jitter-free sub-frame interpolation at high FPS.
     */
    public static long elapsedNanos() {
        return Math.max(1_000_000L, System.nanoTime() - START_NANOS);
    }

    public static long uptimeMillis() {
        return elapsedRealtime();
    }

    public static void sleep(long ms) {
        try {
            Thread.sleep(Math.max(0L, ms));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
