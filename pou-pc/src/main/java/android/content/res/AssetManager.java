package android.content.res;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import pou.pc.core.PouRuntimeConfig;

/**
 * Android AssetManager shim providing stream access to extracted asset directories,
 * an explicit APK archive, or the active {@link PouRuntimeConfig}.
 */
public class AssetManager {
    private final File assetsRoot;
    private final File apkFile;
    private final PouRuntimeConfig runtimeConfig;

    public AssetManager() {
        this(null, null, PouRuntimeConfig.getDefault());
    }

    public AssetManager(PouRuntimeConfig runtimeConfig) {
        this(null, null, Objects.requireNonNull(runtimeConfig, "runtimeConfig"));
    }

    private AssetManager(File assetsRoot, File apkFile, PouRuntimeConfig runtimeConfig) {
        this.assetsRoot = assetsRoot;
        this.apkFile = apkFile;
        this.runtimeConfig = runtimeConfig;
    }

    /** Create an AssetManager backed by an extracted assets directory. */
    public static AssetManager fromDirectory(File assetsDir) {
        return new AssetManager(Objects.requireNonNull(assetsDir, "assetsDir"), null, null);
    }

    /** Create an AssetManager reading {@code assets/<path>} directly from an APK/ZIP file. */
    public static AssetManager fromApk(File apkFile) {
        return new AssetManager(null, Objects.requireNonNull(apkFile, "apkFile"), null);
    }

    /** Open an asset using a path relative to {@code assets/} (e.g. {@code "fonts/Pou.ttf"}). */
    public InputStream open(String fileName) throws IOException {
        if (fileName == null) {
            throw new FileNotFoundException("Asset path is null");
        }
        String normalized = fileName.startsWith("/") ? fileName.substring(1) : fileName;
        if (assetsRoot != null) {
            File target = new File(assetsRoot, normalized);
            if (!target.isFile()) {
                throw new FileNotFoundException("Asset not found: " + fileName);
            }
            return new FileInputStream(target);
        }
        if (apkFile != null) {
            String zipPath = normalized.startsWith("assets/") ? normalized : "assets/" + normalized;
            try (ZipFile zip = new ZipFile(apkFile)) {
                ZipEntry entry = zip.getEntry(zipPath);
                if (entry == null) {
                    throw new FileNotFoundException("Asset not found in APK: " + zipPath);
                }
                try (InputStream is = zip.getInputStream(entry)) {
                    return new ByteArrayInputStream(is.readAllBytes());
                }
            }
        }
        if (runtimeConfig != null) {
            String entryPath = normalized.startsWith("assets/") ? normalized : "assets/" + normalized;
            return runtimeConfig.openApkEntry(entryPath);
        }
        throw new FileNotFoundException("No asset source configured for: " + fileName);
    }
}
