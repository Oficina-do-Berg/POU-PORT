package android.app;

/** Minimal Android AlarmManager no-op shim. */
public class AlarmManager {
    public void set(int type, long triggerAtMillis, PendingIntent operation) {}
    public void cancel(PendingIntent operation) {}
}
