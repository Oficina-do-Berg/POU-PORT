package android.view;

import android.graphics.Canvas;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Android SurfaceHolder managing {@link Surface}, {@link Callback} lifecycle notifications,
 * and pluggable desktop canvas locking/posting for Pou's 60 Hz {@code Lgg;} game loop.
 */
public interface SurfaceHolder {

    interface Callback {
        void surfaceCreated(SurfaceHolder holder);
        void surfaceChanged(SurfaceHolder holder, int format, int width, int height);
        void surfaceDestroyed(SurfaceHolder holder);
    }

    interface CanvasBridge {
        Canvas lockCanvas(boolean hardware);
        void unlockCanvasAndPost(Canvas canvas);
    }

    void addCallback(Callback callback);
    void removeCallback(Callback callback);
    Surface getSurface();
    Canvas lockCanvas();
    Canvas lockHardwareCanvas();
    void unlockCanvasAndPost(Canvas canvas);

    /** Desktop-backed implementation of {@link SurfaceHolder}. */
    final class StubImpl implements SurfaceHolder {
        private final Surface surface = new Surface();
        private final CopyOnWriteArrayList<Callback> callbacks = new CopyOnWriteArrayList<>();
        private volatile CanvasBridge canvasBridge;

        public void setCanvasBridge(CanvasBridge canvasBridge) {
            this.canvasBridge = canvasBridge;
        }

        public void dispatchSurfaceCreated() {
            surface.setValid(true);
            for (Callback cb : callbacks) {
                cb.surfaceCreated(this);
            }
        }

        public void dispatchSurfaceChanged(int format, int width, int height) {
            for (Callback cb : callbacks) {
                cb.surfaceChanged(this, format, width, height);
            }
        }

        public void dispatchSurfaceDestroyed() {
            surface.setValid(false);
            for (Callback cb : callbacks) {
                cb.surfaceDestroyed(this);
            }
        }

        @Override
        public void addCallback(Callback callback) {
            if (callback != null) {
                callbacks.addIfAbsent(callback);
            }
        }

        @Override
        public void removeCallback(Callback callback) {
            callbacks.remove(callback);
        }

        @Override
        public Surface getSurface() {
            return surface;
        }

        @Override
        public Canvas lockCanvas() {
            CanvasBridge bridge = this.canvasBridge;
            return bridge != null ? bridge.lockCanvas(false) : new Canvas();
        }

        @Override
        public Canvas lockHardwareCanvas() {
            CanvasBridge bridge = this.canvasBridge;
            return bridge != null ? bridge.lockCanvas(true) : new Canvas();
        }

        @Override
        public void unlockCanvasAndPost(Canvas canvas) {
            CanvasBridge bridge = this.canvasBridge;
            if (bridge != null) {
                bridge.unlockCanvasAndPost(canvas);
            }
        }
    }
}
