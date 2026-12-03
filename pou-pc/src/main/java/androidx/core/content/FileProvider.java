package androidx.core.content;

import android.content.ContentProvider;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compatibility implementation of {@code androidx.core.content.FileProvider} including the
 * R8-minified static entry point {@link #h(Context, String, File)} called directly by {@code me.pou.app.App}.
 */
public class FileProvider extends ContentProvider {
    private static final Map<String, File> URI_TO_FILE = new ConcurrentHashMap<>();

    public FileProvider() {}

    /** R8-obfuscated static entry point for {@code FileProvider.getUriForFile(...)}. */
    public static Uri h(Context context, String authority, File file) {
        return getUriForFile(context, authority, file);
    }

    public static Uri getUriForFile(Context context, String authority, File file) {
        if (authority == null || authority.isBlank()) {
            authority = (context != null ? context.getPackageName() : "me.pou.app") + ".provider";
        }
        if (file == null) {
            throw new IllegalArgumentException("file is null");
        }
        File absFile = file.getAbsoluteFile();
        String rel = absFile.getName();
        String baseName = rel.isEmpty() ? "file" : URLEncoder.encode(rel, StandardCharsets.UTF_8);
        String key = absFile.getPath();
        String encodedPath = Integer.toHexString(key.hashCode()) + "/" + baseName;
        Uri uri = new Uri.Builder()
                .scheme("content")
                .authority(authority)
                .appendPath("files")
                .appendPath(encodedPath)
                .build();
        URI_TO_FILE.put(uri.toString(), absFile);
        return uri;
    }

    public static File resolveMappedUri(Uri uri) {
        return uri == null ? null : URI_TO_FILE.get(uri.toString());
    }

    @Override
    public void attachInfo(Context context, ProviderInfo info) {
        super.attachInfo(context, info);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return new Cursor.StubImpl();
    }

    @Override
    public String getType(Uri uri) {
        File f = resolveMappedUri(uri);
        String name = f != null ? f.getName().toLowerCase() : "";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, Object values) {
        throw new UnsupportedOperationException("No external inserts");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        File f = resolveMappedUri(uri);
        return (f != null && f.delete()) ? 1 : 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolveMappedUri(uri);
        if (f == null) {
            throw new FileNotFoundException("Unmapped FileProvider URI: " + uri);
        }
        int access = (mode != null && mode.contains("w"))
                ? ParcelFileDescriptor.MODE_READ_WRITE
                : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(f, access);
    }
}
