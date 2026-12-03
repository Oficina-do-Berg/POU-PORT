package android.os;

/** Android PowerManager & WakeLock shim tracking wake-lock held state cleanly. */
public class PowerManager {
    public static final int FULL_WAKE_LOCK = 26;
    public static final int PARTIAL_WAKE_LOCK = 1;

    public final class WakeLock {
        private final int flags;
        private final String tag;
        private int holdCount;

        WakeLock(int flags, String tag) {
            this.flags = flags;
            this.tag = tag;
        }

        public synchronized void acquire() {
            holdCount++;
        }

        public synchronized void acquire(long timeoutMs) {
            holdCount++;
        }

        public synchronized void release() {
            if (holdCount > 0) {
                holdCount--;
            }
        }

        public synchronized boolean isHeld() {
            return holdCount > 0;
        }

        public int getFlags() {
            return flags;
        }

        public String getTag() {
            return tag;
        }
    }

    public WakeLock newWakeLock(int levelAndFlags, String tag) {
        return new WakeLock(levelAndFlags, tag != null ? tag : "wake");
    }
}
