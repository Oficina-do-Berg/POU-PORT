package pou.pc.core;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.view.Surface;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 60 Hz keyboard/gamepad accelerometer simulator feeding Android {@link SensorEvent} updates
 * to active {@link SensorEventListener}s while honoring Pou's rotation axis conventions
 * (verified across Food Drop {@code Lj21}, Cliff Jump {@code Lvy3}, and Sky Jump {@code Lxj3}).
 *
 * <p>Logical desktop coordinates: {@code tiltX < 0} tilts Pou LEFT, {@code tiltX > 0} tilts
 * Pou RIGHT. When {@code displayOrientation == ROTATION_0}, Android's accelerometer returns
 * {@code values[0] = -tiltX} because Pou multiplies {@code -values[0]} for horizontal velocity.</p>
 */
public final class TiltController {
    private static final float GRAVITY_Z = 9.81f;
    private static final float DEFAULT_KEY_STRENGTH = 4.5f;
    private static final float SMOOTHING_ALPHA = 0.28f;
    private static final long TICK_INTERVAL_MS = 16L;

    private final PouRuntimeConfig runtimeConfig;
    private final Sensor accelerometer = new Sensor(Sensor.TYPE_ACCELEROMETER, "PC Keyboard Tilt");
    private final CopyOnWriteArrayList<SensorEventListener> listeners = new CopyOnWriteArrayList<>();

    private float targetTiltX;
    private float targetTiltY;
    private float currentTiltX;
    private float currentTiltY;
    private float keyTiltStrength = DEFAULT_KEY_STRENGTH;
    private boolean rawOverride;
    private float rawX;
    private float rawY;
    private float rawZ = GRAVITY_Z;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> tickerTask;
    private final Object stateLock = new Object();

    public TiltController(PouRuntimeConfig runtimeConfig) {
        this.runtimeConfig = runtimeConfig;
    }

    public Sensor getAccelerometer() {
        return accelerometer;
    }

    public void setKeyTiltStrength(float keyTiltStrength) {
        synchronized (stateLock) {
            this.keyTiltStrength = Math.abs(keyTiltStrength);
        }
    }

    /**
     * Sets target keyboard tilt directly: negative {@code tiltX} tilts Pou LEFT,
     * positive {@code tiltX} tilts Pou RIGHT. Interpolated smoothly at 60 Hz.
     */
    public void setKeyboardTilt(float tiltX, float tiltY) {
        synchronized (stateLock) {
            this.rawOverride = false;
            this.targetTiltX = tiltX;
            this.targetTiltY = tiltY;
        }
    }

    /** Convenience helper mapping pressed arrow/WASD keys to smooth tilt targets. */
    public void setKeyboardDirection(boolean left, boolean right, boolean up, boolean down) {
        synchronized (stateLock) {
            float tx = (right ? 1.0f : 0.0f) - (left ? 1.0f : 0.0f);
            float ty = (down ? 1.0f : 0.0f) - (up ? 1.0f : 0.0f);
            this.rawOverride = false;
            this.targetTiltX = tx * keyTiltStrength;
            this.targetTiltY = ty * keyTiltStrength;
        }
    }

    /** Sets raw accelerometer vector directly (for deterministic tests or gamepad sensors). */
    public void setRawAccelerometerValues(float x, float y, float z) {
        synchronized (stateLock) {
            this.rawOverride = true;
            this.rawX = x;
            this.rawY = y;
            this.rawZ = z;
        }
    }

    /** Snap interpolation immediately to the target values (useful in tests or instant reset). */
    public void snapToTarget() {
        synchronized (stateLock) {
            this.currentTiltX = this.targetTiltX;
            this.currentTiltY = this.targetTiltY;
        }
    }

    public boolean registerListener(SensorEventListener listener) {
        if (listener == null) {
            return false;
        }
        listeners.addIfAbsent(listener);
        ensureTickerRunning();
        return true;
    }

    public void unregisterListener(SensorEventListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
        if (listeners.isEmpty()) {
            stopTicker();
        }
    }

    public boolean hasListeners() {
        return !listeners.isEmpty();
    }

    /** Advances interpolation by one tick and dispatches a {@link SensorEvent} to active listeners. */
    public void stepAndDispatchNow() {
        float[] vec = nextSensorVector(SMOOTHING_ALPHA);
        dispatchVector(vec);
    }

    /** Advances directly to target without smoothing and dispatches immediately. */
    public void dispatchImmediateTargetNow() {
        float[] vec = nextSensorVector(1.0f);
        dispatchVector(vec);
    }

    public float[] sampleCurrentVector() {
        synchronized (stateLock) {
            if (rawOverride) {
                return new float[] { rawX, rawY, rawZ };
            }
            return mapLogicalTiltToSensorAxes(currentTiltX, currentTiltY, runtimeConfig.getDisplayRotation());
        }
    }

    private float[] nextSensorVector(float alpha) {
        synchronized (stateLock) {
            if (rawOverride) {
                return new float[] { rawX, rawY, rawZ };
            }
            currentTiltX += (targetTiltX - currentTiltX) * alpha;
            currentTiltY += (targetTiltY - currentTiltY) * alpha;
            if (Math.abs(targetTiltX - currentTiltX) < 1e-4f) {
                currentTiltX = targetTiltX;
            }
            if (Math.abs(targetTiltY - currentTiltY) < 1e-4f) {
                currentTiltY = targetTiltY;
            }
            return mapLogicalTiltToSensorAxes(currentTiltX, currentTiltY, runtimeConfig.getDisplayRotation());
        }
    }

    /**
     * Converts logical screen-space tilt ({@code tiltX < 0} = LEFT, {@code tiltX > 0} = RIGHT)
     * into raw Android {@link SensorEvent#values} matching {@code rotation} in Pou's minigames.
     */
    public static float[] mapLogicalTiltToSensorAxes(float tiltX, float tiltY, int rotation) {
        return switch (rotation) {
            case Surface.ROTATION_90 -> new float[] { tiltY, tiltX, GRAVITY_Z };
            case Surface.ROTATION_180 -> new float[] { tiltX, -tiltY, GRAVITY_Z };
            case Surface.ROTATION_270 -> new float[] { -tiltY, -tiltX, GRAVITY_Z };
            default -> new float[] { -tiltX, tiltY, GRAVITY_Z };
        };
    }

    private void dispatchVector(float[] vec) {
        if (listeners.isEmpty()) {
            return;
        }
        SensorEvent event = new SensorEvent(accelerometer, vec, System.nanoTime());
        for (SensorEventListener listener : listeners) {
            listener.onSensorChanged(event);
        }
    }

    private synchronized void ensureTickerRunning() {
        if (listeners.isEmpty()) {
            return;
        }
        if (scheduler == null || scheduler.isShutdown()) {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "pou-tilt-sensor");
                t.setDaemon(true);
                return t;
            });
        }
        if (tickerTask == null || tickerTask.isCancelled() || tickerTask.isDone()) {
            tickerTask = scheduler.scheduleAtFixedRate(
                    this::stepAndDispatchNow, 0L, TICK_INTERVAL_MS, TimeUnit.MILLISECONDS);
        }
    }

    private synchronized void stopTicker() {
        if (tickerTask != null) {
            tickerTask.cancel(false);
            tickerTask = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }
}
