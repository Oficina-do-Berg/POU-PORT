package android.view;

import android.content.Context;

/** Android SurfaceView extending {@link View} and exposing a desktop-backed {@link SurfaceHolder}. */
public class SurfaceView extends View {
    private final SurfaceHolder.StubImpl holder = new SurfaceHolder.StubImpl();

    public SurfaceView() {
        super();
    }

    public SurfaceView(Context context) {
        super(context);
    }

    public SurfaceHolder getHolder() {
        return holder;
    }

    public SurfaceHolder.StubImpl getHolderImpl() {
        return holder;
    }

    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }
}
