package pou.pc;

import android.view.MotionEvent;
import org.junit.jupiter.api.Test;
import pou.pc.importer.ApkImporter;
import pou.pc.input.ConsoleGamepadController;
import pou.pc.input.GamepadState;
import pou.pc.input.PouSceneInspector;
import pou.pc.input.TwoPointerTouchBridge;
import pou.pc.runtime.PouGameSession;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the exact AppView 2-slot multi-touch state machine ({@link TwoPointerTouchBridge})
 * and live WASD / Arrow / Space + Gamepad controls across Beach Volley ({@code zl}),
 * Cliff Jump ({@code ow}), Cliff Dash ({@code jw}), and Hill Drive ({@code rc1}) in 16:9 widescreen.
 */
class MinigameWasdAndVolleyTest {

    private static final Path BRAIN = Path.of("C:/Users/berg/.gemini/antigravity/brain/9cd9be90-a5c9-4441-a042-0a0219b5abe5");

    /** Faithful replica of me.pou.app.view.AppView.onTouchEvent + per-frame consume logic. */
    private static final class MockAppView {
        boolean C = false; // slot 1 active
        boolean H = false; // slot 1 pending UP
        float I = -1f, J = -1f;

        boolean O = false; // slot 2 active
        boolean T = false; // slot 2 pending UP
        float U = -1f, V = -1f;

        boolean f0 = false; // AppView's slot-2 latch flag

        void onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN -> {
                    slot1Down(e.getX(), e.getY());
                    f0 = false;
                }
                case MotionEvent.ACTION_UP -> {
                    if (f0) {
                        slot2Up();
                    } else {
                        slot1Up();
                    }
                }
                case MotionEvent.ACTION_POINTER_DOWN -> {
                    if (e.getPointerCount() == 2) {
                        if (!f0) {
                            f0 = true;
                            U = e.getX(1);
                            V = e.getY(1);
                            T = false;
                            O = true;
                        } else {
                            slot1Down(e.getX(), e.getY());
                        }
                    }
                }
                case MotionEvent.ACTION_POINTER_UP -> {
                    int pid = e.getPointerId(e.getActionIndex());
                    if (pid == 1) {
                        slot2Up();
                    } else if (pid == 0) {
                        slot1Up();
                    }
                }
                case MotionEvent.ACTION_MOVE -> {
                    for (int i = 0; i < e.getPointerCount(); i++) {
                        int pid = e.getPointerId(i);
                        if (pid == 0) {
                            I = e.getX(i);
                            J = e.getY(i);
                        } else if (pid == 1) {
                            U = e.getX(i);
                            V = e.getY(i);
                        }
                    }
                }
            }
        }

        private void slot1Down(float x, float y) {
            I = x;
            J = y;
            H = false;
            C = true;
        }

        private void slot1Up() {
            H = true;
        }

        private void slot2Up() {
            T = true;
            f0 = false;
        }

        void consumeFrame() {
            if (C && H) {
                H = false;
                C = false;
            }
            if (O && T) {
                T = false;
                O = false;
            }
        }

        boolean hasActivePointAtX(float targetX) {
            return (C && Math.abs(I - targetX) < 1f) || (O && Math.abs(U - targetX) < 1f);
        }

        int activeCount() {
            return (C ? 1 : 0) + (O ? 1 : 0);
        }
    }

    @Test
    void twoPointerTouchBridgeMatchesAppViewStateMachineExhaustively() {
        MockAppView view = new MockAppView();
        TwoPointerTouchBridge bridge = new TwoPointerTouchBridge(view::onTouchEvent);

        float leftX = 160f;
        float rightX = 480f;
        float jumpX = 960f;
        float y = 612f;

        // Scenario 1: Jump FIRST, then start moving LEFT while holding Jump (previously broken!)
        bridge.update(false, leftX, y, true, jumpX, y);
        view.consumeFrame();
        assertEquals(1, view.activeCount());
        assertTrue(view.hasActivePointAtX(jumpX));

        bridge.update(true, leftX, y, true, jumpX, y);
        view.consumeFrame();
        assertEquals(2, view.activeCount(), "Move + Jump simultaneously must keep BOTH pointers active");
        assertTrue(view.hasActivePointAtX(leftX), "Left move pointer must be active alongside Jump");
        assertTrue(view.hasActivePointAtX(jumpX), "Jump pointer must remain active alongside Move");

        // Switch LEFT -> RIGHT mid-air while still holding Jump
        bridge.update(true, rightX, y, true, jumpX, y);
        view.consumeFrame();
        assertEquals(2, view.activeCount());
        assertTrue(view.hasActivePointAtX(rightX), "Move pointer must slide seamlessly to Right");
        assertTrue(view.hasActivePointAtX(jumpX));

        // Release Jump while continuing to move RIGHT
        bridge.update(true, rightX, y, false, jumpX, y);
        view.consumeFrame();
        assertEquals(1, view.activeCount(), "Releasing Jump while moving must leave only Move active");
        assertTrue(view.hasActivePointAtX(rightX));

        // Press Jump AGAIN while still holding RIGHT
        bridge.update(true, rightX, y, true, jumpX, y);
        view.consumeFrame();
        assertEquals(2, view.activeCount());
        assertTrue(view.hasActivePointAtX(rightX));
        assertTrue(view.hasActivePointAtX(jumpX));

        // Same-frame simultaneous swap: release RIGHT + press nothing -> release all
        bridge.update(false, rightX, y, true, jumpX, y);
        view.consumeFrame();
        assertEquals(1, view.activeCount());
        assertTrue(view.hasActivePointAtX(jumpX));

        // Same-frame swap: release Jump AND start moving LEFT on the exact same call!
        bridge.update(true, leftX, y, false, jumpX, y);
        assertTrue(view.H || view.T, "Releasing old pointer on simultaneous swap must set H or T without overwriting");
        view.consumeFrame();
        assertEquals(1, view.activeCount());
        assertTrue(view.hasActivePointAtX(leftX));

        // Release everything
        bridge.releaseAll();
        view.consumeFrame();
        assertEquals(0, view.activeCount());
        assertFalse(view.f0, "f0 must return to false when all pointers are released");
    }

    @Test
    void beachVolleyCliffJumpCliffDashAndHillDriveWorkWithWasdAndGamepad() throws Exception {
        Path apk = findLocalApk();
        org.junit.jupiter.api.Assumptions.assumeTrue(apk != null, "Local Pou APK not present");
        Path root = BRAIN.resolve("scratch/wasd_minigame_test_userdata");
        Files.createDirectories(root.resolve("prefs"));
        Path savedPref = BRAIN.resolve("scratch/live_boot_userdata/prefs/me.pou.app_preferences.json");
        if (Files.exists(savedPref)) {
            Files.copy(savedPref, root.resolve("prefs/me.pou.app_preferences.json"), StandardCopyOption.REPLACE_EXISTING);
        }

        ApkImporter.ImportedApk imp = ApkImporter.importApk(
                apk, root.resolve("importer"),
                MinigameWasdAndVolleyTest.class.getClassLoader(), m -> {});

        try (PouGameSession session = new PouGameSession(imp, root, 1280, 720, true)) {
            TwoPointerTouchBridge pedalBridge = new TwoPointerTouchBridge(session::dispatchMotionEvent);
            try (ConsoleGamepadController ctrl = new ConsoleGamepadController(
                    session,
                    (left, right) -> pedalBridge.update(
                            left, session.getSurfaceWidth() * 0.12f, session.getSurfaceHeight() * 0.85f,
                            right, session.getSurfaceWidth() * 0.88f, session.getSurfaceHeight() * 0.85f),
                    m -> {})) {

                session.start();
                Thread.sleep(1600L);

                ClassLoader cl = session.getActivity().getClass().getClassLoader();
                Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, cl);
                Field sceneField = appViewCls.getDeclaredField("s");
                sceneField.setAccessible(true);

                Object app = session.getActivity();
                Object roomScene = sceneField.get(null);
                Object xm3 = findField(app.getClass(), "j").get(app);
                Class<?> v54Cls = Class.forName("v54", false, cl);
                Class<?> z41Cls = Class.forName("z41", false, cl);
                Class<?> r51Cls = Class.forName("r51", false, cl);
                Constructor<?> r51Ctor = r51Cls.getDeclaredConstructors()[0];
                r51Ctor.setAccessible(true);
                Object gamesMenu = r51Ctor.newInstance(app, xm3, roomScene, null, null);
                Method openOverlay = v54Cls.getMethod("I", Class.forName("vh0", false, cl));
                openOverlay.invoke(roomScene, gamesMenu);
                Thread.sleep(250L);

                // Map real game descriptors (z41 / vl / etc.) by game ID from Games Menu (r51.F)
                java.util.Map<Integer, Object> z41ById = new java.util.HashMap<>();
                for (Object item : (java.util.List<?>) findField(gamesMenu.getClass(), "F").get(gamesMenu)) {
                    for (Field f : item.getClass().getDeclaredFields()) {
                        f.setAccessible(true);
                        Object v = f.get(item);
                        if (v != null && z41Cls.isInstance(v)) {
                            Object s41Obj = v.getClass().getMethod("u").invoke(v);
                            int id = ((Number) s41Obj.getClass().getMethod("f").invoke(s41Obj)).intValue();
                            z41ById.put(id, v);
                            break;
                        }
                    }
                }
                assertTrue(z41ById.containsKey(31), "Games menu must expose Beach Volley (31), found=" + z41ById.keySet());
                assertTrue(z41ById.containsKey(17), "Games menu must expose Cliff Jump (17)");
                assertTrue(z41ById.containsKey(22), "Games menu must expose Cliff Dash (22)");
                assertTrue(z41ById.containsKey(21), "Games menu must expose Hill Drive (21)");

                Class<?> s41Cls = Class.forName("s41", false, cl);
                Method createGame = s41Cls.getMethod("A", app.getClass(), xm3.getClass(), z41Cls);
                Class<?> q51Cls = Class.forName("q51", false, cl);
                Method startRound = q51Cls.getMethod("B0");
                Field overlayField = findField(v54Cls, "b0");

                PouSceneInspector inspector = new PouSceneInspector(session);

                // =================================================================
                // 1. BEACH VOLLEY (ID 31 -> zl): WASD + Space + Multi-touch + Gamepad
                // =================================================================
                Object volleyZ41 = z41ById.get(31);
                Object volleyScene = createGame.invoke(volleyZ41.getClass().getMethod("u").invoke(volleyZ41), app, xm3, volleyZ41);
                setStaticField(appViewCls, "t", volleyScene);
                waitForScene(sceneField, "zl");
                Thread.sleep(200L);
                Object activeVolley = sceneField.get(null);
                startRound.invoke(activeVolley);
                overlayField.set(activeVolley, null);
                // Ensure round is active (V0 = true)
                findField(activeVolley.getClass(), "V0").setBoolean(activeVolley, true);
                Thread.sleep(150L);

                assertEquals(PouSceneInspector.SceneKind.MINIGAME_VOLLEY, inspector.inspect().kind());
                Object playerTl = findField(activeVolley.getClass(), "W0").get(activeVolley);
                Field tlLeft = findField(playerTl.getClass(), "h");
                Field tlRight = findField(playerTl.getClass(), "i");

                // Press A -> Move Left
                ctrl.setKeyboardInputState(true, false, false, false, false);
                Thread.sleep(90L);
                assertTrue(tlLeft.getBoolean(playerTl), "Beach Volley: pressing A must move Pou left (tl.h=true)");
                assertFalse(tlRight.getBoolean(playerTl));
                assertFalse(ctrl.isControllerActive(), "WASD must NOT activate gamepad focus ring");

                // Switch directly from A -> D -> Move Right seamlessly
                ctrl.setKeyboardInputState(false, true, false, false, false);
                Thread.sleep(90L);
                assertTrue(tlRight.getBoolean(playerTl), "Beach Volley: pressing D must move Pou right (tl.i=true)");
                assertFalse(tlLeft.getBoolean(playerTl));

                // Release all
                ctrl.setKeyboardInputState(false, false, false, false, false);
                Thread.sleep(90L);
                assertFalse(tlLeft.getBoolean(playerTl), "Beach Volley: releasing A/D must stop movement");
                assertFalse(tlRight.getBoolean(playerTl));

                // Jump FIRST (Space), then start moving RIGHT (D) simultaneously!
                ctrl.setKeyboardInputState(false, false, false, false, true);
                Thread.sleep(70L);
                ctrl.setKeyboardInputState(false, true, false, false, true);
                Thread.sleep(110L);
                assertTrue(tlRight.getBoolean(playerTl),
                        "Beach Volley: pressing D while holding Space/Jump MUST move right simultaneously!");

                // Release Space while still holding D -> must KEEP moving right!
                ctrl.setKeyboardInputState(false, true, false, false, false);
                Thread.sleep(90L);
                assertTrue(tlRight.getBoolean(playerTl),
                        "Beach Volley: releasing Space while holding D must keep moving right!");

                // Release D -> stops cleanly
                ctrl.clearKeyboardInputState();
                Thread.sleep(90L);
                assertFalse(tlLeft.getBoolean(playerTl));
                assertFalse(tlRight.getBoolean(playerTl));

                // Also verify Gamepad simultaneous Jump + Move Left on Beach Volley
                ctrl.onControllerConnected("Xbox Wireless Controller", "XInput");
                GamepadState gpIdle = new GamepadState(true, "Xbox Wireless Controller", "XInput",
                        0, 0, 0, 0, 0, 0, false, false, false, false,
                        false, false, false, false, false, false, false, false, false, false);
                GamepadState gpJumpOnly = new GamepadState(true, "Xbox Wireless Controller", "XInput",
                        0, 0, 0, 0, 0, 0, false, false, false, false,
                        true, false, false, false, false, false, false, false, false, false);
                GamepadState gpJumpAndLeft = new GamepadState(true, "Xbox Wireless Controller", "XInput",
                        -0.95f, 0, 0, 0, 0, 0, false, false, true, false,
                        true, false, false, false, false, false, false, false, false, false);
                ctrl.onStatePolled(GamepadState.DISCONNECTED, gpJumpOnly, 0.016f);
                Thread.sleep(60L);
                ctrl.onStatePolled(gpJumpOnly, gpJumpAndLeft, 0.016f);
                Thread.sleep(100L);
                assertTrue(tlLeft.getBoolean(playerTl),
                        "Beach Volley (Gamepad): moving Left after pressing Jump must move Pou left!");
                ctrl.onStatePolled(gpJumpAndLeft, gpIdle, 0.016f);
                ctrl.notifyMouseUsed();
                Thread.sleep(90L);
                System.out.println("[WASDTest] Beach Volley (zl) WASD + Space + Multi-Touch + Gamepad PASSED!");

                // =================================================================
                // 2. CLIFF JUMP / SKATE #1 (ID 17 -> ow): W / Space Jump + Double Jump
                // =================================================================
                Object owZ41 = z41ById.get(17);
                Object cliffJumpScene = createGame.invoke(owZ41.getClass().getMethod("u").invoke(owZ41), app, xm3, owZ41);
                setStaticField(appViewCls, "t", cliffJumpScene);
                waitForScene(sceneField, "ow");
                Thread.sleep(200L);
                Object activeOw = sceneField.get(null);
                startRound.invoke(activeOw);
                overlayField.set(activeOw, null);
                Thread.sleep(150L);

                assertEquals(PouSceneInspector.SceneKind.MINIGAME_HOLD_JUMP, inspector.inspect().kind());
                Field owC1 = findField(activeOw.getClass(), "c1"); // remaining jumps (2 = ground, 1 = 1st jump, 0 = double jump)
                Field owD1 = findField(activeOw.getClass(), "d1"); // holding jump for higher arc
                owC1.setInt(activeOw, 2);

                // Press W -> First jump + hold arc active
                ctrl.setKeyboardInputState(false, false, true, false, false);
                Thread.sleep(80L);
                assertEquals(1, owC1.getInt(activeOw), "Cliff Jump: pressing W must trigger 1st jump (c1: 2 -> 1)");
                assertTrue(owD1.getBoolean(activeOw), "Cliff Jump: holding W must keep high-jump hold flag d1=true");

                // Release W -> Cuts hold arc cleanly
                ctrl.setKeyboardInputState(false, false, false, false, false);
                Thread.sleep(80L);
                assertFalse(owD1.getBoolean(activeOw), "Cliff Jump: releasing W must release d1=false");

                // Press Space mid-air -> Double Jump!
                ctrl.setKeyboardInputState(false, false, false, false, true);
                Thread.sleep(80L);
                assertEquals(0, owC1.getInt(activeOw), "Cliff Jump: pressing Space mid-air must trigger Double Jump (c1: 1 -> 0)");
                ctrl.clearKeyboardInputState();
                Thread.sleep(80L);
                System.out.println("[WASDTest] Cliff Jump (ow / Skate #1) W + Space + Double-Jump PASSED!");

                // =================================================================
                // 3. CLIFF DASH / SKATE #2 (ID 22 -> jw): W (Lane Up) & S (Lane Down)
                // =================================================================
                Object jwZ41 = z41ById.get(22);
                Object cliffDashScene = createGame.invoke(jwZ41.getClass().getMethod("u").invoke(jwZ41), app, xm3, jwZ41);
                setStaticField(appViewCls, "t", cliffDashScene);
                waitForScene(sceneField, "jw");
                Thread.sleep(200L);
                Object activeJw = sceneField.get(null);
                startRound.invoke(activeJw);
                overlayField.set(activeJw, null);
                findField(activeJw.getClass(), "f1").setBoolean(activeJw, true);
                Field jwLane = findField(activeJw.getClass(), "t1");
                jwLane.setInt(activeJw, 1); // middle lane
                Thread.sleep(150L);

                assertEquals(PouSceneInspector.SceneKind.MINIGAME_SWIPE_LANES, inspector.inspect().kind());

                // Press W -> Lane Up (1 -> 0)
                ctrl.setKeyboardInputState(false, false, true, false, false);
                Thread.sleep(150L);
                ctrl.setKeyboardInputState(false, false, false, false, false);
                Thread.sleep(80L);
                assertEquals(0, jwLane.getInt(activeJw), "Cliff Dash: pressing W must switch lane UP (1 -> 0)");

                // Press S -> Lane Down (0 -> 1)
                ctrl.setKeyboardInputState(false, false, false, true, false);
                Thread.sleep(150L);
                ctrl.setKeyboardInputState(false, false, false, false, false);
                Thread.sleep(80L);
                assertEquals(1, jwLane.getInt(activeJw), "Cliff Dash: pressing S must switch lane DOWN (0 -> 1)");

                // Press S again -> Bottom lane (1 -> 2)
                ctrl.setKeyboardInputState(false, false, false, true, false);
                Thread.sleep(150L);
                ctrl.clearKeyboardInputState();
                Thread.sleep(80L);
                assertEquals(2, jwLane.getInt(activeJw), "Cliff Dash: pressing S again must switch to bottom lane (1 -> 2)");
                System.out.println("[WASDTest] Cliff Dash (jw / Skate #2) W/S lane switching PASSED!");

                // =================================================================
                // 4. HILL DRIVE (ID 21 -> rc1): D/W/Space = Gas, A/S = Brake/Reverse
                // =================================================================
                Object rc1Z41 = z41ById.get(21);
                Object hillScene = createGame.invoke(rc1Z41.getClass().getMethod("u").invoke(rc1Z41), app, xm3, rc1Z41);
                setStaticField(appViewCls, "t", hillScene);
                waitForScene(sceneField, "rc1");
                Thread.sleep(200L);
                Object activeRc1 = sceneField.get(null);
                startRound.invoke(activeRc1);
                overlayField.set(activeRc1, null);
                findField(activeRc1.getClass(), "a1").setBoolean(activeRc1, true);
                Thread.sleep(150L);

                assertEquals(PouSceneInspector.SceneKind.MINIGAME_PEDAL, inspector.inspect().kind());
                Field rcGas = findField(activeRc1.getClass(), "b1");
                Field rcBrake = findField(activeRc1.getClass(), "c1");

                // Press D -> Gas
                ctrl.setKeyboardInputState(false, true, false, false, false);
                Thread.sleep(90L);
                assertTrue(rcGas.getBoolean(activeRc1), "Hill Drive: pressing D must press Gas pedal (b1=true)");
                assertFalse(rcBrake.getBoolean(activeRc1));

                // Switch to A -> Brake/Reverse
                ctrl.setKeyboardInputState(true, false, false, false, false);
                Thread.sleep(90L);
                assertTrue(rcBrake.getBoolean(activeRc1), "Hill Drive: pressing A must press Brake/Reverse pedal (c1=true)");
                assertFalse(rcGas.getBoolean(activeRc1));

                ctrl.clearKeyboardInputState();
                Thread.sleep(90L);
                assertFalse(rcGas.getBoolean(activeRc1));
                assertFalse(rcBrake.getBoolean(activeRc1));
                System.out.println("[WASDTest] Hill Drive (rc1) WASD Gas & Brake PASSED!");
            }
        }
    }

    private static Path findLocalApk() {
        for (String candidate : new String[] {
                "C:/Users/berg/Desktop/pou port to pc/jogo.apk",
                "C:/Users/berg/Desktop/pou port to pc/PouPC/saves/apk/pou.apk",
                "C:/Users/berg/Desktop/pou port to pc/Pou_1.4.141_APKPure.apk"
        }) {
            Path p = Path.of(candidate);
            if (Files.exists(p)) {
                return p;
            }
        }
        return null;
    }

    private static void waitForScene(Field sceneField, String expectedSimpleName) throws Exception {
        for (int i = 0; i < 60; i++) {
            Object s = sceneField.get(null);
            if (s != null && expectedSimpleName.equals(s.getClass().getSimpleName())) {
                return;
            }
            Thread.sleep(50L);
        }
        Object actual = sceneField.get(null);
        fail("Timed out waiting for scene " + expectedSimpleName + ", actual="
                + (actual != null ? actual.getClass().getSimpleName() : "null"));
    }

    private static void setStaticField(Class<?> cls, String name, Object value) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, value);
    }

    private static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name + " in " + cls.getName());
    }
}
