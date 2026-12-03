package android.view;

import android.content.Context;

/**
 * Android {@link GestureDetector} dispatching single-tap, scroll, fling, and press events
 * to an {@link OnGestureListener}.
 */
public class GestureDetector {

    public interface OnGestureListener {
        boolean onDown(MotionEvent e);
        void onShowPress(MotionEvent e);
        boolean onSingleTapUp(MotionEvent e);
        boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY);
        void onLongPress(MotionEvent e);
        boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY);
    }

    private final OnGestureListener listener;
    private boolean longpressEnabled = true;
    private MotionEvent downEvent;
    private float lastX;
    private float lastY;
    private float downX;
    private float downY;
    private boolean scrolled;
    private long lastTimeMs;
    private float lastVelX;
    private float lastVelY;

    public GestureDetector() {
        this.listener = null;
    }

    public GestureDetector(Context context, OnGestureListener listener) {
        this.listener = listener;
    }

    public void setIsLongpressEnabled(boolean isLongpressEnabled) {
        this.longpressEnabled = isLongpressEnabled;
    }

    public boolean isLongpressEnabled() {
        return longpressEnabled;
    }

    public boolean onTouchEvent(MotionEvent ev) {
        if (listener == null || ev == null) {
            return false;
        }
        float x = ev.getX();
        float y = ev.getY();
        long now = ev.getEventTime();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downEvent = ev;
                downX = x;
                downY = y;
                lastX = x;
                lastY = y;
                lastTimeMs = now;
                lastVelX = 0.0f;
                lastVelY = 0.0f;
                scrolled = false;
                return listener.onDown(ev);
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = lastX - x;
                float dy = lastY - y;
                long dt = Math.max(1L, now - lastTimeMs);
                lastVelX = ((x - lastX) / dt) * 1000.0f;
                lastVelY = ((y - lastY) / dt) * 1000.0f;
                lastX = x;
                lastY = y;
                lastTimeMs = now;
                float totalDist = (float) Math.hypot(x - downX, y - downY);
                if (scrolled || totalDist > 8.0f) {
                    scrolled = true;
                    return listener.onScroll(downEvent != null ? downEvent : ev, ev, dx, dy);
                }
                return false;
            }
            case MotionEvent.ACTION_UP -> {
                if (scrolled) {
                    if (Math.hypot(lastVelX, lastVelY) > 50.0) {
                        return listener.onFling(downEvent != null ? downEvent : ev, ev, lastVelX, lastVelY);
                    }
                    return false;
                }
                return listener.onSingleTapUp(ev);
            }
            case MotionEvent.ACTION_CANCEL -> {
                downEvent = null;
                scrolled = false;
                return false;
            }
            default -> {
                return false;
            }
        }
    }
}
