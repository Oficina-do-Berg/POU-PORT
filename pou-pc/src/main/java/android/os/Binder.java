package android.os;

/** Android Binder helper shim. */
public class Binder implements IBinder {
    public static int getCallingUid() {
        return Process.myUid();
    }
}
