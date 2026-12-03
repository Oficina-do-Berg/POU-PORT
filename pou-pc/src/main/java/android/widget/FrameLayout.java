package android.widget;

import android.content.Context;
import android.view.ViewGroup;

/** Android FrameLayout container with gravity-aware {@link LayoutParams}. */
public class FrameLayout extends ViewGroup {

    public static class LayoutParams extends ViewGroup.LayoutParams {
        public static final int UNSPECIFIED_GRAVITY = -1;
        public int gravity = UNSPECIFIED_GRAVITY;

        public LayoutParams() {
            super(MATCH_PARENT, MATCH_PARENT);
        }

        public LayoutParams(int width, int height) {
            super(width, height);
        }

        public LayoutParams(int width, int height, int gravity) {
            super(width, height);
            this.gravity = gravity;
        }
    }

    public FrameLayout() {
        super();
    }

    public FrameLayout(Context context) {
        super(context);
    }
}
