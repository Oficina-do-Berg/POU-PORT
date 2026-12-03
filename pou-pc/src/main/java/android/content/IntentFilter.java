package android.content;

import java.util.ArrayList;
import java.util.List;

/** Android IntentFilter storing broadcast action filters. */
public class IntentFilter {
    private final List<String> actions = new ArrayList<>();

    public IntentFilter() {}

    public IntentFilter(String action) {
        if (action != null) {
            actions.add(action);
        }
    }

    public void addAction(String action) {
        if (action != null) {
            actions.add(action);
        }
    }

    public boolean hasAction(String action) {
        return actions.contains(action);
    }
}
