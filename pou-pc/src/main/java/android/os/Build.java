package android.os;

/** Android Build info constants for desktop PC runtime. */
public class Build {
    public static String MANUFACTURER = "PC";
    public static String MODEL = "PouDesktop";
    public static String BRAND = "PC";
    public static String DEVICE = "Desktop";

    /** SDK version info. Uses API 30 so lockHardwareCanvas works while avoiding API 31/33/36 Android-only paths. */
    public static class VERSION {
        public static int SDK_INT = 30;
        public static String RELEASE = "11";
    }
}
