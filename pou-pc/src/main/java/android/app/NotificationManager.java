package android.app;

/** Android NotificationManager safe no-op shim. */
public class NotificationManager {
    public void createNotificationChannel(NotificationChannel channel) {}
    public void notify(int id, Notification notification) {}
    public void cancelAll() {}
    public boolean areNotificationsEnabled() {
        return true;
    }
}
