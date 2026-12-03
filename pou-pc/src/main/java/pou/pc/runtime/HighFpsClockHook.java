package pou.pc.runtime;

/**
 * Runtime hooks invoked from Pou's patched render loop for clamped sub-frame interpolation
 * and accurate logic TPS (~62.5 Hz) telemetry independent of display FPS.
 */
public final class HighFpsClockHook {

    private static long tpsWindowStartNanos = System.nanoTime();
    private static int tpsWindowTicks = 0;
    private static volatile double currentTps = 62.5;

    private HighFpsClockHook() {
    }

    public static float clampInterp(float interp) {
        if (Float.isNaN(interp) || interp < 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, interp);
    }

    public static double onLogicTick(double nowSec) {
        tpsWindowTicks++;
        long now = System.nanoTime();
        long elapsed = now - tpsWindowStartNanos;
        if (elapsed >= 500_000_000L) {
            currentTps = (tpsWindowTicks * 1_000_000_000.0) / elapsed;
            tpsWindowTicks = 0;
            tpsWindowStartNanos = now;
        }
        return nowSec;
    }

    public static double getCurrentTps() {
        return currentTps;
    }
}
