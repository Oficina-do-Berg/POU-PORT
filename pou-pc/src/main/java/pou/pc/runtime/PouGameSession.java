package pou.pc.runtime;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import pou.pc.audio.PouAudioHub;
import pou.pc.core.PouRuntimeConfig;
import pou.pc.importer.ApkImporter;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;
import org.json.JSONObject;
import pou.pc.core.PreferencesStore;

/**
 * Hosts a live instance of Pou's {@code me.pou.app.App} Activity and {@code AppView} SurfaceView
 * inside an isolated {@link URLClassLoader}. Supports both a GPU-accelerated active
 * {@link PresentationHost} (e.g. {@code java.awt.Canvas} + {@code BufferStrategy} + {@code VolatileImage})
 * for unlocked high-FPS rendering and a headless {@link BufferedImage} fallback for automated tests.
 */
public final class PouGameSession implements Closeable {

    /**
     * Pluggable active rendering backend invoked directly from Pou's render thread ({@code Lgg;}),
     * bypassing Swing EDT coalescing for unlocked 120 / 144 / 165 / 240 / Unlimited FPS.
     */
    public interface PresentationHost {
        /** Acquires a drawing {@link Canvas} sized to {@code (width, height)} physical pixels. */
        Canvas acquireCanvas(int width, int height);

        /** Presents the completed frame to screen (e.g. GPU blit + {@code BufferStrategy.show()}). */
        void presentFrame(Canvas canvas);

        /** Optional readback snapshot (used only on demand). */
        default BufferedImage captureSnapshot() {
            return null;
        }
    }

    private final ApkImporter.ImportedApk importedApk;
    private final PouRuntimeConfig runtimeConfig;
    private final Locale initialSystemLocale;
    private volatile URLClassLoader gameClassLoader;
    private final FramePacer framePacer = new FramePacer();
    private final boolean headless;

    private volatile Activity activity;
    private volatile SurfaceView surfaceView;

    private volatile PresentationHost presentationHost;
    private final Object bufferLock = new Object();
    private volatile int surfaceWidth;
    private volatile int surfaceHeight;
    private BufferedImage backBuffer;
    private BufferedImage frontBuffer;
    private Graphics2D lockedG2d;
    private final AtomicLong frameCounter = new AtomicLong();
    private volatile Runnable onFramePresented;
    private volatile LongConsumer onOfflineTimeApplied;
    private volatile long lastOfflineElapsedSeconds = 0L;
    private volatile long lastWallClockCheckMs = System.currentTimeMillis();
    private volatile ScheduledExecutorService maintenanceScheduler;
    private volatile boolean started;
    private volatile boolean closed;

    public PouGameSession(
            ApkImporter.ImportedApk importedApk,
            Path saveRootDir,
            int initialWidth,
            int initialHeight,
            boolean headless) throws IOException {
        this.importedApk = Objects.requireNonNull(importedApk, "importedApk");
        this.headless = headless;
        this.initialSystemLocale = Locale.getDefault();
        this.surfaceWidth = Math.max(240, initialWidth);
        this.surfaceHeight = Math.max(240, initialHeight);

        this.runtimeConfig = new PouRuntimeConfig()
                .setSaveRoot(saveRootDir)
                .setApkPath(importedApk.apkPath())
                .setArscTable(importedApk.arscTable())
                .setLocale(this.initialSystemLocale)
                .setAutoSwapDisplayMetricsOnOrientation(false)
                .setDisplayMetrics(this.surfaceWidth, this.surfaceHeight, computeDensity(this.surfaceWidth, this.surfaceHeight))
                .setHeadless(headless);

        // Pre-apply Pou's saved language preference (pL / pLC) so desktop UI & badges match from frame 0
        applySavedPouLocale();
        PouRuntimeConfig.setDefault(this.runtimeConfig);
        this.gameClassLoader = createGameClassLoader();
    }

    private void applySavedPouLocale() {
        try {
            var prefs = this.runtimeConfig.getPreferencesRegistry()
                    .getSharedPreferences("me.pou.app_preferences");
            String lang = prefs.getString("pL", "");
            String country = prefs.getString("pLC", "");
            if (lang != null && !lang.isEmpty()) {
                Locale saved = (country != null && !country.isEmpty())
                        ? new Locale(lang, country)
                        : new Locale(lang);
                this.runtimeConfig.setLocale(saved);
                Locale.setDefault(saved);
            }
        } catch (Throwable ignored) {
        }
    }

    private URLClassLoader createGameClassLoader() throws IOException {
        URL[] urls = new URL[] {
                importedApk.gameJarPath().toUri().toURL(),
                importedApk.stubsJarPath().toUri().toURL()
        };
        return new URLClassLoader(urls, PouGameSession.class.getClassLoader());
    }

    private static float computeDensity(int w, int h) {
        int shortEdge = Math.min(w, h);
        return Math.max(1.0f, (shortEdge / 1080.0f) * 3.0f);
    }

    public PouRuntimeConfig getRuntimeConfig() {
        return runtimeConfig;
    }

    public ApkImporter.ImportedApk getImportedApk() {
        return importedApk;
    }

    public FramePacer getFramePacer() {
        return framePacer;
    }

    public Activity getActivity() {
        return activity;
    }

    public SurfaceView getSurfaceView() {
        return surfaceView;
    }

    public long getFrameCount() {
        return frameCounter.get();
    }

    public int getSurfaceWidth() {
        return surfaceWidth;
    }

    public int getSurfaceHeight() {
        return surfaceHeight;
    }

    public boolean isClosed() {
        return closed;
    }

    public void setPresentationHost(PresentationHost host) {
        this.presentationHost = host;
    }

    public void setOnFramePresented(Runnable onFramePresented) {
        this.onFramePresented = onFramePresented;
    }

    /** Optional callback invoked with elapsed offline seconds whenever >= 2 minutes passed while closed or PC slept. */
    public void setOnOfflineTimeApplied(LongConsumer listener) {
        this.onOfflineTimeApplied = listener;
    }

    public long getLastOfflineElapsedSeconds() {
        return lastOfflineElapsedSeconds;
    }

    /** Reads the saved wall-clock epoch timestamp ({@code "time"} in Pou's {@code state} JSON), or {@code -1}. */
    public double readSavedStateTimeSec() {
        try {
            PreferencesStore prefs = runtimeConfig.getPreferencesRegistry()
                    .getSharedPreferences("me.pou.app_preferences");
            String stateStr = prefs.getString("state", null);
            if (stateStr == null || stateStr.isBlank()) {
                return -1.0;
            }
            JSONObject obj = new JSONObject(stateStr);
            if (obj.has("time")) {
                return obj.getDouble("time");
            }
        } catch (Throwable ignored) {
        }
        return -1.0;
    }

    /**
     * Triggers Pou's own state serializer ({@code App.A1}) to persist current stats &amp; wall-clock
     * timestamp ({@code xm3.e}) asynchronously. Safe to invoke periodically during gameplay or on minimize.
     */
    public void requestBackgroundSave() {
        Activity act = this.activity;
        if (!started || closed || act == null) {
            return;
        }
        try {
            var fieldJ = act.getClass().getDeclaredField("j");
            fieldJ.setAccessible(true);
            Object xm3 = fieldJ.get(act);
            if (xm3 == null) {
                return;
            }
            var fieldD = xm3.getClass().getDeclaredField("d");
            fieldD.setAccessible(true);
            boolean thumbChanged = fieldD.getBoolean(xm3);
            for (var m : act.getClass().getDeclaredMethods()) {
                if ("A1".equals(m.getName()) && m.getParameterCount() == 5) {
                    m.setAccessible(true);
                    m.invoke(act, false, thumbChanged, true, false, null);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Applies Pou's real-time wall-clock catch-up ({@code xm3.r(nowSec, AppView.s)}) if the window
     * was minimized or the PC woke from sleep/hibernate while Pou stayed open.
     */
    public void catchUpRealtimeClockNow(long minElapsedSecToNotify) {
        Activity act = this.activity;
        if (!started || closed || act == null) {
            return;
        }
        try {
            var fieldJ = act.getClass().getDeclaredField("j");
            fieldJ.setAccessible(true);
            Object xm3 = fieldJ.get(act);
            if (xm3 == null) {
                return;
            }
            var fieldE = xm3.getClass().getDeclaredField("e");
            fieldE.setAccessible(true);
            double prevTimeSec = fieldE.getDouble(xm3);
            double nowSec = System.currentTimeMillis() / 1000.0;
            long deltaSec = (long) Math.max(0.0, nowSec - prevTimeSec);
            if (deltaSec < 15L) {
                return;
            }
            ClassLoader cl = act.getClass().getClassLoader();
            Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, cl);
            var fieldS = appViewCls.getDeclaredField("s");
            fieldS.setAccessible(true);
            Object activeScene = fieldS.get(null);
            Class<?> v54Cls = Class.forName("v54", false, cl);
            var methodR = xm3.getClass().getMethod("r", double.class, v54Cls);
            methodR.invoke(xm3, nowSec, activeScene);
            applyLightsOffSleepRecoveryIfNeeded(xm3, deltaSec, activeScene);
            if (deltaSec >= minElapsedSecToNotify) {
                lastOfflineElapsedSeconds = deltaSec;
                LongConsumer cb = this.onOfflineTimeApplied;
                if (cb != null) {
                    cb.accept(deltaSec);
                }
            }
            requestBackgroundSave();
        } catch (Throwable ignored) {
        }
    }

    private void applyLightsOffSleepRecoveryIfNeeded(Object xm3, long offlineSec, Object scene) {
        // In native Pou's single-pass xm3.U(dt), if lights were OFF while awake and Pou fell asleep
        // mid-way through a multi-hour offline period, energy stops at <30% without sleeping the rest
        // of the offline time. Apply remaining half-period sleep recovery cleanly so Pou wakes rested!
        if (xm3 == null || offlineSec < 1800L) {
            return;
        }
        try {
            var fieldY = xm3.getClass().getDeclaredField("y"); // sleeping
            var fieldW = xm3.getClass().getDeclaredField("w"); // light on
            var fieldX = xm3.getClass().getDeclaredField("x"); // energy
            fieldY.setAccessible(true);
            fieldW.setAccessible(true);
            fieldX.setAccessible(true);
            boolean sleeping = fieldY.getBoolean(xm3);
            boolean lightOn = fieldW.getBoolean(xm3);
            double energy = fieldX.getDouble(xm3);
            if (sleeping && !lightOn && energy < 35.0) {
                Class<?> v54Cls = Class.forName("v54", false, xm3.getClass().getClassLoader());
                var methodU = xm3.getClass().getMethod("U", double.class, v54Cls);
                // Simulate remaining offline sleep time at Pou's conservative overnight 1/3 tick rate (20 ticks/sec)
                double sleepTicks = (offlineSec * 0.5) * 20.0;
                methodU.invoke(xm3, sleepTicks, scene);
            }
        } catch (Throwable ignored) {
        }
    }

    private void ensureMaintenanceScheduler() {
        if (headless || maintenanceScheduler != null) {
            return;
        }
        lastWallClockCheckMs = System.currentTimeMillis();
        ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "pou-realtime-autosave");
            t.setDaemon(true);
            return t;
        });
        // Every 15s detect Windows Sleep/Hibernate clock jumps (> 65s); every 45s auto-save state & wall clock!
        final int[] tickCount = { 0 };
        exec.scheduleAtFixedRate(() -> {
            if (!started || closed) {
                return;
            }
            long nowMs = System.currentTimeMillis();
            long wallDeltaMs = nowMs - lastWallClockCheckMs;
            lastWallClockCheckMs = nowMs;
            if (wallDeltaMs > 65_000L) {
                catchUpRealtimeClockNow(120L);
                tickCount[0] = 0;
                return;
            }
            tickCount[0]++;
            if (tickCount[0] >= 3) {
                tickCount[0] = 0;
                requestBackgroundSave();
            }
        }, 15L, 15L, TimeUnit.SECONDS);
        maintenanceScheduler = exec;
    }

    public synchronized void start() throws Exception {
        if (started) {
            return;
        }
        Thread.currentThread().setContextClassLoader(gameClassLoader);
        framePacer.reset();

        Class<?> activityClass = Class.forName(importedApk.mainActivityClass(), true, gameClassLoader);
        Object instance = activityClass.getDeclaredConstructor().newInstance();
        if (!(instance instanceof Activity act)) {
            throw new IllegalStateException("Main activity does not extend android.app.Activity: " + activityClass);
        }
        this.activity = act;

        double savedTimeBeforeBoot = readSavedStateTimeSec();

        Context baseContext = new Context(runtimeConfig);
        act.attachBaseContext(baseContext);
        act.onCreate(new Bundle());

        // Compute real offline time that passed while PouPC was closed & apply lights-off sleep catch-up if needed
        if (savedTimeBeforeBoot > 0.0) {
            double nowSec = System.currentTimeMillis() / 1000.0;
            long offlineSec = (long) Math.max(0.0, nowSec - savedTimeBeforeBoot);
            this.lastOfflineElapsedSeconds = offlineSec;
            if (offlineSec >= 1800L) {
                try {
                    var fieldJ = act.getClass().getDeclaredField("j");
                    fieldJ.setAccessible(true);
                    applyLightsOffSleepRecoveryIfNeeded(fieldJ.get(act), offlineSec, null);
                } catch (Throwable ignored) {
                }
            }
            if (offlineSec >= 120L) {
                LongConsumer cb = this.onOfflineTimeApplied;
                if (cb != null) {
                    cb.accept(offlineSec);
                }
            }
        }

        this.surfaceView = findSurfaceView(act.getContentView());
        if (this.surfaceView == null) {
            throw new IllegalStateException("App.onCreate did not attach an AppView/SurfaceView (check package verification).");
        }

        SurfaceHolder.StubImpl holder = this.surfaceView.getHolderImpl();
        holder.setCanvasBridge(new SurfaceHolder.CanvasBridge() {
            @Override
            public Canvas lockCanvas(boolean hardware) {
                PresentationHost host = presentationHost;
                if (host != null) {
                    Canvas c = host.acquireCanvas(surfaceWidth, surfaceHeight);
                    if (c != null) {
                        return c;
                    }
                }
                return acquireFallbackCanvas();
            }

            @Override
            public void unlockCanvasAndPost(Canvas canvas) {
                PresentationHost host = presentationHost;
                if (host != null) {
                    host.presentFrame(canvas);
                    frameCounter.incrementAndGet();
                    Runnable cb = onFramePresented;
                    if (cb != null) {
                        cb.run();
                    }
                    if (!headless) {
                        framePacer.onFramePresentedAndPace();
                    }
                    return;
                }
                presentFallbackCanvas();
                if (!headless) {
                    framePacer.onFramePresentedAndPace();
                }
            }
        });

        started = true;
        holder.dispatchSurfaceCreated();
        holder.dispatchSurfaceChanged(1, surfaceWidth, surfaceHeight);
        act.onResume();
        ensureMaintenanceScheduler();
    }

    private Canvas acquireFallbackCanvas() {
        synchronized (bufferLock) {
            int w = Math.max(1, surfaceWidth);
            int h = Math.max(1, surfaceHeight);
            if (backBuffer == null || backBuffer.getWidth() != w || backBuffer.getHeight() != h) {
                backBuffer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            }
            if (lockedG2d != null) {
                lockedG2d.dispose();
            }
            Graphics2D g = backBuffer.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setComposite(AlphaComposite.SrcOver);
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, w, h);
            lockedG2d = g;
            return new Canvas(g, w, h);
        }
    }

    private void presentFallbackCanvas() {
        synchronized (bufferLock) {
            if (lockedG2d != null) {
                lockedG2d.dispose();
                lockedG2d = null;
            }
            if (backBuffer != null) {
                int w = backBuffer.getWidth();
                int h = backBuffer.getHeight();
                if (frontBuffer == null || frontBuffer.getWidth() != w || frontBuffer.getHeight() != h) {
                    frontBuffer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                }
                BufferedImage tmp = frontBuffer;
                frontBuffer = backBuffer;
                backBuffer = tmp;
                frameCounter.incrementAndGet();
            }
        }
        Runnable cb = this.onFramePresented;
        if (cb != null) {
            cb.run();
        }
    }

    public boolean drawLatestFrame(Graphics2D dst, int dstX, int dstY, int dstW, int dstH) {
        synchronized (bufferLock) {
            if (frontBuffer == null) {
                return false;
            }
            dst.drawImage(frontBuffer, dstX, dstY, dstW, dstH, null);
            return true;
        }
    }

    public BufferedImage snapshotLatestFrame() {
        PresentationHost host = this.presentationHost;
        if (host != null) {
            BufferedImage snap = host.captureSnapshot();
            if (snap != null) {
                return snap;
            }
        }
        synchronized (bufferLock) {
            if (frontBuffer == null) {
                return null;
            }
            BufferedImage copy = new BufferedImage(
                    frontBuffer.getWidth(), frontBuffer.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = copy.createGraphics();
            g.drawImage(frontBuffer, 0, 0, null);
            g.dispose();
            return copy;
        }
    }

    public void resizeSurface(int newWidth, int newHeight) {
        resizeSurface(newWidth, newHeight, false);
    }

    public void resizeSurface(int newWidth, int newHeight, boolean forceNotify) {
        int w = Math.max(120, newWidth);
        int h = Math.max(120, newHeight);
        boolean changed = (w != this.surfaceWidth || h != this.surfaceHeight);
        this.surfaceWidth = w;
        this.surfaceHeight = h;
        runtimeConfig.setDisplayMetrics(w, h, computeDensity(w, h));
        if ((changed || forceNotify) && started && surfaceView != null) {
            surfaceView.getHolderImpl().dispatchSurfaceChanged(1, w, h);
        }
    }

    public void syncDisplayMetricsToSurface() {
        resizeSurface(this.surfaceWidth, this.surfaceHeight, true);
    }

    public void dispatchMotionEvent(MotionEvent event) {
        SurfaceView sv = this.surfaceView;
        if (started && !closed && sv != null && event != null) {
            sv.onTouchEvent(event);
        }
    }

    public void dispatchBackKey() {
        Activity act = this.activity;
        if (started && !closed && act != null) {
            act.onKeyDown(KeyEvent.KEYCODE_BACK, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        }
    }

    public void dispatchMenuKey() {
        Activity act = this.activity;
        if (started && !closed && act != null) {
            act.onKeyDown(KeyEvent.KEYCODE_MENU, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU));
        }
    }

    private static SurfaceView findSurfaceView(View root) {
        if (root == null) {
            return null;
        }
        if (root instanceof SurfaceView sv) {
            return sv;
        }
        if (root instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                SurfaceView found = findSurfaceView(vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /**
     * Seamlessly hot-reloads Pou's Activity &amp; AppView inside the same desktop window
     * (used when changing language in Pou Settings via {@code App.W0() -> finish() + startActivity(MAIN)}).
     * Preserves window size, FPS settings, gamepad connection, and all saved preferences.
     */
    public synchronized void restartInPlace() throws Exception {
        restartInPlace(null, null);
    }

    /**
     * Seamlessly hot-reloads Pou's Activity &amp; AppView, optionally overriding Pou's saved
     * language preference ({@code pL}/{@code pLC}) AFTER the previous Activity pauses/saves so
     * its {@code onPause()} cannot overwrite the newly chosen language.
     */
    public synchronized void restartInPlace(String overrideLang, String overrideCountry) throws Exception {
        if (closed) {
            return;
        }
        Activity oldActivity = this.activity;
        SurfaceView oldSurface = this.surfaceView;
        URLClassLoader oldLoader = this.gameClassLoader;

        started = false;
        this.activity = null;
        this.surfaceView = null;

        if (oldActivity != null) {
            PreferencesStore prefs = runtimeConfig.getPreferencesRegistry()
                    .getSharedPreferences("me.pou.app_preferences");
            long seqBefore = prefs.getStateCommitSequence();
            try {
                oldActivity.onPause();
            } catch (Throwable ignored) {
            }
            if (oldSurface != null) {
                try {
                    oldSurface.getHolderImpl().dispatchSurfaceDestroyed();
                } catch (Throwable ignored) {
                }
            }
            // Wait deterministically for Pou's async App$k save thread to commit state + wall-clock time
            prefs.awaitStateCommitAfter(seqBefore, 2000L);
            try {
                oldActivity.onStop();
            } catch (Throwable ignored) {
            }
            try {
                oldActivity.onDestroy();
            } catch (Throwable ignored) {
            }
        }
        PouAudioHub.shutdown();
        if (oldLoader != null) {
            try {
                oldLoader.close();
            } catch (IOException ignored) {
            }
        }

        // Write explicit language override AFTER oldActivity.onPause() so it cannot be clobbered!
        if (overrideLang != null) {
            try {
                var prefs = this.runtimeConfig.getPreferencesRegistry()
                        .getSharedPreferences("me.pou.app_preferences");
                prefs.edit()
                        .putString("pL", overrideLang)
                        .putString("pLC", overrideCountry != null ? overrideCountry : "")
                        .commit();
            } catch (Throwable ignored) {
            }
        }

        // Restore system default locale, then apply saved pL/pLC from SharedPreferences
        Locale.setDefault(initialSystemLocale);
        runtimeConfig.setLocale(initialSystemLocale);
        applySavedPouLocale();
        PouRuntimeConfig.setDefault(runtimeConfig);

        this.gameClassLoader = createGameClassLoader();
        start();
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        framePacer.stop();
        ScheduledExecutorService maint = this.maintenanceScheduler;
        if (maint != null) {
            maint.shutdownNow();
            this.maintenanceScheduler = null;
        }
        try {
            if (started && activity != null) {
                PreferencesStore prefs = runtimeConfig.getPreferencesRegistry()
                        .getSharedPreferences("me.pou.app_preferences");
                long seqBefore = prefs.getStateCommitSequence();
                try {
                    activity.onPause();
                } catch (Throwable ignored) {
                }
                if (surfaceView != null) {
                    try {
                        surfaceView.getHolderImpl().dispatchSurfaceDestroyed();
                    } catch (Throwable ignored) {
                    }
                }
                // Wait deterministically for Pou's async App$k save thread to durably write state + wall-clock time!
                prefs.awaitStateCommitAfter(seqBefore, 2500L);
                try {
                    activity.onStop();
                } catch (Throwable ignored) {
                }
                try {
                    activity.onDestroy();
                } catch (Throwable ignored) {
                }
            }
        } finally {
            PouAudioHub.shutdown();
            runtimeConfig.close();
            try {
                gameClassLoader.close();
            } catch (IOException ignored) {
            }
        }
    }
}
