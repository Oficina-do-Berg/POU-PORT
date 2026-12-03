package android.os;

import java.io.File;
import pou.pc.core.PouRuntimeConfig;

/** Android Environment redirecting external storage into the isolated PC save root. */
public class Environment {
    public static final String MEDIA_MOUNTED = "mounted";

    public static File getExternalStorageDirectory() {
        return PouRuntimeConfig.getDefault().getExternalStorageDir().toFile();
    }

    public static String getExternalStorageState() {
        return MEDIA_MOUNTED;
    }
}
