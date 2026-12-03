package android.os;

/** Android Process metadata and priority shim. */
public class Process {
    public static int myPid() {
        return (int) ProcessHandle.current().pid();
    }

    public static int myUid() {
        return 1000;
    }

    @SuppressWarnings("deprecation")
    public static int myTid() {
        return (int) Thread.currentThread().getId();
    }

    public static void setThreadPriority(int priority) {}
}
