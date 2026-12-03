package android.view;

import android.util.DisplayMetrics;
import pou.pc.core.PouRuntimeConfig;

/** Android Display shim returning metrics and rotation from {@link PouRuntimeConfig}. */
public class Display {
    private final PouRuntimeConfig runtimeConfig;

    public Display() {
        this(PouRuntimeConfig.getDefault());
    }

    public Display(PouRuntimeConfig runtimeConfig) {
        this.runtimeConfig = runtimeConfig != null ? runtimeConfig : PouRuntimeConfig.getDefault();
    }

    public void getMetrics(DisplayMetrics outMetrics) {
        runtimeConfig.populateDisplayMetrics(outMetrics);
    }

    public int getOrientation() {
        return runtimeConfig.getDisplayRotation();
    }

    public int getRotation() {
        return runtimeConfig.getDisplayRotation();
    }
}
