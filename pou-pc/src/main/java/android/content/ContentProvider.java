package android.content;

import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;

/** Minimal base Android ContentProvider shim. */
public abstract class ContentProvider {
    private Context context;

    public void attachInfo(Context context, ProviderInfo info) {
        this.context = context;
    }

    public Context getContext() {
        return context;
    }

    public boolean onCreate() {
        return true;
    }

    public abstract Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder);

    public abstract String getType(Uri uri);

    public abstract Uri insert(Uri uri, Object values);

    public abstract int delete(Uri uri, String selection, String[] selectionArgs);

    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        throw new FileNotFoundException("Not supported for " + uri);
    }
}
