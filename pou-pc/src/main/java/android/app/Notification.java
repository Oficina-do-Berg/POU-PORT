package android.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

/** Android Notification, Style, BigPictureStyle, and Builder shims. */
public class Notification {

    public static class Style {
        public Style() {}
    }

    public static class BigPictureStyle extends Style {
        public BigPictureStyle() {}

        public BigPictureStyle bigPicture(Bitmap b) {
            return this;
        }

        public BigPictureStyle bigLargeIcon(Bitmap b) {
            return this;
        }

        public BigPictureStyle showBigPictureWhenCollapsed(boolean show) {
            return this;
        }
    }

    public static class Builder {
        public Builder() {}

        public Builder(Context context) {}

        public Builder(Context context, String channelId) {}

        public Builder setPriority(int pri) { return this; }
        public Builder setSound(Uri sound) { return this; }
        public Builder setTicker(CharSequence tickerText) { return this; }
        public Builder setContentTitle(CharSequence title) { return this; }
        public Builder setContentText(CharSequence text) { return this; }
        public Builder setContentIntent(PendingIntent intent) { return this; }
        public Builder setAutoCancel(boolean autoCancel) { return this; }
        public Builder setSmallIcon(int icon) { return this; }
        public Builder setLargeIcon(Bitmap icon) { return this; }
        public Builder setStyle(Style style) { return this; }

        public Notification build() {
            return new Notification();
        }
    }
}
