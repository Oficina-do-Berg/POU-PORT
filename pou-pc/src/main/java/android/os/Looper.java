package android.os;

import pou.pc.core.PouRuntimeConfig;

/** Android Looper backed by the desktop UI dispatcher or daemon scheduler. */
public class Looper {
    private static final Looper MAIN_LOOPER = new Looper(true);
    private static final ThreadLocal<Looper> THREAD_LOOPER = new ThreadLocal<>();

    private final boolean main;

    public Looper() {
        this(false);
    }

    private Looper(boolean main) {
        this.main = main;
    }

    public static Looper getMainLooper() {
        return MAIN_LOOPER;
    }

    public static void prepare() {
        if (THREAD_LOOPER.get() == null) {
            THREAD_LOOPER.set(new Looper(false));
        }
    }

    public static Looper myLooper() {
        Looper l = THREAD_LOOPER.get();
        return l != null ? l : MAIN_LOOPER;
    }

    public boolean isMain() {
        return main;
    }

    void dispatch(Runnable r) {
        PouRuntimeConfig.getDefault().postToUiThread(r);
    }
}
