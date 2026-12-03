package android.window;

import java.util.ArrayList;
import java.util.List;

/** Android API 33+ back callback dispatcher supporting priority registration and dispatch. */
public interface OnBackInvokedDispatcher {
    int PRIORITY_DEFAULT = 0;
    int PRIORITY_OVERLAY = 1000000;

    void registerOnBackInvokedCallback(int priority, OnBackInvokedCallback callback);

    default void unregisterOnBackInvokedCallback(OnBackInvokedCallback callback) {}

    final class StubImpl implements OnBackInvokedDispatcher {
        private record Entry(int priority, OnBackInvokedCallback callback) {}

        private final List<Entry> callbacks = new ArrayList<>();

        @Override
        public synchronized void registerOnBackInvokedCallback(int priority, OnBackInvokedCallback callback) {
            if (callback != null) {
                callbacks.removeIf(e -> e.callback == callback);
                callbacks.add(new Entry(priority, callback));
            }
        }

        @Override
        public synchronized void unregisterOnBackInvokedCallback(OnBackInvokedCallback callback) {
            callbacks.removeIf(e -> e.callback == callback);
        }

        public synchronized boolean dispatchBackInvoked() {
            if (callbacks.isEmpty()) {
                return false;
            }
            Entry top = callbacks.get(callbacks.size() - 1);
            for (Entry e : callbacks) {
                if (e.priority >= top.priority) {
                    top = e;
                }
            }
            top.callback.onBackInvoked();
            return true;
        }
    }
}
