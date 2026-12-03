package android.os;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Android Handler dispatching Runnables to its {@link Looper} / desktop UI queue. */
public class Handler {
    private static final ScheduledExecutorService DELAYED_TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "pou-handler-timer");
        t.setDaemon(true);
        return t;
    });

    private final Looper looper;

    public Handler() {
        this(Looper.getMainLooper());
    }

    public Handler(Looper looper) {
        this.looper = looper != null ? looper : Looper.getMainLooper();
    }

    public Looper getLooper() {
        return looper;
    }

    public boolean post(Runnable r) {
        if (r == null) {
            return false;
        }
        looper.dispatch(r);
        return true;
    }

    public boolean postAtFrontOfQueue(Runnable r) {
        return post(r);
    }

    public boolean postDelayed(Runnable r, long delayMillis) {
        if (r == null) {
            return false;
        }
        if (delayMillis <= 0L) {
            return post(r);
        }
        DELAYED_TIMER.schedule(() -> post(r), delayMillis, TimeUnit.MILLISECONDS);
        return true;
    }
}
