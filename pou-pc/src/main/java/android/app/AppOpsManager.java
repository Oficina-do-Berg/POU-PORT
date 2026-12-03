package android.app;

/** Android AppOpsManager runtime permission check shim returning {@code MODE_ALLOWED (0)}. */
public class AppOpsManager {
    public static final int MODE_ALLOWED = 0;

    public static String permissionToOp(String permission) {
        if (permission == null) {
            return null;
        }
        int dot = permission.lastIndexOf('.');
        String tail = dot >= 0 ? permission.substring(dot + 1) : permission;
        return "android:" + tail.toLowerCase();
    }

    public int checkOpNoThrow(String op, int uid, String packageName) {
        return MODE_ALLOWED;
    }

    public int noteProxyOpNoThrow(String op, String proxiedPackageName) {
        return MODE_ALLOWED;
    }
}
