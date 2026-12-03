package android.util;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Android Log shim routing log messages cleanly to standard output / stderr. */
public final class Log {
    private Log() {}

    public static int v(String tag, String msg) {
        return 0;
    }

    public static int v(String tag, String msg, Throwable tr) {
        return 0;
    }

    public static int d(String tag, String msg) {
        return 0;
    }

    public static int i(String tag, String msg) {
        return 0;
    }

    public static int w(String tag, String msg) {
        System.err.println("[WARN/" + tag + "] " + msg);
        return 0;
    }

    public static int w(String tag, String msg, Throwable tr) {
        System.err.println("[WARN/" + tag + "] " + msg + formatThrowable(tr));
        return 0;
    }

    public static int e(String tag, String msg) {
        System.err.println("[ERROR/" + tag + "] " + msg);
        return 0;
    }

    public static int e(String tag, String msg, Throwable tr) {
        System.err.println("[ERROR/" + tag + "] " + msg + formatThrowable(tr));
        return 0;
    }

    private static String formatThrowable(Throwable tr) {
        if (tr == null) {
            return "";
        }
        StringWriter sw = new StringWriter();
        tr.printStackTrace(new PrintWriter(sw));
        return "\n" + sw;
    }
}
