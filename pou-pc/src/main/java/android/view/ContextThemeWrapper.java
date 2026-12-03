package android.view;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;

/**
 * Android ContextThemeWrapper supporting override configuration (e.g. Pou's runtime locale
 * selection in {@code App.attachBaseContext}).
 */
public class ContextThemeWrapper extends ContextWrapper {
    private int themeResId;
    private Configuration overrideConfiguration;

    public ContextThemeWrapper() {
        super();
    }

    public ContextThemeWrapper(Context base, int themeResId) {
        super(base);
        this.themeResId = themeResId;
    }

    public int getThemeResId() {
        return themeResId;
    }

    public void applyOverrideConfiguration(Configuration overrideConfiguration) {
        if (overrideConfiguration != null) {
            this.overrideConfiguration = new Configuration(overrideConfiguration);
            getResources().updateConfiguration(this.overrideConfiguration, null);
        }
    }

    public Configuration getOverrideConfiguration() {
        return overrideConfiguration;
    }
}
