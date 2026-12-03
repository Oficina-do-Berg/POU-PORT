package android.content;

import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.URI;

/**
 * Android ContentResolver handling {@code file://} and {@code FileProvider} {@code content://}
 * URIs inside the isolated PC save directories.
 */
public class ContentResolver {
    public OutputStream openOutputStream(Uri uri) throws FileNotFoundException {
        if (uri == null) {
            throw new FileNotFoundException("Uri is null");
        }
        File target = resolveUriToFile(uri);
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        return new FileOutputStream(target);
    }

    public ParcelFileDescriptor openFileDescriptor(Uri uri, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        if (uri == null) {
            throw new FileNotFoundException("Uri is null");
        }
        File target = resolveUriToFile(uri);
        int access = (mode != null && mode.contains("w"))
                ? ParcelFileDescriptor.MODE_READ_WRITE
                : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(target, access);
    }

    public ContentProviderClient acquireUnstableContentProviderClient(Uri uri) {
        return new ContentProviderClient();
    }

    private static File resolveUriToFile(Uri uri) throws FileNotFoundException {
        File mapped = FileProvider.resolveMappedUri(uri);
        if (mapped != null) {
            return mapped;
        }
        String scheme = uri.getScheme();
        if ("file".equalsIgnoreCase(scheme)) {
            try {
                return new File(new URI(uri.toString()));
            } catch (Exception e) {
                String path = uri.getPath();
                if (path != null) {
                    return new File(path);
                }
            }
        }
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) {
            return new File(path);
        }
        throw new FileNotFoundException("Cannot resolve URI to local file: " + uri);
    }
}
