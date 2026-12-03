package android.app;

import android.content.Context;
import android.content.Intent;

/** Minimal Android PendingIntent shim. */
public class PendingIntent {
    private final Intent intent;
    private final int requestCode;

    public PendingIntent() {
        this(null, 0);
    }

    private PendingIntent(Intent intent, int requestCode) {
        this.intent = intent;
        this.requestCode = requestCode;
    }

    public static PendingIntent getActivity(Context context, int requestCode, Intent intent, int flags) {
        return new PendingIntent(intent, requestCode);
    }

    public static PendingIntent getBroadcast(Context context, int requestCode, Intent intent, int flags) {
        return new PendingIntent(intent, requestCode);
    }

    public Intent getIntent() {
        return intent;
    }

    public int getRequestCode() {
        return requestCode;
    }
}
