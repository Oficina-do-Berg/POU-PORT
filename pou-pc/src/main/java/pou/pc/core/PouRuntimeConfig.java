package pou.pc.core;

import android.app.AlertDialog;
import android.content.Intent;
import android.util.DisplayMetrics;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.swing.SwingUtilities;
import pou.pc.res.ArscTable;

/**
 * Central configuration and desktop-bridge registry for the Pou PC compatibility runtime.
 * Isolates save/cache storage under a configurable user-data directory and connects
 * Android framework shims (resources, UI dispatch, dialogs, toasts, orientation, sensors)
 * to desktop windowing or headless tests.
 */
public final class PouRuntimeConfig implements AutoCloseable {
    private static volatile PouRuntimeConfig defaultInstance = new PouRuntimeConfig();

    public interface OrientationListener {
        void onRequestedOrientationChanged(int requestedOrientation);
    }

    public interface ToastListener {
        void onToastShown(CharSequence text, int duration);
    }

    public interface DialogListener {
        void onDialogShown(AlertDialog dialog);
        void onDialogDismissed(AlertDialog dialog);
    }

    public interface IntentListener {
        void onStartActivity(Intent intent);
    }

    private Path saveRoot;
    private Path apkPath;
    private Path assetsDir;
    private Path resDir;
    private ZipFile cachedApkZip;
    private ArscTable arscTable;
    private Locale locale = Locale.getDefault();

    private int displayWidthPx = 1080;
    private int displayHeightPx = 1920;
    private float density = 3.0f;
    private int displayRotation = 0;

    private boolean headless = Boolean.getBoolean("java.awt.headless");
    private boolean useSwingUi = !Boolean.getBoolean("java.awt.headless");
    private final Object lock = new Object();

    private final CopyOnWriteArrayList<OrientationListener> orientationListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<ToastListener> toastListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<DialogListener> dialogListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<IntentListener> intentListeners = new CopyOnWriteArrayList<>();
    private volatile Consumer<Runnable> uiDispatcher;
    private volatile Runnable finishCallback;
    private volatile ExecutorService headlessUiExecutor;
    private final PreferencesStore.Registry preferencesRegistry = new PreferencesStore.Registry(this);
    private final TiltController tiltController = new TiltController(this);

    public PouRuntimeConfig() {
        String propRoot = System.getProperty("pou.userdata");
        this.saveRoot = propRoot != null && !propRoot.isBlank()
                ? Paths.get(propRoot).toAbsolutePath()
                : Paths.get("saves").toAbsolutePath();
    }

    public static PouRuntimeConfig getDefault() {
        return defaultInstance;
    }

    public static void setDefault(PouRuntimeConfig config) {
        defaultInstance = Objects.requireNonNull(config, "config");
    }

    public Path getSaveRoot() {
        return saveRoot;
    }

    public PouRuntimeConfig setSaveRoot(Path saveRoot) {
        this.saveRoot = Objects.requireNonNull(saveRoot, "saveRoot").toAbsolutePath();
        return this;
    }

    public Path getPrefsDir() {
        return ensureDir(saveRoot.resolve("prefs"));
    }

    public Path getFilesDir() {
        return ensureDir(saveRoot.resolve("files"));
    }

    public Path getCacheDir() {
        return ensureDir(saveRoot.resolve("cache"));
    }

    public Path getDataDir() {
        return ensureDir(saveRoot);
    }

    public Path getExternalStorageDir() {
        return ensureDir(saveRoot.resolve("external_storage"));
    }

    public Path getExternalFilesDir(String type) {
        Path base = ensureDir(saveRoot.resolve("external_files"));
        return (type == null || type.isBlank()) ? base : ensureDir(base.resolve(type));
    }

    public Path getExternalCacheDir() {
        return ensureDir(saveRoot.resolve("external_cache"));
    }

    private static Path ensureDir(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create runtime directory: " + dir, e);
        }
        return dir;
    }

    public PouRuntimeConfig setApkPath(Path apkPath) {
        synchronized (lock) {
            closeApkZipQuietly();
            this.apkPath = apkPath;
            this.arscTable = null;
        }
        return this;
    }

    public Path getApkPath() {
        return apkPath;
    }

    public PouRuntimeConfig setAssetsDir(Path assetsDir) {
        this.assetsDir = assetsDir;
        return this;
    }

    public Path getAssetsDir() {
        return assetsDir;
    }

    public PouRuntimeConfig setResDir(Path resDir) {
        this.resDir = resDir;
        return this;
    }

    public Path getResDir() {
        return resDir;
    }

    public PouRuntimeConfig setArscTable(ArscTable table) {
        synchronized (lock) {
            this.arscTable = table;
        }
        return this;
    }

    public ArscTable getArscTable() {
        synchronized (lock) {
            if (arscTable != null) {
                return arscTable;
            }
            if (resDir != null) {
                Path candidate = resDir.resolve("resources.arsc");
                if (Files.isRegularFile(candidate)) {
                    try {
                        arscTable = ArscTable.parse(Files.readAllBytes(candidate));
                        return arscTable;
                    } catch (IOException e) {
                        throw new IllegalStateException("Failed reading " + candidate, e);
                    }
                }
            }
            Path apk = this.apkPath;
            if (apk != null && Files.isRegularFile(apk)) {
                try {
                    ZipFile zip = getOrOpenApkZip();
                    if (zip != null) {
                        arscTable = ArscTable.fromZip(zip);
                        return arscTable;
                    }
                } catch (IOException e) {
                    throw new IllegalStateException("Failed parsing resources.arsc from " + apk, e);
                }
            }
            return null;
        }
    }

    /**
     * Opens an APK resource or asset entry (e.g. {@code "res/l-.xml"} or {@code "assets/fonts/Pou.ttf"}).
     */
    public InputStream openApkEntry(String entryPath) throws IOException {
        if (entryPath == null || entryPath.isBlank()) {
            throw new FileNotFoundException("Empty APK entry path");
        }
        String normalized = entryPath.startsWith("/") ? entryPath.substring(1) : entryPath;
        if (assetsDir != null && normalized.startsWith("assets/")) {
            Path p = assetsDir.resolve(normalized.substring("assets/".length()));
            if (Files.isRegularFile(p)) {
                return new FileInputStream(p.toFile());
            }
        }
        if (resDir != null) {
            Path p = resDir.resolve(normalized);
            if (!Files.isRegularFile(p) && normalized.startsWith("res/")) {
                p = resDir.resolve(normalized.substring("res/".length()));
            }
            if (Files.isRegularFile(p)) {
                return new FileInputStream(p.toFile());
            }
        }
        synchronized (lock) {
            ZipFile zip = getOrOpenApkZip();
            if (zip != null) {
                ZipEntry entry = zip.getEntry(normalized);
                if (entry == null) {
                    throw new FileNotFoundException("APK entry not found: " + normalized);
                }
                try (InputStream is = zip.getInputStream(entry)) {
                    return new ByteArrayInputStream(is.readAllBytes());
                }
            }
        }
        File direct = new File(normalized);
        if (direct.isFile()) {
            return new FileInputStream(direct);
        }
        throw new FileNotFoundException("Entry not found: " + normalized);
    }

    private ZipFile getOrOpenApkZip() throws IOException {
        if (cachedApkZip != null) {
            return cachedApkZip;
        }
        if (apkPath != null && Files.isRegularFile(apkPath)) {
            cachedApkZip = new ZipFile(apkPath.toFile());
            return cachedApkZip;
        }
        return null;
    }

    private void closeApkZipQuietly() {
        if (cachedApkZip != null) {
            try {
                cachedApkZip.close();
            } catch (IOException ignored) {
            }
            cachedApkZip = null;
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closeApkZipQuietly();
        }
        if (headlessUiExecutor != null) {
            headlessUiExecutor.shutdownNow();
            headlessUiExecutor = null;
        }
    }

    public Locale getLocale() {
        return locale != null ? locale : Locale.ROOT;
    }

    public PouRuntimeConfig setLocale(Locale locale) {
        this.locale = locale != null ? locale : Locale.ROOT;
        return this;
    }

    public PouRuntimeConfig setDisplayMetrics(int widthPx, int heightPx, float density) {
        this.displayWidthPx = Math.max(1, widthPx);
        this.displayHeightPx = Math.max(1, heightPx);
        this.density = density > 0 ? density : 1.0f;
        return this;
    }

    public void populateDisplayMetrics(DisplayMetrics out) {
        if (out == null) {
            return;
        }
        out.widthPixels = displayWidthPx;
        out.heightPixels = displayHeightPx;
        out.density = density;
        out.scaledDensity = density;
        out.densityDpi = Math.round(density * 160.0f);
    }

    public int getDisplayRotation() {
        return displayRotation;
    }

    public PouRuntimeConfig setDisplayRotation(int rotation) {
        this.displayRotation = rotation;
        return this;
    }

    public boolean isHeadless() {
        return headless;
    }

    public PouRuntimeConfig setHeadless(boolean headless) {
        this.headless = headless;
        this.useSwingUi = !headless;
        return this;
    }

    public boolean isUseSwingUi() {
        return useSwingUi && !headless;
    }

    public PouRuntimeConfig setUseSwingUi(boolean useSwingUi) {
        this.useSwingUi = useSwingUi;
        return this;
    }

    public PreferencesStore.Registry getPreferencesRegistry() {
        return preferencesRegistry;
    }

    public TiltController getTiltController() {
        return tiltController;
    }

    public void addOrientationListener(OrientationListener listener) {
        if (listener != null) {
            orientationListeners.addIfAbsent(listener);
        }
    }

    public void removeOrientationListener(OrientationListener listener) {
        orientationListeners.remove(listener);
    }

    private boolean autoSwapDisplayMetricsOnOrientation = false;

    public boolean isAutoSwapDisplayMetricsOnOrientation() {
        return autoSwapDisplayMetricsOnOrientation;
    }

    public PouRuntimeConfig setAutoSwapDisplayMetricsOnOrientation(boolean autoSwap) {
        this.autoSwapDisplayMetricsOnOrientation = autoSwap;
        return this;
    }

    public void notifyOrientationRequested(int requestedOrientation) {
        if (autoSwapDisplayMetricsOnOrientation) {
            if (requestedOrientation == 0 && displayWidthPx < displayHeightPx) {
                int tmp = displayWidthPx;
                displayWidthPx = displayHeightPx;
                displayHeightPx = tmp;
            } else if (requestedOrientation == 1 && displayWidthPx > displayHeightPx) {
                int tmp = displayWidthPx;
                displayWidthPx = displayHeightPx;
                displayHeightPx = tmp;
            }
        }
        for (OrientationListener l : orientationListeners) {
            l.onRequestedOrientationChanged(requestedOrientation);
        }
    }

    public void addToastListener(ToastListener listener) {
        if (listener != null) {
            toastListeners.addIfAbsent(listener);
        }
    }

    public void removeToastListener(ToastListener listener) {
        toastListeners.remove(listener);
    }

    public void notifyToastShown(CharSequence text, int duration) {
        for (ToastListener l : toastListeners) {
            l.onToastShown(text, duration);
        }
    }

    public void addDialogListener(DialogListener listener) {
        if (listener != null) {
            dialogListeners.addIfAbsent(listener);
        }
    }

    public void removeDialogListener(DialogListener listener) {
        dialogListeners.remove(listener);
    }

    public void notifyDialogShown(AlertDialog dialog) {
        for (DialogListener l : dialogListeners) {
            l.onDialogShown(dialog);
        }
    }

    public void notifyDialogDismissed(AlertDialog dialog) {
        for (DialogListener l : dialogListeners) {
            l.onDialogDismissed(dialog);
        }
    }

    public void addIntentListener(IntentListener listener) {
        if (listener != null) {
            intentListeners.addIfAbsent(listener);
        }
    }

    public void removeIntentListener(IntentListener listener) {
        intentListeners.remove(listener);
    }

    public void notifyStartActivity(Intent intent) {
        for (IntentListener l : intentListeners) {
            l.onStartActivity(intent);
        }
    }

    public void setFinishCallback(Runnable finishCallback) {
        this.finishCallback = finishCallback;
    }

    public void notifyFinish() {
        Runnable cb = this.finishCallback;
        if (cb != null) {
            cb.run();
        }
    }

    public void setUiDispatcher(Consumer<Runnable> uiDispatcher) {
        this.uiDispatcher = uiDispatcher;
    }

    public void postToUiThread(Runnable action) {
        if (action == null) {
            return;
        }
        Consumer<Runnable> custom = this.uiDispatcher;
        if (custom != null) {
            custom.accept(action);
            return;
        }
        if (isUseSwingUi()) {
            if (SwingUtilities.isEventDispatchThread()) {
                action.run();
            } else {
                SwingUtilities.invokeLater(action);
            }
            return;
        }
        getHeadlessUiExecutor().execute(action);
    }

    private ExecutorService getHeadlessUiExecutor() {
        ExecutorService exec = this.headlessUiExecutor;
        if (exec == null) {
            synchronized (lock) {
                exec = this.headlessUiExecutor;
                if (exec == null) {
                    exec = Executors.newSingleThreadExecutor(r -> {
                        Thread t = new Thread(r, "pou-ui-thread");
                        t.setDaemon(true);
                        return t;
                    });
                    this.headlessUiExecutor = exec;
                }
            }
        }
        return exec;
    }
}
