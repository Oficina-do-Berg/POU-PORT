package android.content;

import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.RemoteException;

/** Minimal Android ContentProviderClient shim. */
public class ContentProviderClient implements AutoCloseable {
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder, CancellationSignal cancellationSignal) throws RemoteException {
        return new Cursor.StubImpl();
    }

    @Override
    public void close() {}
}
