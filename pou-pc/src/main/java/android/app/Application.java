package android.app;

import android.content.Context;
import android.content.ContextWrapper;
import java.util.concurrent.CopyOnWriteArrayList;

/** Android Application base class with activity lifecycle callback registration. */
public class Application extends ContextWrapper {

    public interface ActivityLifecycleCallbacks {}

    private final CopyOnWriteArrayList<ActivityLifecycleCallbacks> lifecycleCallbacks =
            new CopyOnWriteArrayList<>();

    public Application() {
        super();
    }

    public Application(Context base) {
        super(base);
    }

    public void registerActivityLifecycleCallbacks(ActivityLifecycleCallbacks callback) {
        if (callback != null) {
            lifecycleCallbacks.addIfAbsent(callback);
        }
    }

    public void unregisterActivityLifecycleCallbacks(ActivityLifecycleCallbacks callback) {
        lifecycleCallbacks.remove(callback);
    }
}
