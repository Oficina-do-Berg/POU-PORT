package pou.pc;

import android.app.AlertDialog;
import org.junit.jupiter.api.Test;
import pou.pc.core.DialogSwingBridge;
import pou.pc.importer.ApkImporter;
import pou.pc.input.ConsoleFocusRenderer;
import pou.pc.input.ConsoleGamepadController;
import pou.pc.input.ConsoleUiLocale;
import pou.pc.input.FocusTarget;
import pou.pc.input.GamepadState;
import pou.pc.input.PouSceneInspector;
import pou.pc.runtime.PouGameSession;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ConsoleFocusNavTest {

    private static final Path BRAIN = Path.of("C:/Users/berg/.gemini/antigravity/brain/9cd9be90-a5c9-4441-a042-0a0219b5abe5");

    private static GamepadState idle() {
        return new GamepadState(
                true, "Wireless Controller", "Generic USB (WinMM)",
                0f, 0f, 0f, 0f, 0f, 0f,
                false, false, false, false,
                false, false, false, false,
                false, false, false, false, false, false);
    }

    private static GamepadState withDpad(boolean up, boolean down, boolean left, boolean right) {
        return new GamepadState(
                true, "Wireless Controller", "Generic USB (WinMM)",
                0f, 0f, 0f, 0f, 0f, 0f,
                up, down, left, right,
                false, false, false, false,
                false, false, false, false, false, false);
    }

    private static GamepadState withLeftStick(float lx, float ly) {
        return new GamepadState(
                true, "Wireless Controller", "Generic USB (WinMM)",
                lx, ly, 0f, 0f, 0f, 0f,
                false, false, false, false,
                false, false, false, false,
                false, false, false, false, false, false);
    }

    private static GamepadState withButton(boolean south, boolean east, boolean lb, boolean rb) {
        return new GamepadState(
                true, "Wireless Controller", "Generic USB (WinMM)",
                0f, 0f, 0f, 0f, 0f, 0f,
                false, false, false, false,
                south, east, false, false,
                lb, rb, false, false, false, false);
    }

    private static void saveWithHighlight(PouGameSession session, ConsoleGamepadController ctrl, Path out) throws Exception {
        BufferedImage frame = session.snapshotLatestFrame();
        assertNotNull(frame);
        Graphics2D g2 = frame.createGraphics();
        ConsoleFocusRenderer.render(g2, ctrl, 0, 0, frame.getWidth(), frame.getHeight(),
                session.getSurfaceWidth(), session.getSurfaceHeight());
        g2.dispose();
        ImageIO.write(frame, "png", out.toFile());
    }

    @Test
    void navigatesKitchenShopAndSwitchesRoomsWithConsoleFocus() throws Exception {
        Path apk = java.util.stream.Stream.of(
                        "C:/Users/berg/Desktop/pou port to pc/jogo.apk",
                        "C:/Users/berg/Desktop/pou port to pc/PouPC/saves/apk/pou.apk",
                        "C:/Users/berg/Desktop/pou port to pc/Pou_1.4.141_APKPure.apk")
                .map(Path::of).filter(Files::isRegularFile).findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(apk != null, "Local Pou APK not present");
        Path root = BRAIN.resolve("scratch/console_nav_test_userdata");
        Files.createDirectories(root.resolve("prefs"));
        Path savedPref = BRAIN.resolve("scratch/live_boot_userdata/prefs/me.pou.app_preferences.json");
        if (Files.exists(savedPref)) {
            Files.copy(savedPref, root.resolve("prefs/me.pou.app_preferences.json"), StandardCopyOption.REPLACE_EXISTING);
        }

        ApkImporter.ImportedApk imp = ApkImporter.importApk(
                apk, root.resolve("importer"),
                ConsoleFocusNavTest.class.getClassLoader(), m -> {});

        try (PouGameSession session = new PouGameSession(imp, root, 1280, 720, true);
             ConsoleGamepadController ctrl = new ConsoleGamepadController(session, (l, r) -> {}, m -> {})) {
            session.start();
            Thread.sleep(2000L);

            ctrl.onControllerConnected("Wireless Controller", "Generic USB (WinMM)");
            assertTrue(ctrl.isPlayStationController(), "DualShock should select PlayStation badges");
            ctrl.onStatePolled(GamepadState.DISCONNECTED, idle(), 0.016f);

            FocusTarget initial = ctrl.getFocusedTarget();
            assertNotNull(initial, "Initial console focus target should be discovered in room");
            System.out.println("[ConsoleNav] Initial focus: " + initial.id() + " action=" + initial.actionKind());
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_room1.png"));

            // Spawn 2 poops in Bathroom (fz2.U()) and verify gamepad selects & cleans them both!
            ClassLoader roomCl = session.getActivity().getClass().getClassLoader();
            Class<?> appViewBoot = Class.forName("me.pou.app.view.AppView", false, roomCl);
            Field sBoot = appViewBoot.getDeclaredField("s");
            sBoot.setAccessible(true);
            Object fz2Room = sBoot.get(null);
            if (fz2Room != null && "fz2".equals(fz2Room.getClass().getSimpleName())) {
                Method spawnPoop = fz2Room.getClass().getMethod("U");
                Field poopListField = findField(fz2Room.getClass(), "T1");
                java.util.List<?> poopList = (java.util.List<?>) poopListField.get(fz2Room);
                int beforeCount = poopList.size();
                spawnPoop.invoke(fz2Room);
                spawnPoop.invoke(fz2Room);
                Thread.sleep(150L);
                ctrl.onStatePolled(idle(), idle(), 0.06f);

                // Navigate to a poop (or default focus if soap was already focused -> step up/check targets)
                PouSceneInspector roomInsp = new PouSceneInspector(session);
                PouSceneInspector.SceneSnapshot poopSnap = roomInsp.inspect();
                long poopTargets = poopSnap.targets().stream()
                        .filter(t -> t.id().startsWith("poop_") && t.actionKind() == FocusTarget.ActionKind.CLEAN_POOP)
                        .count();
                assertTrue(poopTargets >= 2, "Bathroom must expose all spawned poops as CLEAN_POOP targets, found=" + poopTargets);

                // Force focus refresh as if entering Bathroom -> must auto-focus poop (-1 priority)
                ctrl.onControllerConnected("Wireless Controller", "Generic USB (WinMM)");
                ctrl.onStatePolled(GamepadState.DISCONNECTED, idle(), 0.06f);
                FocusTarget poopFocus = ctrl.getFocusedTarget();
                assertNotNull(poopFocus);
                assertTrue(poopFocus.id().startsWith("poop_"), "Bathroom with poop should prioritize poop focus, got " + poopFocus.id());
                System.out.println("[ConsoleNav] Poop focused: " + poopFocus.id()
                        + " badge=" + poopFocus.actionHint(true) + " totalPoops=" + poopList.size());
                saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_poop.png"));

                // Press Cross to clean each poop until all spawned poops are gone!
                int expectedCleans = poopList.size();
                for (int p = 0; p < expectedCleans; p++) {
                    GamepadState pressA = withButton(true, false, false, false);
                    ctrl.onStatePolled(idle(), pressA, 0.06f);
                    ctrl.onStatePolled(pressA, idle(), 0.06f);
                    Thread.sleep(220L);
                    ctrl.onStatePolled(idle(), idle(), 0.06f);
                }
                assertEquals(0, poopList.size(), "All Bathroom poops must be cleaned by pressing Cross/A");
                assertEquals("soap", ctrl.getFocusedTarget().id(),
                        "After cleaning all poops, focus must automatically snap back to soap");
                System.out.println("[ConsoleNav] All " + expectedCleans + " poops cleaned via gamepad! Next focus=" + ctrl.getFocusedTarget().id());
            }

            // Step right to Shop button and press Cross (A) to open Shop!
            GamepadState prev = idle();
            for (int i = 0; i < 4; i++) {
                FocusTarget cur = ctrl.getFocusedTarget();
                if (cur != null && "shop".equals(cur.id())) {
                    break;
                }
                GamepadState right = withDpad(false, false, false, true);
                ctrl.onStatePolled(prev, right, 0.016f);
                ctrl.onStatePolled(right, idle(), 0.016f);
                prev = idle();
                Thread.sleep(50L);
            }
            FocusTarget onShop = ctrl.getFocusedTarget();
            System.out.println("[ConsoleNav] Focus after stepping right: " + (onShop != null ? onShop.id() : "null"));
            assertNotNull(onShop);
            assertEquals("shop", onShop.id(), "Stepping right in room should snap cleanly to Shop");

            // Press Cross (South) to open Shop
            GamepadState pressCross = withButton(true, false, false, false);
            ctrl.onStatePolled(idle(), pressCross, 0.016f);
            ctrl.onStatePolled(pressCross, idle(), 0.016f);
            Thread.sleep(900L);

            // Poll again so inspector detects the newly opened Shop (tg3 / of2) overlay
            ctrl.onStatePolled(idle(), idle(), 0.1f);
            FocusTarget shopItem0 = ctrl.getFocusedTarget();
            System.out.println("[ConsoleNav] Shop focus item 0: " + (shopItem0 != null ? shopItem0.id() : "null"));
            assertNotNull(shopItem0);
            assertTrue(shopItem0.id().startsWith("of2_item_"), "Shop should auto-focus first grid item, got: " + shopItem0.id());

            // Press D-Pad Right inside Shop grid -> snaps to next item!
            GamepadState right = withDpad(false, false, false, true);
            ctrl.onStatePolled(idle(), right, 0.016f);
            ctrl.onStatePolled(right, idle(), 0.016f);
            FocusTarget shopItem1 = ctrl.getFocusedTarget();
            System.out.println("[ConsoleNav] Shop focus after right: " + (shopItem1 != null ? shopItem1.id() : "null"));
            assertNotNull(shopItem1);
            assertNotEquals(shopItem0.id(), shopItem1.id(), "D-Pad Right should move focus to next Shop item");
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_shop.png"));

            ClassLoader cl = session.getActivity().getClass().getClassLoader();
            Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, cl);
            Field sceneField = appViewCls.getDeclaredField("s");
            sceneField.setAccessible(true);
            Object roomScene = sceneField.get(null);
            Object app = session.getActivity();
            Field xm3Field = findField(roomScene.getClass(), "j");
            Object xm3 = xm3Field.get(roomScene);
            Class<?> v54Cls = Class.forName("v54", false, cl);
            Class<?> vh0Cls = Class.forName("vh0", false, cl);
            Method openOverlay = v54Cls.getMethod("I", vh0Cls);

            // Test 0.5: Open Breakfast Food Shop (fz0, cat 600 -> nz0 rows with green COMPRAR f04 button!)
            // Verify focus snaps directly onto the green COMPRAR button (NOT dead middle of the row) and buys on Cross!
            Class<?> ez0Cls = Class.forName("ez0", false, cl);
            Constructor<?> ez0Ctor = ez0Cls.getDeclaredConstructor(int.class);
            Object breakfastCat = ez0Ctor.newInstance(600);
            Class<?> fz0Cls = Class.forName("fz0", false, cl);
            Constructor<?> fz0Ctor = fz0Cls.getDeclaredConstructor(
                    app.getClass(), xm3.getClass(), v54Cls, vh0Cls, ez0Cls);
            Object foodShop = fz0Ctor.newInstance(app, xm3, roomScene, null, breakfastCat);
            openOverlay.invoke(roomScene, foodShop);
            Thread.sleep(300L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            FocusTarget buyBtn = ctrl.getFocusedTarget();
            assertNotNull(buyBtn, "Food shop must auto-focus first item's COMPRAR button");
            assertEquals("of2_item_0", buyBtn.id());
            assertTrue(buyBtn.width() < 420f && buyBtn.centerX() > 960f,
                    "Focus must snap tightly onto right-side COMPRAR f04 button, not full row! rect="
                            + buyBtn.left() + "," + buyBtn.top() + " " + buyBtn.width() + "x" + buyBtn.height());
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_foodshop_buy.png"));
            pou.pc.runtime.PouCheatManager shopCoinsCheck = new pou.pc.runtime.PouCheatManager(session);
            int coinsBeforeBuy = shopCoinsCheck.getCoins();
            GamepadState buyPress = withButton(true, false, false, false);
            ctrl.onStatePolled(idle(), buyPress, 0.016f);
            ctrl.onStatePolled(buyPress, idle(), 0.016f);
            Thread.sleep(280L);
            int coinsAfterBuy = shopCoinsCheck.getCoins();
            assertTrue(coinsAfterBuy < coinsBeforeBuy,
                    "Pressing Cross/A on focused COMPRAR button MUST actually buy the food! before="
                            + coinsBeforeBuy + " after=" + coinsAfterBuy);
            System.out.println("[ConsoleNav] Food Shop COMPRAR snapped & bought via gamepad! coins "
                    + coinsBeforeBuy + " -> " + coinsAfterBuy + " btnW=" + buyBtn.width());

            // Test 1: Open Games menu (r51, 28+ games!) and navigate down with Left Stick to verify REAL of2 scrolling!

            Class<?> r51Cls = Class.forName("r51", false, cl);
            Constructor<?> r51Ctor = r51Cls.getDeclaredConstructor(
                    app.getClass(), xm3.getClass(), v54Cls, vh0Cls, java.util.ArrayList.class);
            Object gamesMenu = r51Ctor.newInstance(app, xm3, roomScene, null, null);
            openOverlay.invoke(roomScene, gamesMenu);
            Thread.sleep(350L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);

            GamepadState stickDown = withLeftStick(0f, 1.0f);
            for (int step = 0; step < 10; step++) {
                ctrl.onStatePolled(idle(), stickDown, 0.016f);
                ctrl.onStatePolled(stickDown, idle(), 0.016f);
                Thread.sleep(25L);
            }
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector inspector = new PouSceneInspector(session);
            PouSceneInspector.SceneSnapshot scrolledSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.OVERLAY_SCROLL, scrolledSnap.kind());
            assertNotNull(scrolledSnap.scrollOverlay());
            Field fieldR = findField(scrolledSnap.scrollOverlay().getClass(), "R");
            Field fieldP = findField(scrolledSnap.scrollOverlay().getClass(), "P");
            float scrollR = fieldR.getFloat(scrolledSnap.scrollOverlay());
            float minP = fieldP.getFloat(scrolledSnap.scrollOverlay());
            System.out.println("[ConsoleNav] After analog down in Games Menu (r51): scrollR=" + scrollR + " minP=" + minP
                    + " focused=" + (ctrl.getFocusedTarget() != null ? ctrl.getFocusedTarget().id() : "null"));
            assertTrue(minP < -100f, "Games menu should have scrollable overflow, got minP=" + minP);
            assertTrue(scrollR < -50f, "Scrolling down with Left Stick MUST scroll of2.R (< -50), got R=" + scrollR);
            FocusTarget scrolledFocus = ctrl.getFocusedTarget();
            assertNotNull(scrolledFocus);
            assertTrue(scrolledFocus.top() >= scrolledSnap.scrollClipTop() - 2f
                            && scrolledFocus.bottom() <= scrolledSnap.scrollClipBottom() + 2f,
                    "Focused scroll item must stay inside visible clip viewport ["
                            + scrolledSnap.scrollClipTop() + ".." + scrolledSnap.scrollClipBottom()
                            + "], got [" + scrolledFocus.top() + ".." + scrolledFocus.bottom() + "]");
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_scrolled.png"));

            // Grab a real z41 game instance from the first b51 item in r51.F before closing Games Menu
            Field fieldF = findField(gamesMenu.getClass(), "F");
            java.util.List<?> menuItems = (java.util.List<?>) fieldF.get(gamesMenu);
            Object firstZ41 = null;
            for (Object item : menuItems) {
                for (Field f : item.getClass().getDeclaredFields()) {
                    f.setAccessible(true);
                    Object v = f.get(item);
                    if (v != null && "z41".equals(v.getClass().getSimpleName())) {
                        firstZ41 = v;
                        break;
                    }
                }
                if (firstZ41 != null) break;
            }
            assertNotNull(firstZ41, "Should locate a real z41 minigame descriptor from Games Menu");

            // Press Circle (Back) to close Games Menu
            GamepadState pressCircle = withButton(false, true, false, false);
            ctrl.onStatePolled(idle(), pressCircle, 0.016f);
            ctrl.onStatePolled(pressCircle, idle(), 0.016f);
            Thread.sleep(600L);

            // Press RB (R1) to switch room!
            GamepadState pressRb = withButton(false, false, false, true);
            ctrl.onStatePolled(idle(), idle(), 0.1f);
            ctrl.onStatePolled(idle(), pressRb, 0.016f);
            ctrl.onStatePolled(pressRb, idle(), 0.016f);
            Thread.sleep(800L);
            ctrl.onStatePolled(idle(), idle(), 0.1f);

            FocusTarget nextRoomFocus = ctrl.getFocusedTarget();
            System.out.println("[ConsoleNav] Next room focus after R1: " + (nextRoomFocus != null ? nextRoomFocus.id() : "null"));
            assertNotNull(nextRoomFocus);
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_room2.png"));

            // Test 2: Message popup (AlertDialog) can be closed cleanly with Cross (A) AND Circle (B)!
            AtomicBoolean okClicked = new AtomicBoolean(false);
            AlertDialog msg1 = new AlertDialog.Builder(session.getActivity())
                    .setTitle("Aviso")
                    .setMessage("Mensagem de teste 1")
                    .setPositiveButton("OK", (d, w) -> okClicked.set(true))
                    .create();
            msg1.show();
            assertTrue(msg1.isShowing());
            assertSame(msg1, DialogSwingBridge.getTopActiveDialog());
            ctrl.onStatePolled(idle(), withButton(true, false, false, false), 0.016f);
            ctrl.onStatePolled(withButton(true, false, false, false), idle(), 0.016f);
            assertFalse(msg1.isShowing(), "Pressing Cross/A should close AlertDialog message popup");
            assertTrue(okClicked.get(), "Positive OK listener should have fired");

            AlertDialog msg2 = new AlertDialog.Builder(session.getActivity())
                    .setTitle("Aviso 2")
                    .setMessage("Mensagem de teste 2")
                    .setCancelable(false)
                    .setPositiveButton("OK", (d, w) -> {})
                    .create();
            msg2.show();
            assertTrue(msg2.isShowing());
            ctrl.onStatePolled(idle(), withButton(false, true, false, false), 0.016f);
            ctrl.onStatePolled(withButton(false, true, false, false), idle(), 0.016f);
            assertFalse(msg2.isShowing(), "Pressing Circle/B should also close single-button OK message popup");

            // Test 3: Minigame Game Over (w41) immediately auto-focuses Continue / Play Again (btn_N) with focusVisible=true!
            Method getS41 = firstZ41.getClass().getMethod("u");
            Object s41 = getS41.invoke(firstZ41);
            Class<?> c51Cls = Class.forName("c51", false, cl);
            Constructor<?> c51Ctor = c51Cls.getDeclaredConstructor(boolean.class, String.class, int.class, int.class, Object.class);
            c51Ctor.setAccessible(true);
            Object gameOverInfo = c51Ctor.newInstance(false, "Game Over!", 42, 10, null);

            Class<?> z41Cls = Class.forName("z41", false, cl);
            Method buildW41 = s41.getClass().getMethod("s", app.getClass(), xm3.getClass(), v54Cls, z41Cls, c51Cls);
            Object w41Overlay = buildW41.invoke(s41, app, xm3, roomScene, firstZ41, gameOverInfo);
            openOverlay.invoke(roomScene, w41Overlay);
            Thread.sleep(250L);

            // Simulate coming right out of a minigame with ZERO buttons pressed!
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            assertTrue(ctrl.isFocusVisible(), "Focus highlight MUST appear automatically on Game Over (w41) when controller is active");
            FocusTarget gameOverFocus = ctrl.getFocusedTarget();
            assertNotNull(gameOverFocus, "Game Over overlay must have a focused target");
            System.out.println("[ConsoleNav] Game Over default focus: " + gameOverFocus.id()
                    + " priority=" + gameOverFocus.priorityGroup());
            assertEquals("btn_N", gameOverFocus.id(),
                    "After losing a minigame, default focus MUST land on Continue/Play Again (btn_N), got: " + gameOverFocus.id());
            PouSceneInspector.SceneSnapshot goSnap = inspector.inspect();
            assertTrue(goSnap.targets().stream().noneMatch(t -> "icon_Q".equals(t.id())),
                    "Decorative non-clickable coin icon Q should not be a focus target on w41");
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_gameover.png"));

            // Test 4: Launch REAL minigames via AppView.t (Pou's real async scene loader)!
            Class<?> s41Cls = Class.forName("s41", false, cl);
            Class<?> q51Cls = Class.forName("q51", false, cl);
            Constructor<?> s41Ctor = s41Cls.getDeclaredConstructor(int.class);
            Method createGame = s41Cls.getMethod("A", app.getClass(), xm3.getClass(), z41Cls);
            Method startRound = q51Cls.getMethod("B0");
            Field overlayField = findField(v54Cls, "b0");

            // Launch Sad Tap (ID 5 -> l03)
            Object sadTapScene = createGame.invoke(s41Ctor.newInstance(5), app, xm3, firstZ41);
            setStaticField(appViewCls, "t", sadTapScene);
            waitForScene(sceneField, "l03");
            Thread.sleep(200L);
            Object activeSad = sceneField.get(null);
            startRound.invoke(activeSad);
            overlayField.set(activeSad, null);
            Thread.sleep(150L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector.SceneSnapshot sadSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.MINIGAME_GRID_TAP, sadSnap.kind());
            assertTrue(sadSnap.targets().size() >= 4, "Sad Tap should expose active grid cells, got: " + sadSnap.targets().size());
            assertTrue(ctrl.isFocusVisible(), "Sad Tap grid focus must be visible immediately for controller");
            System.out.println("[ConsoleNav] Sad Tap (l03) cells=" + sadSnap.targets().size()
                    + " focus=" + ctrl.getFocusedTarget().id() + " hint=" + ctrl.getActiveMinigameHint());
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_sadtap.png"));

            // Launch Color Match (ID 4 -> oz)
            Object colorMatchScene = createGame.invoke(s41Ctor.newInstance(4), app, xm3, firstZ41);
            setStaticField(appViewCls, "t", colorMatchScene);
            waitForScene(sceneField, "oz");
            Thread.sleep(200L);
            Object activeCm = sceneField.get(null);
            startRound.invoke(activeCm);
            overlayField.set(activeCm, null);
            Thread.sleep(150L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector.SceneSnapshot cmSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.MINIGAME_GRID_SLIDE, cmSnap.kind());
            assertEquals(42, cmSnap.targets().size(), "Color Match (oz) must expose all 7x6 = 42 grid cells");
            assertNotNull(cmSnap.secondaryTarget(), "Color Match (oz) must expose shuffle button I1");
            // Hold Cross (A) + Right -> activates live row slide highlight!
            GamepadState holdA = withButton(true, false, false, false);
            GamepadState holdARight = new GamepadState(
                    true, "Wireless Controller", "Generic USB (WinMM)",
                    1.0f, 0f, 0f, 0f, 0f, 0f,
                    false, false, false, true,
                    true, false, false, false,
                    false, false, false, false, false, false);
            ctrl.onStatePolled(idle(), holdA, 0.016f);
            ctrl.onStatePolled(holdA, holdARight, 0.016f);
            assertTrue(ctrl.isActiveTouchGrabHighlight(), "Holding A + direction in Color Match must activate live slide grab");
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_colormatch.png"));
            ctrl.onStatePolled(holdARight, idle(), 0.016f);
            assertFalse(ctrl.isActiveTouchGrabHighlight(), "Releasing A in Color Match must release slide grab");
            System.out.println("[ConsoleNav] Color Match (oz) cells=" + cmSnap.targets().size()
                    + " hint=" + ctrl.getActiveMinigameHint());

            // Launch Connect (ID 14 -> u20)
            Object connectScene = createGame.invoke(s41Ctor.newInstance(14), app, xm3, firstZ41);
            setStaticField(appViewCls, "t", connectScene);
            waitForScene(sceneField, "u20");
            Thread.sleep(200L);
            Object activeConn = sceneField.get(null);
            startRound.invoke(activeConn);
            overlayField.set(activeConn, null);
            Thread.sleep(150L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector.SceneSnapshot connSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.MINIGAME_GRID_PATH, connSnap.kind());
            assertTrue(connSnap.targets().size() >= 25, "Connect (u20) must expose >= 25 grid cells");
            System.out.println("[ConsoleNav] Connect (u20) cells=" + connSnap.targets().size()
                    + " hint=" + ctrl.getActiveMinigameHint());

            // Launch Star Popper (ID 29 -> om3): verify widescreen wheel centering g1 == d1 / 2 + live aim + mouse release!
            Object starPopperScene = createGame.invoke(s41Ctor.newInstance(29), app, xm3, firstZ41);
            setStaticField(appViewCls, "t", starPopperScene);
            waitForScene(sceneField, "om3");
            Thread.sleep(200L);
            Object activeStar = sceneField.get(null);
            startRound.invoke(activeStar);
            overlayField.set(activeStar, null);
            Thread.sleep(150L);
            float om3D1 = findField(activeStar.getClass(), "d1").getFloat(activeStar);
            float om3G1 = findField(activeStar.getClass(), "g1").getFloat(activeStar);
            assertEquals(om3D1 * 0.5f, om3G1, 1.0f,
                    "Star Popper (om3) wheel center g1 MUST equal d1/2 in widescreen, got g1=" + om3G1 + " d1=" + om3D1);
            // Tilt Left Stick slightly right so aim ray angles cleanly into the centered star wheel!
            GamepadState aimRight = withLeftStick(0.75f, 0f);
            for (int k = 0; k < 5; k++) {
                ctrl.onStatePolled(idle(), aimRight, 0.03f);
                Thread.sleep(25L);
            }
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_starpopper.png"));
            // Verify notifyMouseUsed() yields control completely so idle controller never fights mouse!
            ctrl.notifyMouseUsed();
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            assertFalse(ctrl.isControllerActive(), "notifyMouseUsed must put controller into passive mode");
            // Re-enable controller mode for remaining tests
            ctrl.onControllerConnected("Wireless Controller", "Generic USB (WinMM)");
            System.out.println("[ConsoleNav] Star Popper (om3) centered g1=" + om3G1 + " (d1/2=" + (om3D1 * 0.5f) + ")");

            // Launch Pet Walk (ID 24 -> jj2): verify 5 consecutive joystick moves all advance score cleanly
            // without latching-reset flooding or AppView D/H lockup after move #1!
            Object petWalkScene = createGame.invoke(s41Ctor.newInstance(24), app, xm3, firstZ41);
            setStaticField(appViewCls, "t", petWalkScene);
            waitForScene(sceneField, "jj2");
            Thread.sleep(200L);
            Object activePetWalk = sceneField.get(null);
            startRound.invoke(activePetWalk);
            overlayField.set(activePetWalk, null);
            Thread.sleep(150L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector.SceneSnapshot pwSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.MINIGAME_SWIPE_3WAY, pwSnap.kind());

            Object h1Score = findField(activePetWalk.getClass(), "h1").get(activePetWalk);
            Method scoreGet = h1Score.getClass().getMethod("d");
            Object x1Obstacles = findField(activePetWalk.getClass(), "x1").get(activePetWalk);
            Method sparseGet = x1Obstacles.getClass().getMethod("get", int.class);

            GamepadState pwPrev = idle();
            for (int step = 1; step <= 5; step++) {
                int nextObs = ((Number) sparseGet.invoke(x1Obstacles, step)).intValue();
                // 1 = Cloud (Up), 2 = Tree (Right), 3 = Anthill (Down)
                GamepadState stickMove = switch (nextObs) {
                    case 1 -> withLeftStick(0f, -0.95f);
                    case 2 -> withLeftStick(0.95f, 0f);
                    default -> withLeftStick(0f, 0.95f);
                };
                // Hold the stick for 8 consecutive poll frames (~130ms) just like a real player!
                for (int f = 0; f < 8; f++) {
                    ctrl.onStatePolled(pwPrev, stickMove, 0.016f);
                    pwPrev = stickMove;
                    Thread.sleep(16L);
                }
                ctrl.onStatePolled(pwPrev, idle(), 0.016f);
                pwPrev = idle();
                Thread.sleep(120L);
                int curScore = ((Number) scoreGet.invoke(h1Score)).intValue();
                assertEquals(step, curScore,
                        "Pet Walk move #" + step + " (obstacle=" + nextObs + ") MUST advance score cleanly via joystick!");
            }
            System.out.println("[ConsoleNav] Pet Walk (jj2) 5/5 consecutive joystick moves passed! score=" + scoreGet.invoke(h1Score));

            // Test 5: Seamless language change hot-reload (Czech "cs") + localized focus badges & top menu!
            session.restartInPlace("cs", "");
            Thread.sleep(1000L);
            assertFalse(session.isClosed(), "Hot-reload restartInPlace() must NOT close session");
            assertEquals("cs", session.getRuntimeConfig().getLocale().getLanguage(),
                    "Active runtime locale must switch to Czech ('cs') after seamless hot-reload");
            String czechBallBadge = ConsoleUiLocale.actionHint(FocusTarget.ActionKind.TOSS_BALL, true);
            assertEquals("× Hodit míč", czechBallBadge, "Focus badge must localize to Czech after switching language");
            assertEquals("Hra", ConsoleUiLocale.ui("menu.game"), "Top menu bar must localize to Czech");
            System.out.println("[ConsoleNav] Seamless Czech hot-reload verified! Badge=" + czechBallBadge
                    + " Menu=" + ConsoleUiLocale.ui("menu.game"));
            // Restore pt-BR pref so repeated test runs stay consistent
            session.restartInPlace("pt", "BR");
            Thread.sleep(900L);

            // Test 6: Real-time offline progression (simulate 6 hours elapsed while sleeping / closed!)
            Object reloadedAct = session.getActivity();
            Field actXm3Field = findField(reloadedAct.getClass(), "j");
            Object reloadedXm3 = actXm3Field.get(reloadedAct);
            Field fTime = findField(reloadedXm3.getClass(), "e");
            Field fFullness = findField(reloadedXm3.getClass(), "k");
            Field fEnergy = findField(reloadedXm3.getClass(), "x");
            Field fSleeping = findField(reloadedXm3.getClass(), "y");
            Field fDirty = findField(reloadedXm3.getClass(), "t");
            Field fDryFlowers = findField(reloadedXm3.getClass(), "B");
            Field fNextDirtyMs = findField(reloadedXm3.getClass(), "r");
            Field fNextWitherMs = findField(reloadedXm3.getClass(), "A");

            // Put Pou to sleep at 25% energy, 90% fullness, clean, and rewind wall clock by 6 hours
            fFullness.setDouble(reloadedXm3, 90.0);
            fEnergy.setDouble(reloadedXm3, 25.0);
            fSleeping.setBoolean(reloadedXm3, true);
            fDirty.setBoolean(reloadedXm3, false);
            fDryFlowers.setBoolean(reloadedXm3, false);
            fNextDirtyMs.setInt(reloadedXm3, 1800_000); // 30 min until dirty
            fNextWitherMs.setInt(reloadedXm3, 1800_000); // 30 min until flowers dry
            fTime.setDouble(reloadedXm3, (System.currentTimeMillis() / 1000.0) - 21_600.0); // 6 hours ago!

            session.catchUpRealtimeClockNow(120L);
            double afterFullness = fFullness.getDouble(reloadedXm3);
            double afterEnergy = fEnergy.getDouble(reloadedXm3);
            boolean afterSleeping = fSleeping.getBoolean(reloadedXm3);
            boolean afterDirty = fDirty.getBoolean(reloadedXm3);
            boolean afterDryFlowers = fDryFlowers.getBoolean(reloadedXm3);
            System.out.println("[OfflineTime] After 6h offline: fullness=" + String.format("%.1f", afterFullness)
                    + " energy=" + String.format("%.1f", afterEnergy)
                    + " sleeping=" + afterSleeping + " dirty=" + afterDirty + " dryFlowers=" + afterDryFlowers
                    + " toast=" + ConsoleUiLocale.formatOfflineReturnToast(session.getLastOfflineElapsedSeconds()));
            assertTrue(session.getLastOfflineElapsedSeconds() >= 21_500L, "Offline elapsed seconds should reflect 6 hours");
            assertTrue(afterFullness < 75.0, "Fullness must decay over 6 hours offline, got " + afterFullness);
            assertTrue(afterEnergy >= 99.0 && !afterSleeping, "Sleeping Pou must recover to 100% energy and wake up after 6h");
            assertTrue(afterDirty, "Pou must become dirty after 6 hours offline");
            assertTrue(afterDryFlowers, "Garden flowers must dry out after 6 hours offline");

            // Test 7: Outside (ig2) Garden (Zone 3) & Playground Goal/Futebol (Zone 4, subMode 1)!
            ClassLoader cl2 = reloadedAct.getClass().getClassLoader();
            Class<?> appView2 = Class.forName("me.pou.app.view.AppView", false, cl2);
            Field sceneField2 = appView2.getDeclaredField("s");
            sceneField2.setAccessible(true);
            Class<?> ig2Cls = Class.forName("ig2", false, cl2);
            Constructor<?> ig2Ctor = ig2Cls.getDeclaredConstructor(reloadedAct.getClass(), reloadedXm3.getClass(), int.class, int.class);
            Object outsideGarden = ig2Ctor.newInstance(reloadedAct, reloadedXm3, 3, 1);
            setStaticField(appView2, "t", outsideGarden);
            waitForScene(sceneField2, "ig2");
            Thread.sleep(300L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);

            PouSceneInspector.SceneSnapshot gardenSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.OUTSIDE, gardenSnap.kind());
            assertEquals(3, gardenSnap.roomIndex(), "Should be in Outside Zone 3 (Garden)");
            assertTrue(gardenSnap.targets().stream().anyMatch(t -> "out_cloud".equals(t.id()) && t.actionKind() == FocusTarget.ActionKind.WATER_FLOWERS),
                    "Garden must expose Cloud (d1) with WATER_FLOWERS action");
            assertTrue(gardenSnap.targets().stream().anyMatch(t -> "out_phone".equals(t.id()) && t.actionKind() == FocusTarget.ActionKind.TAP),
                    "Garden must expose Phone (S0) with TAP action");
            assertTrue(gardenSnap.targets().stream().noneMatch(t -> "out_door".equals(t.id()) || "out_drive_skate".equals(t.id())),
                    "Garden must NOT leak hidden Door/Drive targets from other zones");
            System.out.println("[ConsoleNav] Outside Garden focus=" + ctrl.getFocusedTarget().id()
                    + " hint=" + ctrl.getActiveMinigameHint());
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_garden.png"));

            // Switch to Playground Goal / Futebol (Zone 4, subMode 1)
            Method switchZone = ig2Cls.getMethod("I0", int.class, int.class);
            switchZone.invoke(sceneField2.get(null), 4, 1);
            Thread.sleep(250L);
            ctrl.onStatePolled(idle(), idle(), 0.06f);
            PouSceneInspector.SceneSnapshot goalSnap = inspector.inspect();
            assertEquals(PouSceneInspector.SceneKind.OUTSIDE_GOAL_POOL, goalSnap.kind(),
                    "Playground Goal must activate OUTSIDE_GOAL_POOL aim/flick mode");
            assertTrue(ctrl.isAimReticleVisible(), "Aim reticle must be visible in Outside Goal/Futebol");
            System.out.println("[ConsoleNav] Outside Goal reticle=(" + ctrl.getAimSurfaceX() + "," + ctrl.getAimSurfaceY()
                    + ") hint=" + ctrl.getActiveMinigameHint());
            saveWithHighlight(session, ctrl, BRAIN.resolve("console_focus_goal.png"));

            // Test 7: Native Cheat Engine (Coins, Max Stats, Level Up, Potions, Foods, Shop Unlocks, Achievements)
            pou.pc.runtime.PouCheatManager cheats = new pou.pc.runtime.PouCheatManager(session);
            int coinsBefore = cheats.getCoins();
            assertTrue(cheats.addCoins(10_000), "addCoins(+10,000) must succeed");
            assertEquals(coinsBefore + 10_000, cheats.getCoins(), "Coin balance must increase by exactly 10,000");
            assertTrue(cheats.setCoins(77_777), "setCoins(77,777) must succeed");
            assertEquals(77_777, cheats.getCoins(), "Coin balance must equal exact setCoins value");

            assertTrue(cheats.maxAllStatsAndCare(true), "maxAllStatsAndCare must succeed");
            int lvlBefore = cheats.getLevel();
            assertTrue(cheats.levelUpBy(1), "levelUpBy(1) must succeed");
            assertEquals(Math.min(cheats.getMaxLevel(), lvlBefore + 1), cheats.getLevel(), "Level must increment by +1");
            assertTrue(cheats.setPouAgeSize(0.5f), "setPouAgeSize(baby) must succeed");
            assertTrue(cheats.setPouAgeSize(1.0f), "setPouAgeSize(adult) must succeed");

            int potionsAdded = cheats.addAllPotions(99);
            assertEquals(8, potionsAdded, "All 8 potions must receive +99");
            int foodsAdded = cheats.addAllFoods(99);
            assertTrue(foodsAdded >= 50, "All foods must receive +99, got=" + foodsAdded);
            int shopUnlocked = cheats.unlockAllShopItems();
            assertTrue(shopUnlocked >= 200, "unlockAllShopItems must unlock hundreds of items, got=" + shopUnlocked);
            int achUnlocked = cheats.unlockAllAchievements();
            assertTrue(achUnlocked >= 1, "unlockAllAchievements must unlock achievements, got=" + achUnlocked);
            System.out.println("[Cheats] Verified! coins=" + cheats.getCoins() + " lvl=" + cheats.getLevel()
                    + " potions=" + potionsAdded + " foods=" + foodsAdded
                    + " shopUnlocked=" + shopUnlocked + " achUnlocked=" + achUnlocked);

            // Test 8: RecompAchievements v1 (270 achievements, 10 leaderboards, live xm3 evaluation, JSON export)
            assertEquals(270, pou.pc.achievements.PouAchievementCatalog.all().size(),
                    "Catalog must contain 212 native + 58 extended = 270 achievements");
            assertEquals(10, pou.pc.achievements.PouAchievementCatalog.leaderboards().size(),
                    "Catalog must contain 10 leaderboards");
            try (pou.pc.achievements.PouAchievementManager achMgr = new pou.pc.achievements.PouAchievementManager(session)) {
                achMgr.pollAndEvaluate();
                assertTrue(achMgr.getUnlockedCount() >= 210,
                        "After maxing stats/coins/level/achievements, tracker must unlock >=210 achievements, got="
                                + achMgr.getUnlockedCount());
                assertTrue(achMgr.getUnlockedEventsSnapshot().contains("coins_50k"),
                        "Must unlock coins_50k when balance >= 50,000");
                assertTrue(achMgr.getUnlockedEventsSnapshot().contains("level_max"),
                        "Must unlock level_max when level == 270");
                assertTrue(achMgr.getUnlockedEventsSnapshot().contains("perfect_care"),
                        "Must unlock perfect_care when all 4 stats are 100%");
                assertTrue(Files.isRegularFile(achMgr.getLocalStorePath()),
                        "Must persist local unlocks to saves/pou_achievements.json");
                System.out.println("[Achievements] Verified! unlocked=" + achMgr.getUnlockedCount()
                        + "/270 pts=" + achMgr.getUnlockedPoints() + "/"
                        + pou.pc.achievements.PouAchievementCatalog.totalPoints());
            }

            // Export fresh docs/recomp-achievements.json synced 100% with PouAchievementCatalog
            String achJson = pou.pc.achievements.PouAchievementCatalog.toRecompAchievementsJson();
            Path workspaceDocs = Path.of("C:/Users/berg/Desktop/pou port to pc/docs/recomp-achievements.json");
            Path projectDocs = Path.of("C:/Users/berg/Desktop/pou port to pc/pou-pc/docs/recomp-achievements.json");
            Files.createDirectories(workspaceDocs.getParent());
            Files.createDirectories(projectDocs.getParent());
            Files.writeString(workspaceDocs, achJson);
            Files.writeString(projectDocs, achJson);
            assertTrue(achJson.contains("\"game\": \"pou-port\""), "Manifest must specify game pou-port");
            assertTrue(achJson.contains("\"source\": \"events\""), "Manifest must specify events source");

            // Verify Main.resolveSaveRoot() points to a portable 'saves' directory when pou.userdata is unset
            String prevProp = System.getProperty("pou.userdata");
            try {
                System.clearProperty("pou.userdata");
                Path resolvedSaves = Main.resolveSaveRoot();
                assertEquals("saves", resolvedSaves.getFileName().toString().toLowerCase(),
                        "Default portable save root must be named 'saves', got: " + resolvedSaves);
                System.out.println("[SavesPath] Resolved portable saves dir: " + resolvedSaves);
            } finally {
                if (prevProp != null) {
                    System.setProperty("pou.userdata", prevProp);
                }
            }
        }
    }

    private static void waitForScene(Field sceneField, String simpleName) throws Exception {
        long deadline = System.currentTimeMillis() + 4000L;
        while (System.currentTimeMillis() < deadline) {
            Object cur = sceneField.get(null);
            if (cur != null && simpleName.equals(cur.getClass().getSimpleName())) {
                return;
            }
            Thread.sleep(40L);
        }
        Object cur = sceneField.get(null);
        fail("Timed out waiting for scene " + simpleName + ", current=" + (cur != null ? cur.getClass().getSimpleName() : "null"));
    }

    private static void setStaticField(Class<?> cls, String name, Object val) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, val);
    }

    private static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name + " on " + cls.getName());
    }
}
