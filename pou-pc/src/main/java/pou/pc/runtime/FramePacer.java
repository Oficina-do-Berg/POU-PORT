package pou.pc.runtime;

import java.util.concurrent.locks.LockSupport;

/**
 * High-precision hybrid frame pacer for Windows desktop rendering.
 * Combines adaptive {@link LockSupport#parkNanos} sleep with a tight {@link Thread#onSpinWait}
 * finish window so 60 / 120 / 144 / 165 / 240 Hz targets hit sub-millisecond cadence without
 * burning 100% CPU, while {@link FpsMode#UNLIMITED} runs completely uncapped.
 */
public final class FramePacer {

    public enum FpsMode {
        AUTO_MONITOR("Auto (Hz do Monitor)", -1),
        FPS_60("60 FPS", 60),
        FPS_120("120 FPS", 120),
        FPS_144("144 FPS", 144),
        FPS_165("165 FPS", 165),
        FPS_240("240 FPS", 240),
        UNLIMITED("Ilimitado (Desbloqueado)", 0);

        private final String label;
        private final int fixedFps;

        FpsMode(String label, int fixedFps) {
            this.label = label;
            this.fixedFps = fixedFps;
        }

        public String getLabel() {
            return label;
        }

        public int getFixedFps() {
            return fixedFps;
        }
    }

    private volatile FpsMode mode = FpsMode.AUTO_MONITOR;
    private volatile int monitorRefreshHz = 60;
    private volatile boolean stopped = false;
    private volatile Thread pacingThread;

    // Pacer timeline
    private long nextFrameNanos = 0L;
    private long observedOvershootNanos = 2_000_000L; // Initial ~2 ms safety margin for Windows timer

    // Live FPS / frametime telemetry (measured strictly on presented frames)
    private long windowStartNanos = System.nanoTime();
    private int windowFrames = 0;
    private long lastFrameNanos = System.nanoTime();
    private volatile double currentFps = 0.0;
    private volatile double currentFrameTimeMs = 0.0;

    public FpsMode getMode() {
        return mode;
    }

    public void setMode(FpsMode mode) {
        if (mode != null) {
            this.mode = mode;
            this.nextFrameNanos = 0L;
            wake();
        }
    }

    public int getMonitorRefreshHz() {
        return monitorRefreshHz;
    }

    public void setMonitorRefreshHz(int hz) {
        int clamped = (hz >= 30 && hz <= 1000) ? hz : 60;
        if (clamped != this.monitorRefreshHz) {
            this.monitorRefreshHz = clamped;
            this.nextFrameNanos = 0L;
            wake();
        }
    }

    /** Returns target FPS (`0` means Unlimited). */
    public int getEffectiveTargetFps() {
        FpsMode m = this.mode;
        if (m == FpsMode.AUTO_MONITOR) {
            return monitorRefreshHz;
        }
        return m.getFixedFps();
    }

    public double getCurrentFps() {
        return currentFps;
    }

    public double getCurrentFrameTimeMs() {
        return currentFrameTimeMs;
    }

    public void stop() {
        stopped = true;
        wake();
    }

    public void reset() {
        stopped = false;
        nextFrameNanos = 0L;
        windowStartNanos = System.nanoTime();
        windowFrames = 0;
        lastFrameNanos = windowStartNanos;
    }

    private void wake() {
        Thread t = this.pacingThread;
        if (t != null) {
            LockSupport.unpark(t);
        }
    }

    /**
     * Records a presented frame and paces until the next target frame deadline.
     */
    public void onFramePresentedAndPace() {
        long now = System.nanoTime();

        // Update live telemetry
        long dt = now - lastFrameNanos;
        if (dt > 0L) {
            double ms = dt / 1_000_000.0;
            currentFrameTimeMs = (currentFrameTimeMs <= 0.0) ? ms : (currentFrameTimeMs * 0.9 + ms * 0.1);
        }
        lastFrameNanos = now;

        windowFrames++;
        long elapsed = now - windowStartNanos;
        if (elapsed >= 250_000_000L) { // Refresh HUD counter 4x/sec
            currentFps = (windowFrames * 1_000_000_000.0) / elapsed;
            windowFrames = 0;
            windowStartNanos = now;
        }

        int targetFps = getEffectiveTargetFps();
        if (targetFps <= 0 || stopped) {
            nextFrameNanos = 0L;
            return;
        }

        long intervalNanos = 1_000_000_000L / targetFps;
        if (nextFrameNanos == 0L || now - nextFrameNanos > intervalNanos * 2L) {
            nextFrameNanos = now + intervalNanos;
        } else {
            nextFrameNanos += intervalNanos;
        }

        this.pacingThread = Thread.currentThread();
        try {
            while (!stopped) {
                long remaining = nextFrameNanos - System.nanoTime();
                if (remaining <= 0L) {
                    break;
                }
                if (getEffectiveTargetFps() != targetFps) {
                    break;
                }
                long parkThreshold = observedOvershootNanos + 1_500_000L;
                if (remaining > parkThreshold) {
                    long parkReq = Math.min(remaining - parkThreshold, 4_000_000L);
                    long t0 = System.nanoTime();
                    LockSupport.parkNanos(parkReq);
                    long actual = System.nanoTime() - t0;
                    long overshoot = Math.max(0L, actual - parkReq);
                    if (overshoot > observedOvershootNanos) {
                        observedOvershootNanos = Math.min(18_000_000L, overshoot);
                    } else {
                        // Gently decay overshoot estimate so we reclaim CPU if OS timer resolution improves
                        observedOvershootNanos = (observedOvershootNanos * 15L + overshoot) / 16L;
                    }
                } else {
                    Thread.onSpinWait();
                }
            }
        } finally {
            this.pacingThread = null;
        }
    }
}
