package android.provider;

import android.content.ContentResolver;

/** Android Settings provider shim returning PC-appropriate defaults (e.g. airplane mode off). */
public final class Settings {
    public static final class System {
        public static final String AIRPLANE_MODE_ON = "airplane_mode_on";

        public static int getInt(ContentResolver cr, String name, int def) {
            if (AIRPLANE_MODE_ON.equals(name)) {
                return 0;
            }
            return def;
        }
    }
}
