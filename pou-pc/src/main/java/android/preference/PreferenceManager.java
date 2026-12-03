package android.preference;

import android.content.Context;
import android.content.SharedPreferences;
import pou.pc.core.PouRuntimeConfig;

/** Android PreferenceManager providing persistent default {@link SharedPreferences}. */
public class PreferenceManager {
    public static final String DEFAULT_PREFS_NAME = "me.pou.app_preferences";

    public static SharedPreferences getDefaultSharedPreferences(Context context) {
        if (context != null) {
            return context.getSharedPreferences(DEFAULT_PREFS_NAME, 0);
        }
        return PouRuntimeConfig.getDefault().getPreferencesRegistry().getSharedPreferences(DEFAULT_PREFS_NAME);
    }
}
