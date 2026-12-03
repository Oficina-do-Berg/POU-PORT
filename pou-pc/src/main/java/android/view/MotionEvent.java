package android.view;

import android.os.SystemClock;

/**
 * Multi-touch Android {@link MotionEvent} supporting 1 and 2+ simultaneous pointers
 * with {@link #ACTION_DOWN}, {@link #ACTION_UP}, {@link #ACTION_MOVE},
 * {@link #ACTION_CANCEL}, {@link #ACTION_POINTER_DOWN}, and {@link #ACTION_POINTER_UP}.
 */
public class MotionEvent {
    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int ACTION_MOVE = 2;
    public static final int ACTION_CANCEL = 3;
    public static final int ACTION_POINTER_DOWN = 5;
    public static final int ACTION_POINTER_UP = 6;

    public static final int ACTION_MASK = 0xFF;
    public static final int ACTION_POINTER_INDEX_MASK = 0xFF00;
    public static final int ACTION_POINTER_INDEX_SHIFT = 8;

    private int action;
    private long eventTimeMs;
    private int[] pointerIds;
    private float[] xs;
    private float[] ys;

    public MotionEvent() {
        this(ACTION_DOWN, SystemClock.elapsedRealtime(), new int[] { 0 }, new float[] { 0.0f }, new float[] { 0.0f });
    }

    private MotionEvent(int action, long eventTimeMs, int[] pointerIds, float[] xs, float[] ys) {
        this.action = action;
        this.eventTimeMs = eventTimeMs;
        this.pointerIds = pointerIds;
        this.xs = xs;
        this.ys = ys;
    }

    public static MotionEvent obtain(int action, float x, float y) {
        return new MotionEvent(
                action,
                SystemClock.elapsedRealtime(),
                new int[] { 0 },
                new float[] { x },
                new float[] { y });
    }

    public static MotionEvent obtain(int action, int[] pointerIds, float[] xs, float[] ys) {
        return obtain(action, SystemClock.elapsedRealtime(), pointerIds, xs, ys);
    }

    public static MotionEvent obtain(int action, long eventTimeMs, int[] pointerIds, float[] xs, float[] ys) {
        if (pointerIds == null || xs == null || ys == null
                || pointerIds.length == 0
                || pointerIds.length != xs.length
                || pointerIds.length != ys.length) {
            throw new IllegalArgumentException("Invalid pointer arrays");
        }
        return new MotionEvent(action, eventTimeMs, pointerIds.clone(), xs.clone(), ys.clone());
    }

    public int getAction() {
        return action;
    }

    public int getActionMasked() {
        return action & ACTION_MASK;
    }

    public int getActionIndex() {
        return (action & ACTION_POINTER_INDEX_MASK) >> ACTION_POINTER_INDEX_SHIFT;
    }

    public int getPointerCount() {
        return pointerIds.length;
    }

    public int getPointerId(int pointerIndex) {
        return pointerIds[pointerIndex];
    }

    public float getX() {
        return xs.length > 0 ? xs[0] : 0.0f;
    }

    public float getX(int pointerIndex) {
        return xs[pointerIndex];
    }

    public float getY() {
        return ys.length > 0 ? ys[0] : 0.0f;
    }

    public float getY(int pointerIndex) {
        return ys[pointerIndex];
    }

    public long getEventTime() {
        return eventTimeMs;
    }
}
