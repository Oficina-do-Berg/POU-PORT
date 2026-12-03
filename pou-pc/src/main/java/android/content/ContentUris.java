package android.content;

import android.net.Uri;

/** Android ContentUris helper. */
public class ContentUris {
    public static Uri withAppendedId(Uri contentUri, long id) {
        if (contentUri == null) {
            return Uri.parse("content://unknown/" + id);
        }
        String s = contentUri.toString();
        return Uri.parse(s.endsWith("/") ? (s + id) : (s + "/" + id));
    }
}
