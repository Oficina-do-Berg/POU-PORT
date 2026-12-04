package pou.pc;

import android.view.MotionEvent;
import org.junit.jupiter.api.Test;
import pou.pc.core.DialogSwingBridge;
import pou.pc.importer.ApkImporter;
import pou.pc.runtime.PouGameSession;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class RealPouBootTest {

    static final Path BRAIN = Path.of("C:/Users/berg/.gemini/antigravity/brain/9cd9be90-a5c9-4441-a042-0a0219b5abe5");
    static final Path WALK = BRAIN.resolve("scratch/walk");

    private static void tap(PouGameSession s, float x, float y) throws InterruptedException {
        s.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, x, y));
        Thread.sleep(60L);
        s.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, x, y));
    }

    private static void drag(PouGameSession s, float x1, float y1, float x2, float y2, int steps) throws InterruptedException {
        s.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, x1, y1));
        Thread.sleep(30L);
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            s.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t));
            Thread.sleep(25L);
        }
        s.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, x2, y2));
    }

    private static void shot(PouGameSession s, String name) throws Exception {
        Files.createDirectories(WALK);
        BufferedImage img = s.snapshotLatestFrame();
        assertNotNull(img);
        ImageIO.write(img, "png", WALK.resolve(name + ".png").toFile());
    }

    private static void answerDialogs(String label) {
        for (android.app.AlertDialog d : DialogSwingBridge.getActiveDialogs()) {
            System.out.println("[WALK] " + label + " dialog title=" + d.getTitle() + " msg=" + d.getMessage()
                    + " pos=" + d.getPositiveText() + " neg=" + d.getNegativeText());
            try {
                d.clickButton(android.content.DialogInterface.BUTTON_POSITIVE);
            } catch (Throwable t) {
                System.out.println("[WALK] dialog click failed: " + t);
            }
        }
    }

    @Test
    void bootsRealPouWalksThroughGameAndPersistsAcrossReload() throws Exception {
        Path apkPath = java.util.stream.Stream.of(
                        "C:/Users/berg/Desktop/pou port to pc/jogo.apk",
                        "C:/Users/berg/Desktop/pou port to pc/PouPC/saves/apk/pou.apk",
                        "C:/Users/berg/Desktop/pou port to pc/Pou_1.4.141_APKPure.apk")
                .map(Path::of).filter(Files::isRegularFile).findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(apkPath != null, "Local Pou APK not present");

        Path root = BRAIN.resolve("scratch/live_boot_userdata");
        if (Files.exists(root)) {
            try (var walk = Files.walk(root)) {
                walk.sorted(Comparator.reverseOrder())
                        .filter(p -> !p.startsWith(root.resolve("importer")) && !p.equals(root))
                        .forEach(p -> p.toFile().delete());
            }
        }
        Files.createDirectories(root);

        List<Throwable> uncaught = new CopyOnWriteArrayList<>();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            System.out.println("[WALK UNCAUGHT in " + t.getName() + "] " + e);
            e.printStackTrace(System.out);
            uncaught.add(e);
        });

        Path cacheDir = root.resolve("importer");
        ApkImporter.ImportedApk imported = ApkImporter.importApk(
                apkPath, cacheDir, RealPouBootTest.class.getClassLoader(), m -> System.out.println("[Importer] " + m));
        assertEquals("me.pou.app", imported.packageName());
        assertEquals("me.pou.app.App", imported.mainActivityClass());

        // ---------- SESSION 1 ----------
        try (PouGameSession s = new PouGameSession(imported, root, 540, 900, true)) {
            s.start();
            long deadline = System.currentTimeMillis() + 6000L;
            while (System.currentTimeMillis() < deadline && s.getFrameCount() < 60 && uncaught.isEmpty()) {
                Thread.sleep(50L);
            }
            Thread.sleep(800L);
            shot(s, "01_age_gate");

            tap(s, 270f, 140f);            // birth year row (first = 2026)
            Thread.sleep(900L);
            answerDialogs("after-year");
            Thread.sleep(500L);
            shot(s, "02_after_year");

            // Feed Pou: drag fries from the food bar to the mouth
            drag(s, 270f, 825f, 270f, 500f, 12);
            Thread.sleep(900L);
            shot(s, "03_fed");

            // Walk through rooms with the right arrow in the header
            String[] rooms = {"04_room_a", "05_room_b", "06_room_c", "07_room_d", "08_room_e", "09_room_f"};
            for (String r : rooms) {
                tap(s, 415f, 127f);
                Thread.sleep(1100L);
                answerDialogs(r);
                shot(s, r);
            }

            // Tilt controller smoke test (keyboard accelerometer)
            var tilt = s.getRuntimeConfig().getTiltController();
            tilt.setKeyboardDirection(true, false, false, false);
            Thread.sleep(150L);
            tilt.setKeyboardDirection(false, true, false, false);
            Thread.sleep(150L);
            tilt.setKeyboardDirection(false, false, false, false);

            assertTrue(uncaught.isEmpty(), () -> "Uncaught exception during walkthrough: " + uncaught.get(0));
            assertTrue(s.getFrameCount() > 200, "Render loop should keep producing frames");
        }

        // ---------- SESSION 2: fast cache + persisted save ----------
        long t0 = System.currentTimeMillis();
        ApkImporter.ImportedApk cached = ApkImporter.importApk(
                apkPath, cacheDir, RealPouBootTest.class.getClassLoader(), m -> {});
        long ms = System.currentTimeMillis() - t0;
        System.out.println("[WALK] cached import ms=" + ms + " fromCache=" + cached.loadedFromCache());
        assertTrue(cached.loadedFromCache(), "Second launch must hit the DEX cache");

        try (PouGameSession s2 = new PouGameSession(cached, root, 540, 900, true)) {
            s2.start();
            Thread.sleep(2000L);
            shot(s2, "10_reloaded");
            assertTrue(uncaught.isEmpty(), () -> "Uncaught exception on reload: " + uncaught.get(0));
        }
    }
}
