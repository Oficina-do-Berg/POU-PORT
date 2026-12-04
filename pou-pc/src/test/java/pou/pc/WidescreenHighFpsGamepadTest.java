package pou.pc;

import org.junit.jupiter.api.Test;
import pou.pc.importer.ApkImporter;
import pou.pc.input.GamepadManager;
import pou.pc.input.GamepadPouMapper;
import pou.pc.input.GamepadState;
import pou.pc.input.PouInputSink;
import pou.pc.runtime.FramePacer;
import pou.pc.runtime.HighFpsClockHook;
import pou.pc.runtime.PouGameSession;
import pou.pc.runtime.PouSettings;
import pou.pc.runtime.WidescreenHook;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class WidescreenHighFpsGamepadTest {

    @Test
    void verifiesWidescreenUltrawideClampHighFpsPacerAndGamepad() throws Exception {
        // 1. Verify WidescreenHook physics safety clamps
        assertEquals(2.40f, WidescreenHook.clampAspectScalar(3.225f), 1e-4f);
        assertEquals(2.40f, WidescreenHook.clampAspectScalar(2.40f), 1e-4f);
        assertEquals(1.80f, WidescreenHook.clampAspectScalar(1.80f), 1e-4f);
        assertEquals(1.50f, WidescreenHook.clampTumbleGravityRatio(0.5625f), 1e-4f);
        assertEquals(1.667f, WidescreenHook.clampTumbleGravityRatio(1.667f), 1e-4f);

        // 2. Verify FramePacer modes & Unlimited bypass
        FramePacer pacer = new FramePacer();
        pacer.setMonitorRefreshHz(144);
        assertEquals(144, pacer.getEffectiveTargetFps());
        pacer.setMode(FramePacer.FpsMode.FPS_240);
        assertEquals(240, pacer.getEffectiveTargetFps());
        pacer.setMode(FramePacer.FpsMode.UNLIMITED);
        assertEquals(0, pacer.getEffectiveTargetFps());
        pacer.onFramePresentedAndPace();
        pacer.stop();

        // 3. Verify PouSettings persistence
        Path tmpRoot = Path.of("C:/Users/berg/.gemini/antigravity/brain/9cd9be90-a5c9-4441-a042-0a0219b5abe5/scratch/widescreen_fps_test");
        Files.createDirectories(tmpRoot);
        PouSettings settings = PouSettings.load(tmpRoot);
        settings.setDisplayMode(PouSettings.DisplayMode.WIDESCREEN_16_9);
        settings.setFpsMode(FramePacer.FpsMode.FPS_144);
        settings.setShowFpsOsd(true);
        PouSettings reloaded = PouSettings.load(tmpRoot);
        assertEquals(PouSettings.DisplayMode.WIDESCREEN_16_9, reloaded.getDisplayMode());
        assertEquals(FramePacer.FpsMode.FPS_144, reloaded.getFpsMode());
        assertTrue(reloaded.isShowFpsOsd());

        // 4. Verify live Pou APK boot in 16:9 Widescreen + 21:9 resize clamp + exact ~62.5 TPS logic loop!
        Path apkPath = java.util.stream.Stream.of(
                        "C:/Users/berg/Desktop/pou port to pc/jogo.apk",
                        "C:/Users/berg/Desktop/pou port to pc/PouPC/saves/apk/pou.apk",
                        "C:/Users/berg/Desktop/pou port to pc/Pou_1.4.141_APKPure.apk")
                .map(Path::of).filter(Files::isRegularFile).findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(apkPath != null, "Local Pou APK not present");

        List<Throwable> uncaught = new CopyOnWriteArrayList<>();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaught.add(e));

        ApkImporter.ImportedApk imported = ApkImporter.importApk(
                apkPath, tmpRoot.resolve("importer"),
                WidescreenHighFpsGamepadTest.class.getClassLoader(), m -> {});

        try (PouGameSession session = new PouGameSession(imported, tmpRoot, 1280, 720, true)) {
            session.start();
            Thread.sleep(1600L);

            assertTrue(uncaught.isEmpty(), () -> "Uncaught error in 16:9 widescreen boot: " + uncaught.get(0));
            assertTrue(session.getFrameCount() > 50, "Expected high frame count, got " + session.getFrameCount());

            BufferedImage shot = session.snapshotLatestFrame();
            assertNotNull(shot);
            assertEquals(1280, shot.getWidth());
            assertEquals(720, shot.getHeight());
            ImageIO.write(shot, "png", tmpRoot.resolve("widescreen_16x9_live.png").toFile());

            // Verify logic TPS stayed ~62.5 Hz (1.0x speed) with nanosecond patched loop!
            double tps = HighFpsClockHook.getCurrentTps();
            System.out.println("[WidescreenFPS] 16:9 frames=" + session.getFrameCount() + " logicTPS=" + tps);
            assertTrue(tps > 40.0 && tps < 90.0, "Logic TPS must stay ~62.5 Hz (1.0x speed), got " + tps);

            // Resize to 21:9 Ultrawide (1720x720) and confirm AppView.q is clamped to <= 2.40f!
            session.resizeSurface(1720, 720, true);
            Thread.sleep(300L);
            Class<?> appViewClass = Class.forName("me.pou.app.view.AppView", true,
                    session.getActivity().getClass().getClassLoader());
            Field qField = appViewClass.getDeclaredField("q");
            qField.setAccessible(true);
            float qVal = qField.getFloat(null);
            System.out.println("[WidescreenFPS] 21:9 AppView.q=" + qVal);
            assertTrue(qVal <= 2.401f, "AppView.q must be clamped at 2.40f in 21:9 ultrawide, got " + qVal);
        }

        // 5. Smoke test live Windows GamepadManager (XInput + WinMM generic) + mapper
        AtomicBoolean tiltFired = new AtomicBoolean(false);
        GamepadPouMapper mapper = new GamepadPouMapper(new PouInputSink() {
            @Override public void onTiltChanged(float x, float y) { tiltFired.set(true); }
            @Override public void onPedalChanged(boolean l, boolean r) {}
            @Override public void onCursorTouchDown(float x, float y) {}
            @Override public void onCursorTouchMove(float x, float y) {}
            @Override public void onCursorTouchUp(float x, float y) {}
            @Override public void onQuickTap(float x, float y) {}
            @Override public void onBackPressed() {}
            @Override public void onMenuPressed() {}
        }, 1280, 720);
        mapper.setKeyboardDirection(true, false, false, false, 4.5f);
        assertTrue(tiltFired.get());

        try (GamepadManager gm = new GamepadManager()) {
            gm.addListener(mapper);
            gm.start();
            Thread.sleep(250L);
            GamepadState st = gm.getCurrentState();
            System.out.println("[WidescreenFPS] Live GamepadManager state: connected=" + st.connected()
                    + " device=" + st.deviceName() + " backend=" + st.backend());
        }
    }
}
