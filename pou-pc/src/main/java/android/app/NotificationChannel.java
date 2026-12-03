package android.app;

import android.media.AudioAttributes;
import android.net.Uri;

/** Android NotificationChannel shim. */
public final class NotificationChannel {
    private String id;
    private CharSequence name;
    private int importance;

    public NotificationChannel() {}

    public NotificationChannel(String id, CharSequence name, int importance) {
        this.id = id;
        this.name = name;
        this.importance = importance;
    }

    public void setSound(Uri sound, AudioAttributes audioAttributes) {}

    public String getId() { return id; }
    public CharSequence getName() { return name; }
    public int getImportance() { return importance; }
}
