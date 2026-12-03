package pou.pc.input;

import android.graphics.RectF;
import pou.pc.runtime.PouGameSession;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Live structural inspector of Pou's active {@code AppView} scene, modal overlays ({@code vh0}/{@code of2}),
 * rooms ({@code fz2}), outside ({@code ig2}), and minigames ({@code q51}).
 *
 * <p>Extracts exact virtual bounding boxes of interactive buttons, scrollable list/grid items,
 * and game-board tiles directly from runtime memory so console focus-snapping works accurately
 * across portrait, 16:9 widescreen, and 21:9 ultrawide without hardcoded pixel coordinates.</p>
 */
public final class PouSceneInspector {

    public enum SceneKind {
        OVERLAY_SCROLL,
        OVERLAY_DIALOG,
        MAIN_ROOM,
        OUTSIDE,
        OUTSIDE_GOAL_POOL,
        MINIGAME_TILT,
        MINIGAME_DRAG_X,
        MINIGAME_HOLD_JUMP,
        MINIGAME_TAP_FLAP,
        MINIGAME_PEDAL,
        MINIGAME_TWO_HOP,
        MINIGAME_VOLLEY,
        MINIGAME_SWIPE_LANES,
        MINIGAME_SWIPE_3WAY,
        MINIGAME_AIM_RAY,
        MINIGAME_SLINGSHOT,
        MINIGAME_GRID_TAP,
        MINIGAME_GRID_SLIDE,
        MINIGAME_GRID_SWAP,
        MINIGAME_GRID_PATH,
        UNKNOWN
    }

    public record SceneSnapshot(
            String contextKey,
            SceneKind kind,
            float virtualWidth,
            float virtualHeight,
            float scale,
            int roomIndex,
            float pouVirtualX,
            float pouVirtualY,
            List<FocusTarget> targets,
            FocusTarget roomPrevTarget,
            FocusTarget roomNextTarget,
            FocusTarget trayPrevTarget,
            FocusTarget trayNextTarget,
            FocusTarget pauseOrInfoTarget,
            Object scrollOverlay,
            float scrollClipTop,
            float scrollClipBottom,
            float extraX,
            float extraY,
            float cellWidth,
            float cellHeight,
            boolean readyFlag,
            FocusTarget secondaryTarget,
            List<FocusTarget> padTargets,
            int selectedPadIndex
    ) {
        public static final SceneSnapshot EMPTY = new SceneSnapshot(
                "none", SceneKind.UNKNOWN, 1920f, 1080f, 1f, 0,
                960f, 540f, List.of(), null, null, null, null, null, null, 0f, 1080f,
                960f, 540f, 0f, 0f, true, null, List.of(), -1);
    }

    // Complete bytecode-verified classification of all 28 Pou minigames (q51 subclasses)
    private static final Set<String> TILT_MINIGAMES = Set.of("xj3", "j21", "vy3");
    private static final Set<String> DRAG_X_MINIGAMES = Set.of("jz0");
    private static final Set<String> HOLD_JUMP_MINIGAMES = Set.of("gx", "ow");
    private static final Set<String> TAP_FLAP_MINIGAMES = Set.of("ml1");
    private static final Set<String> PEDAL_MINIGAMES = Set.of("rc1");
    private static final Set<String> TWO_HOP_MINIGAMES = Set.of("qj3", "v74");
    private static final Set<String> VOLLEY_MINIGAMES = Set.of("zl");
    private static final Set<String> SWIPE_LANES_MINIGAMES = Set.of("jw");
    private static final Set<String> SWIPE_3WAY_MINIGAMES = Set.of("jj2");
    private static final Set<String> AIM_RAY_MINIGAMES = Set.of("om3", "zm2");
    private static final Set<String> SLINGSHOT_MINIGAMES = Set.of("pd1");
    private static final Set<String> GRID_SLIDE_MINIGAMES = Set.of("oz");
    private static final Set<String> GRID_SWAP_MINIGAMES = Set.of("yz0");
    private static final Set<String> GRID_PATH_MINIGAMES = Set.of("u20", "q20", "zc4");
    // Remaining 7 are GRID_TAP: l03 (Sad Tap), sz (Color Tap), tx1 (Match Tap), a32 (Memory), mw0 (Find Pou), dn2 (Pou Sounds), qq3 (Sudoku)

    private final PouGameSession session;

    public PouSceneInspector(PouGameSession session) {
        this.session = session;
    }

    public SceneSnapshot inspect() {
        try {
            if (session == null || session.getActivity() == null || session.isClosed()) {
                return SceneSnapshot.EMPTY;
            }
            ClassLoader cl = session.getActivity().getClass().getClassLoader();
            Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, cl);

            Object scene = getStatic(appViewCls, "s");
            if (scene == null) {
                return SceneSnapshot.EMPTY;
            }
            float vw = getStaticFloat(appViewCls, "j", 1920f);
            float vh = getStaticFloat(appViewCls, "k", 1080f);
            float scale = getStaticFloat(appViewCls, "l", 1f);
            if (vw <= 0f || vh <= 0f || scale <= 0f) {
                return SceneSnapshot.EMPTY;
            }

            // 1. Check for active modal overlay (v54.b0)
            Object overlay = getField(scene, "b0");
            if (overlay != null) {
                return inspectOverlay(scene, overlay, vw, vh, scale);
            }

            // 2. Check active scene class
            String clsName = scene.getClass().getSimpleName();
            if ("fz2".equals(clsName)) {
                return inspectMainRoom(scene, vw, vh, scale);
            }
            if ("ig2".equals(clsName)) {
                return inspectOutside(scene, vw, vh, scale);
            }
            if (isSubclassNamed(scene.getClass(), "q51")) {
                return inspectMinigame(scene, clsName, vw, vh, scale);
            }
            return inspectGenericScene(scene, clsName, vw, vh, scale);
        } catch (Throwable t) {
            return SceneSnapshot.EMPTY;
        }
    }

    /**
     * Finds a virtual coordinate inside {@code poopTarget} that does NOT overlap Bathroom UI sprites
     * ({@code R1} Shop, {@code Y0} Soap, {@code P0} Shower, {@code w0} Help) so tapping the poop
     * never accidentally opens Shop or grabs Soap/Shower. Returns {@code null} if the poop is
     * completely buried beneath a UI icon (caller can then invoke {@link #cleanPoopDirectly(String)}).
     */
    public float[] findSafePoopTapVirtual(FocusTarget poopTarget) {
        if (poopTarget == null) {
            return null;
        }
        try {
            Object scene = getActiveScene();
            if (scene == null || !"fz2".equals(scene.getClass().getSimpleName())) {
                return new float[] { poopTarget.centerX(), poopTarget.centerY() };
            }
            List<float[]> blockers = new ArrayList<>(4);
            for (String field : new String[] { "R1", "Y0", "P0", "w0" }) {
                Object h04 = getField(scene, field);
                if (h04 != null) {
                    float bx = getFloat(h04, "k", Float.NaN);
                    float by = getFloat(h04, "l", Float.NaN);
                    float bw = getFloat(h04, "e", 0f);
                    float bh = getFloat(h04, "f", 0f);
                    if (!Float.isNaN(bx) && !Float.isNaN(by) && bw > 5f && bh > 5f) {
                        blockers.add(new float[] { bx - 4f, by - 4f, bx + bw + 4f, by + bh + 4f });
                    }
                }
            }

            float cx = poopTarget.centerX();
            float cy = poopTarget.centerY();
            if (!isInsideAnyRect(cx, cy, blockers)) {
                return new float[] { cx, cy };
            }

            // Sample a 7x7 grid inside the poop's exact hitbox and pick the safe point closest to center
            float bestX = Float.NaN;
            float bestY = Float.NaN;
            float bestDistSq = Float.POSITIVE_INFINITY;
            float insetX = Math.min(8f, poopTarget.width() * 0.12f);
            float insetY = Math.min(8f, poopTarget.height() * 0.12f);
            float minX = poopTarget.left() + insetX;
            float maxX = poopTarget.right() - insetX;
            float minY = poopTarget.top() + insetY;
            float maxY = poopTarget.bottom() - insetY;

            for (int gy = 0; gy < 7; gy++) {
                float ty = minY + (maxY - minY) * (gy / 6.0f);
                for (int gx = 0; gx < 7; gx++) {
                    float tx = minX + (maxX - minX) * (gx / 6.0f);
                    if (!isInsideAnyRect(tx, ty, blockers)) {
                        float dx = tx - cx;
                        float dy = ty - cy;
                        float d2 = dx * dx + dy * dy;
                        if (d2 < bestDistSq) {
                            bestDistSq = d2;
                            bestX = tx;
                            bestY = ty;
                        }
                    }
                }
            }
            if (!Float.isNaN(bestX)) {
                return new float[] { bestX, bestY };
            }
            return null;
        } catch (Throwable ignored) {
            return new float[] { poopTarget.centerX(), poopTarget.centerY() };
        }
    }

    /**
     * Cleans a poop ({@code hm2} inside {@code fz2.T1}) directly using Pou's exact {@code fz2.y()}
     * cleanup sequence when the poop spawned completely buried behind Shop/Soap/Shower icons.
     */
    public boolean cleanPoopDirectly(String poopTargetId) {
        if (poopTargetId == null || !poopTargetId.startsWith("poop_")) {
            return false;
        }
        try {
            Object scene = getActiveScene();
            if (scene == null || !"fz2".equals(scene.getClass().getSimpleName())) {
                return false;
            }
            Object listObj = getField(scene, "T1");
            if (!(listObj instanceof List<?> rawPoops)) {
                return false;
            }
            synchronized (rawPoops) {
                var it = rawPoops.iterator();
                while (it.hasNext()) {
                    Object poop = it.next();
                    if (poop == null) {
                        continue;
                    }
                    if (poopTargetId.equals("poop_" + System.identityHashCode(poop))) {
                        Object xm3 = getField(scene, "j");
                        if (xm3 != null) {
                            Method cleanStat = findMethod(xm3.getClass(), "I");
                            if (cleanStat != null) {
                                cleanStat.setAccessible(true);
                                cleanStat.invoke(xm3);
                            }
                        }
                        Method updateHud = findMethod(scene.getClass(), "P");
                        if (updateHud != null) {
                            updateHud.setAccessible(true);
                            updateHud.invoke(scene);
                        }
                        Method getCenterX = findMethod(poop.getClass(), "i");
                        Method getCenterY = findMethod(poop.getClass(), "j");
                        Method spawnCoins = findMethod(scene.getClass(), "d", float.class, float.class);
                        if (getCenterX != null && getCenterY != null && spawnCoins != null) {
                            getCenterX.setAccessible(true);
                            getCenterY.setAccessible(true);
                            spawnCoins.setAccessible(true);
                            float px = ((Number) getCenterX.invoke(poop)).floatValue();
                            float py = ((Number) getCenterY.invoke(poop)).floatValue();
                            spawnCoins.invoke(scene, px, py);
                        }
                        Object app = getField(scene, "a");
                        if (app != null) {
                            Object soundMgr = getField(app, "m");
                            if (soundMgr != null) {
                                int soundId = getInt(soundMgr, "p", -1);
                                Method playSound = findMethod(soundMgr.getClass(), "d", int.class);
                                if (soundId >= 0 && playSound != null) {
                                    playSound.setAccessible(true);
                                    playSound.invoke(soundMgr, soundId);
                                }
                            }
                        }
                        it.remove();
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private Object getActiveScene() {
        try {
            if (session == null || session.getActivity() == null || session.isClosed()) {
                return null;
            }
            ClassLoader cl = session.getActivity().getClass().getClassLoader();
            Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, cl);
            return getStatic(appViewCls, "s");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isInsideAnyRect(float x, float y, List<float[]> rects) {
        for (float[] r : rects) {
            if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) {
                return true;
            }
        }
        return false;
    }

    /**
     * Smoothly scrolls an {@code of2} overlay container so {@code target} sits comfortably inside
     * its visible clip viewport {@code [scrollClipTop .. scrollClipBottom]}.
     */
    public boolean ensureScrollItemVisible(SceneSnapshot snap, FocusTarget target) {
        if (snap == null || target == null || !target.isScrollItem()) {
            return false;
        }
        Object of2 = target.scrollContainer();
        float clipTop = snap.scrollClipTop();
        float clipBottom = snap.scrollClipBottom();
        if (of2 == null || clipBottom <= clipTop + 20f) {
            return false;
        }
        float margin = Math.min(48f, (clipBottom - clipTop) * 0.12f);
        float deltaY = 0f;
        if (target.top() < clipTop + margin) {
            deltaY = (clipTop + margin) - target.top();
        } else if (target.bottom() > clipBottom - margin) {
            deltaY = (clipBottom - margin) - target.bottom();
        }
        if (Math.abs(deltaY) < 1f) {
            return false;
        }
        return scrollOverlayBy(of2, deltaY);
    }

    /**
     * Directly scrolls a Pou {@code of2} scrollable overlay by {@code deltaY} virtual pixels
     * (negative scrolls down to reveal lower items, positive scrolls up), clamping to {@code [P .. 0]}
     * and invoking {@code of2.N()} in safe increments so Pou updates visible indices {@code M..N}
     * and loads item bitmaps ({@code xh0.d()}).
     *
     * <p>Note: {@code of2.g(float,float,float,float)} is an empty no-op in Pou's bytecode; real
     * scrolling mutates {@code of2.R} and invokes {@code of2.N()}.</p>
     */
    public boolean scrollOverlayBy(Object of2, float deltaY) {
        if (of2 == null || Math.abs(deltaY) < 0.5f) {
            return false;
        }
        try {
            float currentR = getFloat(of2, "R", 0f);
            float minP = Math.min(0f, getFloat(of2, "P", 0f));
            float targetR = Math.min(0f, Math.max(minP, currentR + deltaY));
            if (Math.abs(targetR - currentR) < 0.5f) {
                return false;
            }
            float clipTop = getFloat(of2, "I", 0f);
            float clipBottom = getFloat(of2, "K", clipTop + 400f);
            float maxStep = Math.max(120f, (clipBottom - clipTop) * 0.45f);

            Method refreshVisible = findMethod(of2.getClass(), "N");
            if (refreshVisible != null) {
                refreshVisible.setAccessible(true);
            }
            // Cancel touch-drag & fling inertia so they do not fight controller scroll
            setBoolean(of2, "O", false);
            setFloat(of2, "T", 0f);

            float diff = targetR - currentR;
            int steps = Math.max(1, (int) Math.ceil(Math.abs(diff) / maxStep));
            for (int i = 1; i <= steps; i++) {
                float r = (i == steps) ? targetR : currentR + diff * ((float) i / steps);
                setFloat(of2, "R", r);
                if (refreshVisible != null) {
                    refreshVisible.invoke(of2);
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private SceneSnapshot inspectOverlay(Object scene, Object overlay, float vw, float vh, float scale) {
        String overlayName = overlay.getClass().getSimpleName();
        List<FocusTarget> targets = new ArrayList<>();
        boolean isScroll = isSubclassNamed(overlay.getClass(), "of2");
        float clipTop = 0f;
        float clipBottom = vh;

        if (isScroll) {
            float clipH = getFloat(overlay, "H", 0f);
            float clipI = getFloat(overlay, "I", 0f);
            float clipJ = getFloat(overlay, "J", vw);
            float clipK = getFloat(overlay, "K", vh);
            float scrollR = getFloat(overlay, "R", 0f);
            float minP = getFloat(overlay, "P", 0f);
            float clampedScroll = Math.min(0f, Math.max(scrollR, minP));
            clipTop = clipI;
            clipBottom = clipK;

            Object listObj = getField(overlay, "F");
            if (listObj instanceof List<?> rawList) {
                List<?> copy;
                synchronized (rawList) {
                    copy = new ArrayList<>(rawList);
                }
                for (int i = 0; i < copy.size(); i++) {
                    Object item = copy.get(i);
                    if (item == null) {
                        continue;
                    }
                    float ix = getFloat(item, "f", Float.NaN);
                    float iy = getFloat(item, "g", Float.NaN);
                    float iw = getFloat(item, "h", 0f);
                    float ih = getFloat(item, "i", 0f);
                    if (Float.isNaN(ix) || Float.isNaN(iy) || iw < 16f || ih < 16f) {
                        continue;
                    }
                    float screenLeft = clipH + ix;
                    float screenTop = clipI + clampedScroll + iy;
                    List<float[]> innerButtons = extractInnerF04Buttons(item, screenLeft, screenTop);
                    if (!innerButtons.isEmpty()) {
                        for (int b = 0; b < innerButtons.size(); b++) {
                            float[] br = innerButtons.get(b);
                            String id = (b == 0) ? ("of2_item_" + i) : ("of2_item_" + i + "_b" + b);
                            targets.add(new FocusTarget(
                                    id,
                                    br[0], br[1], br[2], br[3],
                                    FocusTarget.ActionKind.TAP, 0,
                                    overlay, i, iy, ih));
                        }
                    } else {
                        targets.add(new FocusTarget(
                                "of2_item_" + i,
                                screenLeft, screenTop, iw, ih,
                                FocusTarget.ActionKind.TAP, 0,
                                overlay, i, iy, ih));
                    }
                }
            }
            // Add header/footer buttons (f04 buttons like Privacy Policy, plus close/back/coins h04)
            collectOverlayButtons(overlay, vw, vh, targets, 1);
            // Make sure close/back buttons don't duplicate or sit out of bounds
            return new SceneSnapshot(
                    "overlay:" + overlayName + ":" + System.identityHashCode(overlay),
                    SceneKind.OVERLAY_SCROLL,
                    vw, vh, scale, 0, vw * 0.5f, vh * 0.5f,
                    deduplicateTargets(targets),
                    null, null, null, null, null,
                    overlay, clipTop, clipBottom,
                    vw * 0.5f, vh * 0.5f, 0f, 0f, true, null, List.of(), -1);
        }

        // Non-scroll modal dialog (e.g. w41 Game Over / Pause, yh1 Pou Info, jn3 Status, Achievement popup)
        collectOverlayButtons(overlay, vw, vh, targets, 0);
        return new SceneSnapshot(
                "overlay:" + overlayName + ":" + System.identityHashCode(overlay),
                SceneKind.OVERLAY_DIALOG,
                vw, vh, scale, 0, vw * 0.5f, vh * 0.5f,
                deduplicateTargets(targets),
                null, null, null, null, null,
                null, 0f, vh,
                vw * 0.5f, vh * 0.5f, 0f, 0f, true, null, List.of(), -1);
    }

    /**
     * Inspects an {@code xh0} scroll-row item (such as Food Shop {@code nz0} or Potion Shop {@code om2})
     * for inner enabled {@code f04} action buttons (e.g. BUY / COMPRAR / UNLOCK / USE). Their {@code RectF h}
     * is stored in row-local coordinates and translated to virtual screen coordinates so controller focus
     * snaps directly onto the actionable button rather than dead space in the middle of the row.
     */
    private List<float[]> extractInnerF04Buttons(Object xh0Item, float rowScreenLeft, float rowScreenTop) {
        List<float[]> out = new ArrayList<>(2);
        Class<?> c = xh0Item.getClass();
        while (c != null && c != Object.class && !"xh0".equals(c.getSimpleName())) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Object val;
                try {
                    val = f.get(xh0Item);
                } catch (Throwable t) {
                    continue;
                }
                if (val == null || !"f04".equals(val.getClass().getSimpleName())) {
                    continue;
                }
                if (getBoolean(val, "q", false)) {
                    continue; // disabled button
                }
                Object rectObj = getField(val, "h");
                if (!(rectObj instanceof RectF r)) {
                    continue;
                }
                float w = r.right - r.left;
                float h = r.bottom - r.top;
                if (w < 20f || h < 20f) {
                    continue;
                }
                out.add(new float[] { rowScreenLeft + r.left, rowScreenTop + r.top, w, h });
            }
            c = c.getSuperclass();
        }
        if (out.size() > 1) {
            out.sort((a, b) -> Float.compare(a[0], b[0]));
        }
        return out;
    }

    private void collectOverlayButtons(Object overlay, float vw, float vh, List<FocusTarget> out, int priorityGroup) {
        boolean isGameOverOrStart = isSubclassNamed(overlay.getClass(), "w41");
        boolean isMinigamePause = isSubclassNamed(overlay.getClass(), "gh2");
        Class<?> c = overlay.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Object val;
                try {
                    val = f.get(overlay);
                } catch (Throwable t) {
                    continue;
                }
                if (val == null) {
                    continue;
                }
                String fieldName = f.getName();
                String tn = val.getClass().getSimpleName();
                if ("f04".equals(tn)) {
                    int btnPriority = priorityGroup;
                    if ((isGameOverOrStart && "N".equals(fieldName))
                            || (isMinigamePause && "x".equals(fieldName))) {
                        // Primary Continue / Play Again / Resume button always wins default focus!
                        btnPriority = priorityGroup - 1;
                    }
                    FocusTarget ft = extractF04("btn_" + fieldName, val, vw, vh, btnPriority);
                    if (ft != null) {
                        out.add(ft);
                    }
                } else if ("h04".equals(tn)) {
                    if (isGameOverOrStart && "Q".equals(fieldName)) {
                        // Decorative coin icon next to earned coins (not clickable in w41.n)
                        continue;
                    }
                    // On overlays, skip tiny/decorative icons or full-screen background panels
                    FocusTarget ft = extractH04("icon_" + fieldName, val, vw, vh,
                            FocusTarget.ActionKind.TAP, priorityGroup + 1);
                    if (ft != null && ft.width() < vw * 0.75f && ft.height() < vh * 0.65f) {
                        out.add(ft);
                    }
                }
            }
            c = c.getSuperclass();
        }
    }

    private SceneSnapshot inspectMainRoom(Object scene, float vw, float vh, float scale) {
        int roomIdx = getInt(scene, "l0", 1);
        float[] pouPos = readPouCenter(scene, "x0", vw * 0.5f, vh * 0.50f);

        List<FocusTarget> targets = new ArrayList<>();
        FocusTarget trayPrev = null;
        FocusTarget trayNext = null;

        // Primary room-specific bottom tray actions (priority 0 = default focused!)
        switch (roomIdx) {
            case 1 -> { // Kitchen
                addH04(targets, "food_item", scene, "I0", vw, vh, FocusTarget.ActionKind.DRAG_TO_POU, 0);
                addH04(targets, "fridge", scene, "F0", vw, vh, FocusTarget.ActionKind.TAP, 1);
                trayPrev = addH04(targets, "food_prev", scene, "N0", vw, vh, FocusTarget.ActionKind.TAP, 1);
                trayNext = addH04(targets, "food_next", scene, "M0", vw, vh, FocusTarget.ActionKind.TAP, 1);
            }
            case 2 -> { // Bathroom
                // Any poops on the floor (fz2.T1 = ArrayList<hm2>) get top priority (-1) so the player
                // can clean every poop directly with D-Pad/Stick + A/Cross before washing Pou!
                Object poopListObj = getField(scene, "T1");
                if (poopListObj instanceof List<?> rawPoops) {
                    List<?> poopsCopy;
                    synchronized (rawPoops) {
                        poopsCopy = new ArrayList<>(rawPoops);
                    }
                    for (Object poop : poopsCopy) {
                        if (poop == null) {
                            continue;
                        }
                        FocusTarget ft = extractH04(
                                "poop_" + System.identityHashCode(poop),
                                poop, vw, vh, FocusTarget.ActionKind.CLEAN_POOP, -1);
                        if (ft != null) {
                            targets.add(ft);
                        }
                    }
                }
                addH04(targets, "soap", scene, "Y0", vw, vh, FocusTarget.ActionKind.RUB_POU, 0);
                addH04(targets, "shower", scene, "P0", vw, vh, FocusTarget.ActionKind.RUB_POU, 1);
            }
            case 3 -> { // Lab
                addH04(targets, "potion_item", scene, "m1", vw, vh, FocusTarget.ActionKind.DRAG_TO_POU, 0);
                addH04(targets, "shelf", scene, "j1", vw, vh, FocusTarget.ActionKind.TAP, 1);
                trayPrev = addH04(targets, "potion_prev", scene, "r1", vw, vh, FocusTarget.ActionKind.TAP, 1);
                trayNext = addH04(targets, "potion_next", scene, "q1", vw, vh, FocusTarget.ActionKind.TAP, 1);
            }
            case 4 -> { // Game Room
                addH04(targets, "games", scene, "t1", vw, vh, FocusTarget.ActionKind.TAP, 0);
                addH04(targets, "ball", scene, "u1", vw, vh, FocusTarget.ActionKind.TOSS_BALL, 1);
            }
            case 5 -> { // Bedroom
                addH04(targets, "lamp", scene, "E1", vw, vh, FocusTarget.ActionKind.TAP, 0);
                addH04(targets, "closet", scene, "K1", vw, vh, FocusTarget.ActionKind.TAP, 1);
            }
            case 6 -> { // Hall
                addH04(targets, "outside", scene, "O1", vw, vh, FocusTarget.ActionKind.TAP, 0);
                addH04(targets, "mic", scene, "N1", vw, vh, FocusTarget.ActionKind.TAP, 1);
            }
        }

        // Common bottom-right Shop button
        addH04(targets, "shop", scene, "R1", vw, vh, FocusTarget.ActionKind.TAP, 1);

        // Pou himself in center (allows petting Pou with A/Cross!)
        targets.add(new FocusTarget(
                "pou_body",
                pouPos[0] - 135f, pouPos[1] - 145f, 270f, 270f,
                FocusTarget.ActionKind.PET_POU, 1, null, -1, 0f, 0f));

        // Room header controls (Camera, <, >, ?)
        addH04(targets, "camera", scene, "v0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        FocusTarget roomPrev = addH04(targets, "room_prev", scene, "u0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        FocusTarget roomNext = addH04(targets, "room_next", scene, "t0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        addH04(targets, "help", scene, "w0", vw, vh, FocusTarget.ActionKind.TAP, 2);

        // Top HUD (Coins, 4 status bars, Level/Pou Info)
        FocusTarget infoBtn = addTopHud(targets, scene, vw, vh);

        return new SceneSnapshot(
                "room:" + roomIdx,
                SceneKind.MAIN_ROOM,
                vw, vh, scale, roomIdx,
                pouPos[0], pouPos[1],
                deduplicateTargets(targets),
                roomPrev, roomNext, trayPrev, trayNext, infoBtn,
                null, 0f, vh,
                pouPos[0], pouPos[1], 0f, 0f, true, null, List.of(), -1);
    }

    private SceneSnapshot inspectOutside(Object scene, float vw, float vh, float scale) {
        int zoneIdx = getInt(scene, "l0", 1);      // 1=House, 2=Pet, 3=Garden, 4=Playground, 5=Garage
        int subMode = getInt(scene, "s0", 1);      // 1=Goal, 2=Pool, 3=Car, 4=Skateboard
        boolean hasSubArrows = getBoolean(scene, "r0", false);
        boolean playgroundReady = getBoolean(scene, "m1", true);
        boolean ballReady = getBoolean(scene, "o1", true);
        float[] pouPos = readPouCenter(scene, "G0", vw * 0.80f, vh * 0.65f);

        // Read Pou's dirty/dry-flower flags from xm3 (v54.j) so Garden Cloud knows whether to wash Pou too!
        boolean pouDirty = false;
        boolean flowersDry = true;
        Object xm3 = getField(scene, "j");
        if (xm3 != null) {
            pouDirty = getBoolean(xm3, "t", false);
            flowersDry = getBoolean(xm3, "B", false);
        }

        List<FocusTarget> targets = new ArrayList<>();

        // Exact bytecode-verified Outside (ig2) HUD fields:
        // D0 = Prev Zone, C0 = Next Zone, A0 = Camera, B0 = Help, S0 = Phone, U0 = Shop, F0/E0 = Prev/Next Sub-mode
        FocusTarget roomPrev = addH04(targets, "out_prev", scene, "D0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        FocusTarget roomNext = addH04(targets, "out_next", scene, "C0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        addH04(targets, "out_cam", scene, "A0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        FocusTarget helpBtn = addH04(targets, "out_help", scene, "B0", vw, vh, FocusTarget.ActionKind.TAP, 2);

        FocusTarget subPrev = null;
        FocusTarget subNext = null;
        if (hasSubArrows) {
            subPrev = addH04(targets, "out_sub_prev", scene, "F0", vw, vh, FocusTarget.ActionKind.TAP, 2);
            subNext = addH04(targets, "out_sub_next", scene, "E0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        }

        // Bottom-left Phone (S0) and Bottom-right Shop (U0)
        addH04(targets, "out_phone", scene, "S0", vw, vh, FocusTarget.ActionKind.TAP, 1);
        addH04(targets, "out_shop", scene, "U0", vw, vh, FocusTarget.ActionKind.TAP, 1);

        // Playground Goal (s0 == 1) & Pool (s0 == 2) when Pou is NOT tired -> dedicated Aim Reticle + Flick mode!
        if (zoneIdx == 4 && playgroundReady && (subMode == 1 || subMode == 2)) {
            float ballX = vw * 0.5f;
            float ballY = getFloat(scene, "x1", vh - 180f);
            return new SceneSnapshot(
                    "outside:4:" + subMode,
                    SceneKind.OUTSIDE_GOAL_POOL,
                    vw, vh, scale, subMode,
                    pouPos[0], pouPos[1],
                    deduplicateTargets(targets),
                    roomPrev, roomNext, subPrev, subNext, helpBtn,
                    null, 0f, vh,
                    ballX, ballY, 0f, 0f, ballReady, null, List.of(), subMode);
        }

        // Zone-specific interactive targets ONLY (never leak hidden sprites from other zones!)
        FocusTarget secondary = null;
        float extraX = pouPos[0];
        float extraY = pouPos[1];
        boolean extraFlag = true;
        switch (zoneIdx) {
            case 1 -> { // House: Door (X0) to go back inside
                addH04(targets, "out_door", scene, "X0", vw, vh, FocusTarget.ActionKind.TAP, 0);
            }
            case 2 -> { // Pet: Walk button (M2 -> Pet Walk minigame)
                addH04(targets, "out_walk", scene, "M2", vw, vh, FocusTarget.ActionKind.TAP, 0);
            }
            case 3 -> { // Garden: Cloud (d1 -> water flowers & wash Pou!)
                secondary = addH04(targets, "out_cloud", scene, "d1", vw, vh, FocusTarget.ActionKind.WATER_FLOWERS, 0);
                extraX = getFloat(scene, "k1", vw * 0.65f); // divider between flowers (left) and Pou (right)
                extraY = getFloat(scene, "l1", vh * 0.60f); // rain ceiling (must hold y < l1)
                extraFlag = pouDirty;
            }
            case 4 -> { // Playground when Pou is tired (!m1): Door (X0) to go inside & sleep
                addH04(targets, "out_door", scene, "X0", vw, vh, FocusTarget.ActionKind.TAP, 0);
            }
            case 5 -> { // Garage: Drive (Car s0==3 -> Hill Drive) or Skate (Skateboard s0==4 -> Cliff games)
                addH04(targets, "out_drive_skate", scene, "J2", vw, vh, FocusTarget.ActionKind.TAP, 0);
            }
        }

        // Pou himself outdoors (can be petted for fun!)
        targets.add(new FocusTarget(
                "pou_body",
                pouPos[0] - 110f, pouPos[1] - 120f, 220f, 220f,
                FocusTarget.ActionKind.PET_POU, 1, null, -1, 0f, 0f));

        addTopHud(targets, scene, vw, vh);
        return new SceneSnapshot(
                "outside:" + zoneIdx + ":" + subMode + (playgroundReady ? "" : ":tired"),
                SceneKind.OUTSIDE,
                vw, vh, scale, zoneIdx,
                pouPos[0], pouPos[1],
                deduplicateTargets(targets),
                roomPrev, roomNext, subPrev, subNext, helpBtn,
                null, 0f, vh,
                extraX, extraY, flowersDry ? 1f : 0f, 0f, extraFlag, secondary, List.of(), subMode);
    }

    private SceneSnapshot inspectMinigame(Object scene, String clsName, float vw, float vh, float scale) {
        SceneKind kind;
        if (TILT_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_TILT;
        } else if (DRAG_X_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_DRAG_X;
        } else if (HOLD_JUMP_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_HOLD_JUMP;
        } else if (TAP_FLAP_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_TAP_FLAP;
        } else if (PEDAL_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_PEDAL;
        } else if (TWO_HOP_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_TWO_HOP;
        } else if (VOLLEY_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_VOLLEY;
        } else if (SWIPE_LANES_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_SWIPE_LANES;
        } else if (SWIPE_3WAY_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_SWIPE_3WAY;
        } else if (AIM_RAY_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_AIM_RAY;
        } else if (SLINGSHOT_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_SLINGSHOT;
        } else if (GRID_SLIDE_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_GRID_SLIDE;
        } else if (GRID_SWAP_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_GRID_SWAP;
        } else if (GRID_PATH_MINIGAMES.contains(clsName)) {
            kind = SceneKind.MINIGAME_GRID_PATH;
        } else {
            kind = SceneKind.MINIGAME_GRID_TAP;
        }

        // On q51, r0 is the Pause button and u0 is the Camera button!
        FocusTarget pauseBtn = extractH04FromField("pause", scene, "r0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        if (pauseBtn == null) {
            pauseBtn = extractH04FromField("pause", scene, "u0", vw, vh, FocusTarget.ActionKind.TAP, 2);
        }

        List<FocusTarget> targets = new ArrayList<>();
        List<FocusTarget> padTargets = new ArrayList<>();
        FocusTarget secondaryTarget = null;
        float extraX = vw * 0.5f;
        float extraY = vh * 0.5f;
        float cellW = 0f;
        float cellH = 0f;
        boolean readyFlag = true;
        int selectedPadIndex = -1;

        switch (clsName) {
            case "jz0" -> { // Food Drop: direct horizontal drag at y = c1
                extraX = getFloat(scene, "b1", vw * 0.5f);
                extraY = getFloat(scene, "c1", vh * 0.9f);
            }
            case "om3" -> { // Star Popper: shooter origin (p1 + y1*k1, r1 + z1*k1)
                float p1 = getFloat(scene, "p1", 0f);
                float r1 = getFloat(scene, "r1", 0f);
                float k1 = getFloat(scene, "k1", 1f);
                float y1 = getFloat(scene, "y1", vw * 0.5f);
                float z1 = getFloat(scene, "z1", vh * 0.75f);
                extraX = p1 + y1 * k1;
                extraY = r1 + z1 * k1;
                int state = getInt(scene, "N0", 0);
                int idleState = getInt(scene, "O0", 0);
                int aimState = getInt(scene, "P0", 1);
                readyFlag = (state == idleState || state == aimState);
            }
            case "zm2" -> { // Pou Popper: shooter origin (b1 + r1*i1, d1 + s1*i1)
                float b1 = getFloat(scene, "b1", 0f);
                float d1 = getFloat(scene, "d1", 0f);
                float i1 = getFloat(scene, "i1", 1f);
                float r1 = getFloat(scene, "r1", vw * 0.5f);
                float s1 = getFloat(scene, "s1", vh * 0.8f);
                extraX = b1 + r1 * i1;
                extraY = d1 + s1 * i1;
                int state = getInt(scene, "N0", 0);
                int idleState = getInt(scene, "O0", 0);
                int aimState = getInt(scene, "P0", 1);
                readyFlag = (state == idleState || state == aimState);
            }
            case "pd1" -> { // Hoops: randomized ball slingshot origin (t1, u1)
                extraX = getFloat(scene, "t1", vw * 0.35f);
                extraY = getFloat(scene, "u1", vh * 0.55f);
                readyFlag = getBoolean(scene, "p1", true) && !getBoolean(scene, "Y0", false);
            }
            case "l03" -> { // Sad Tap: 6x6 active sub-grid [x1..y1] x [v1..w1] at (f1, h1), cell (o1, p1)
                float left = getFloat(scene, "f1", 0f);
                float top = getFloat(scene, "h1", 0f);
                cellW = getFloat(scene, "o1", 0f);
                cellH = getFloat(scene, "p1", 0f);
                int minCol = Math.max(0, getInt(scene, "x1", 0));
                int maxCol = Math.min(5, getInt(scene, "y1", 5));
                int minRow = Math.max(0, getInt(scene, "v1", 0));
                int maxRow = Math.min(5, getInt(scene, "w1", 5));
                addGridCells(targets, left, top, cellW, cellH, minRow, maxRow, minCol, maxCol, FocusTarget.ActionKind.TAP);
            }
            case "sz" -> { // Color Tap: 6x6 active sub-grid [c1..e1] rows x [d1..f1] cols at (g1, i1), cell (p1, q1)
                float left = getFloat(scene, "g1", 0f);
                float top = getFloat(scene, "i1", 0f);
                cellW = getFloat(scene, "p1", 0f);
                cellH = getFloat(scene, "q1", 0f);
                int minRow = Math.max(0, getInt(scene, "c1", 0));
                int maxRow = Math.min(5, getInt(scene, "e1", 5));
                int minCol = Math.max(0, getInt(scene, "d1", 0));
                int maxCol = Math.min(5, getInt(scene, "f1", 5));
                addGridCells(targets, left, top, cellW, cellH, minRow, maxRow, minCol, maxCol, FocusTarget.ActionKind.TAP);
            }
            case "tx1" -> { // Match Tap: 7x6 grid at (e1, g1), cell (n1, o1)
                float left = getFloat(scene, "e1", 0f);
                float top = getFloat(scene, "g1", 0f);
                cellW = getFloat(scene, "n1", 0f);
                cellH = getFloat(scene, "o1", 0f);
                int rows = Math.max(1, getInt(scene, "b1", 7));
                int cols = Math.max(1, getInt(scene, "c1", 6));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.TAP);
            }
            case "a32" -> { // Memory: 6x6 active sub-grid [d1..f1] rows x [e1..g1] cols at (h1, j1), cell (s1, t1)
                float left = getFloat(scene, "h1", 0f);
                float top = getFloat(scene, "j1", 0f);
                cellW = getFloat(scene, "s1", 0f);
                cellH = getFloat(scene, "t1", 0f);
                int minRow = Math.max(0, getInt(scene, "d1", 0));
                int maxRow = Math.min(5, getInt(scene, "f1", 5));
                int minCol = Math.max(0, getInt(scene, "e1", 0));
                int maxCol = Math.min(5, getInt(scene, "g1", 5));
                addGridCells(targets, left, top, cellW, cellH, minRow, maxRow, minCol, maxCol, FocusTarget.ActionKind.TAP);
            }
            case "mw0" -> { // Find Pou: V0 cups across width at Y = W0 + Z0
                int cups = Math.max(2, Math.min(5, getInt(scene, "V0", 3)));
                float w0 = getFloat(scene, "W0", vh * 0.55f);
                float z0 = getFloat(scene, "Z0", 0f);
                float fScale = getFloat(scene, "f", 2.25f);
                float cupW = vw / cups;
                float cupH = 170f * fScale;
                float cupTop = (w0 + z0) - cupH * 0.5f;
                readyFlag = (getInt(scene, "N0", 0) == 0);
                for (int i = 0; i < cups; i++) {
                    targets.add(new FocusTarget(
                            "cup_" + i,
                            i * cupW + 10f, cupTop, Math.max(40f, cupW - 20f), cupH,
                            FocusTarget.ActionKind.TAP, 0, null, -1, 0f, 0f));
                }
            }
            case "dn2" -> { // Pou Sounds: 4 Simon pads X0[0..3] in 2x2 quadrants
                float z0 = getFloat(scene, "Z0", vh * 0.55f);
                float y0 = getFloat(scene, "Y0", vh * 0.25f);
                float a1 = getFloat(scene, "a1", vh * 0.85f);
                float halfW = vw * 0.5f;
                float topH = Math.max(60f, z0 - y0);
                float botH = Math.max(60f, a1 - z0);
                float padW = Math.min(halfW - 24f, topH * 1.15f);
                float leftX = (halfW - padW) * 0.5f;
                float rightX = halfW + (halfW - padW) * 0.5f;
                readyFlag = !getBoolean(scene, "S0", false);
                targets.add(new FocusTarget("sound_0", leftX, y0 + 12f, padW, topH - 24f, FocusTarget.ActionKind.TAP, 0, null, -1, 0f, 0f));
                targets.add(new FocusTarget("sound_1", rightX, y0 + 12f, padW, topH - 24f, FocusTarget.ActionKind.TAP, 0, null, -1, 0f, 0f));
                targets.add(new FocusTarget("sound_2", leftX, z0 + 12f, padW, botH - 24f, FocusTarget.ActionKind.TAP, 0, null, -1, 0f, 0f));
                targets.add(new FocusTarget("sound_3", rightX, z0 + 12f, padW, botH - 24f, FocusTarget.ActionKind.TAP, 0, null, -1, 0f, 0f));
            }
            case "qq3" -> { // Sudoku: 9x9 grid at (S0, U0), cell (c1, d1) + 9-digit bottom pad at U0 + e1
                float left = getFloat(scene, "S0", 0f);
                float top = getFloat(scene, "U0", 0f);
                float bottom = getFloat(scene, "V0", vh);
                cellW = getFloat(scene, "c1", 0f);
                cellH = getFloat(scene, "d1", 0f);
                float gridH = getFloat(scene, "e1", cellH * 9f);
                addGridCells(targets, left, top, cellW, cellH, 0, 8, 0, 8, FocusTarget.ActionKind.TAP);
                float padH = Math.max(44f, bottom - (top + gridH));
                for (int i = 0; i < 9; i++) {
                    FocusTarget pad = new FocusTarget(
                            "digit_" + (i + 1),
                            left + i * cellW, top + gridH, cellW, padH,
                            FocusTarget.ActionKind.TAP, 1, null, -1, 0f, 0f);
                    padTargets.add(pad);
                    targets.add(pad);
                }
                Object selDigit = getField(scene, "i1");
                if (selDigit != null) {
                    selectedPadIndex = getInt(selDigit, "j0", 1) - 1;
                }
            }
            case "oz" -> { // Color Match: 7x6 row/col slide grid at (e1, g1), cell (n1, o1) + shuffle I1
                float left = getFloat(scene, "e1", 0f);
                float top = getFloat(scene, "g1", 0f);
                cellW = getFloat(scene, "n1", 0f);
                cellH = getFloat(scene, "o1", 0f);
                int rows = Math.max(1, getInt(scene, "b1", 7));
                int cols = Math.max(1, getInt(scene, "c1", 6));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.SLIDE_GRID);
                secondaryTarget = extractH04FromField("shuffle", scene, "I1", vw, vh, FocusTarget.ActionKind.TAP, 1);
            }
            case "yz0" -> { // Food Swap: 9x9 swap grid at (f1, h1), cell (t1, u1)
                float left = getFloat(scene, "f1", 0f);
                float top = getFloat(scene, "h1", 0f);
                cellW = getFloat(scene, "t1", 0f);
                cellH = getFloat(scene, "u1", 0f);
                int rows = Math.max(1, getInt(scene, "b1", 9));
                int cols = Math.max(1, getInt(scene, "c1", 9));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.SWAP_GRID);
            }
            case "u20" -> { // Connect: d1 x e1 (5x5..8x8) pipe grid at (g1, i1), cell (p1, q1)
                float left = getFloat(scene, "g1", 0f);
                float top = getFloat(scene, "i1", 0f);
                cellW = getFloat(scene, "p1", 0f);
                cellH = getFloat(scene, "q1", 0f);
                int rows = Math.max(1, getInt(scene, "d1", 5));
                int cols = Math.max(1, getInt(scene, "e1", 5));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.DRAW_PATH);
            }
            case "q20" -> { // Connect 2: 6x6 chain grid at (i1, k1), cell (r1, s1)
                float left = getFloat(scene, "i1", 0f);
                float top = getFloat(scene, "k1", 0f);
                cellW = getFloat(scene, "r1", 0f);
                cellH = getFloat(scene, "s1", 0f);
                int rows = Math.max(1, getInt(scene, "d1", 6));
                int cols = Math.max(1, getInt(scene, "e1", 6));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.DRAW_PATH);
            }
            case "zc4" -> { // Word Find: c1 x d1 (5x5..8x8) letter grid at (f1, i1), cell (p1, q1)
                float left = getFloat(scene, "f1", 0f);
                float top = getFloat(scene, "i1", 0f);
                cellW = getFloat(scene, "p1", 0f);
                cellH = getFloat(scene, "q1", 0f);
                int rows = Math.max(1, getInt(scene, "c1", 5));
                int cols = Math.max(1, getInt(scene, "d1", 5));
                addGridCells(targets, left, top, cellW, cellH, 0, rows - 1, 0, cols - 1, FocusTarget.ActionKind.DRAW_PATH);
            }
            default -> {
                if (kind == SceneKind.MINIGAME_GRID_TAP) {
                    collectBoardTargets(scene, vw, vh, targets);
                }
            }
        }

        return new SceneSnapshot(
                "game:" + clsName,
                kind,
                vw, vh, scale, 0,
                vw * 0.5f, vh * 0.5f,
                deduplicateTargets(targets),
                null, null, null, null, pauseBtn,
                null, 0f, vh,
                extraX, extraY, cellW, cellH, readyFlag, secondaryTarget, padTargets, selectedPadIndex);
    }

    private static void addGridCells(
            List<FocusTarget> out,
            float left, float top, float cellW, float cellH,
            int minRow, int maxRow, int minCol, int maxCol,
            FocusTarget.ActionKind actionKind) {
        if (cellW < 10f || cellH < 10f || maxRow < minRow || maxCol < minCol) {
            return;
        }
        for (int r = minRow; r <= maxRow; r++) {
            for (int c = minCol; c <= maxCol; c++) {
                out.add(new FocusTarget(
                        "cell_" + r + "_" + c,
                        left + c * cellW, top + r * cellH, cellW, cellH,
                        actionKind, 0, null, -1, 0f, 0f));
            }
        }
    }

    private void collectBoardTargets(Object scene, float vw, float vh, List<FocusTarget> out) {
        Map<Object, Boolean> visited = new IdentityHashMap<>();
        Class<?> c = scene.getClass();
        while (c != null && c != Object.class && !"v54".equals(c.getSimpleName())) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                Object val;
                try {
                    val = f.get(scene);
                } catch (Throwable t) {
                    continue;
                }
                if (val == null || visited.put(val, Boolean.TRUE) != null) {
                    continue;
                }
                extractBoardValue(f.getName(), val, vw, vh, out, 0);
            }
            c = c.getSuperclass();
        }
    }

    private void extractBoardValue(String prefix, Object val, float vw, float vh, List<FocusTarget> out, int depth) {
        if (val == null || depth > 2 || out.size() > 120) {
            return;
        }
        String tn = val.getClass().getSimpleName();
        if ("h04".equals(tn)) {
            FocusTarget ft = extractH04(prefix, val, vw, vh, FocusTarget.ActionKind.TAP, 0);
            if (ft != null && ft.width() >= 30f && ft.height() >= 30f
                    && ft.width() < vw * 0.45f && ft.height() < vh * 0.45f
                    && ft.top() >= 110f) { // Exclude top HUD bar
                out.add(ft);
            }
            return;
        }
        if ("f04".equals(tn)) {
            FocusTarget ft = extractF04(prefix, val, vw, vh, 0);
            if (ft != null) {
                out.add(ft);
            }
            return;
        }
        if (val.getClass().isArray()) {
            int len = Array.getLength(val);
            for (int i = 0; i < Math.min(len, 100); i++) {
                extractBoardValue(prefix + "_" + i, Array.get(val, i), vw, vh, out, depth + 1);
            }
            return;
        }
        if (val instanceof List<?> list) {
            int len = Math.min(list.size(), 100);
            for (int i = 0; i < len; i++) {
                extractBoardValue(prefix + "_" + i, list.get(i), vw, vh, out, depth + 1);
            }
        }
    }

    private SceneSnapshot inspectGenericScene(Object scene, String clsName, float vw, float vh, float scale) {
        List<FocusTarget> targets = new ArrayList<>();
        collectOverlayButtons(scene, vw, vh, targets, 0);
        return new SceneSnapshot(
                "scene:" + clsName,
                SceneKind.UNKNOWN,
                vw, vh, scale, 0,
                vw * 0.5f, vh * 0.5f,
                deduplicateTargets(targets),
                null, null, null, null, null,
                null, 0f, vh,
                vw * 0.5f, vh * 0.5f, 0f, 0f, true, null, List.of(), -1);
    }

    private FocusTarget addTopHud(List<FocusTarget> out, Object scene, float vw, float vh) {
        addH04(out, "hud_coins", scene, "r", vw, vh, FocusTarget.ActionKind.TAP, 3);
        addH04(out, "hud_hunger", scene, "V", vw, vh, FocusTarget.ActionKind.TAP, 3);
        addH04(out, "hud_health", scene, "X", vw, vh, FocusTarget.ActionKind.TAP, 3);
        addH04(out, "hud_fun", scene, "U", vw, vh, FocusTarget.ActionKind.TAP, 3);
        addH04(out, "hud_energy", scene, "W", vw, vh, FocusTarget.ActionKind.TAP, 3);
        return addH04(out, "hud_level", scene, "s", vw, vh, FocusTarget.ActionKind.TAP, 3);
    }

    private FocusTarget addH04(
            List<FocusTarget> out,
            String id,
            Object owner,
            String fieldName,
            float vw,
            float vh,
            FocusTarget.ActionKind kind,
            int priority) {
        FocusTarget ft = extractH04FromField(id, owner, fieldName, vw, vh, kind, priority);
        if (ft != null) {
            out.add(ft);
        }
        return ft;
    }

    private FocusTarget extractH04FromField(
            String id,
            Object owner,
            String fieldName,
            float vw,
            float vh,
            FocusTarget.ActionKind kind,
            int priority) {
        Object h04 = getField(owner, fieldName);
        if (h04 == null || !"h04".equals(h04.getClass().getSimpleName())) {
            return null;
        }
        return extractH04(id, h04, vw, vh, kind, priority);
    }

    private FocusTarget extractH04(
            String id,
            Object h04,
            float vw,
            float vh,
            FocusTarget.ActionKind kind,
            int priority) {
        float x = getFloat(h04, "k", Float.NaN);
        float y = getFloat(h04, "l", Float.NaN);
        float w = getFloat(h04, "e", 0f);
        float h = getFloat(h04, "f", 0f);
        if (Float.isNaN(x) || Float.isNaN(y) || w < 20f || h < 20f) {
            return null;
        }
        if (x + w < 4f || x > vw - 4f || y + h < 4f || y > vh - 4f) {
            return null;
        }
        return new FocusTarget(id, x, y, w, h, kind, priority, null, -1, 0f, 0f);
    }

    private FocusTarget extractF04(String id, Object f04, float vw, float vh, int priority) {
        boolean disabled = getBoolean(f04, "q", false);
        if (disabled) {
            return null;
        }
        Object rectObj = getField(f04, "h");
        if (!(rectObj instanceof RectF r)) {
            return null;
        }
        float w = r.right - r.left;
        float h = r.bottom - r.top;
        if (w < 20f || h < 20f || r.right < 4f || r.left > vw - 4f || r.bottom < 4f || r.top > vh - 4f) {
            return null;
        }
        return new FocusTarget(id, r.left, r.top, w, h, FocusTarget.ActionKind.TAP, priority, null, -1, 0f, 0f);
    }

    private float[] readPouCenter(Object scene, String um2Field, float fallbackX, float fallbackY) {
        Object um2 = getField(scene, um2Field);
        if (um2 == null) {
            um2 = getField(scene, "m");
        }
        if (um2 != null) {
            float x = getFloat(um2, "d", fallbackX);
            float y = getFloat(um2, "e", fallbackY);
            if (!Float.isNaN(x) && !Float.isNaN(y) && x > 10f && y > 10f) {
                return new float[] { x, y };
            }
        }
        return new float[] { fallbackX, fallbackY };
    }

    private static List<FocusTarget> deduplicateTargets(List<FocusTarget> input) {
        List<FocusTarget> out = new ArrayList<>(input.size());
        for (FocusTarget cand : input) {
            boolean candIsPoop = cand.id().startsWith("poop_");
            boolean dup = false;
            if (!candIsPoop) {
                for (FocusTarget existing : out) {
                    if (existing.id().startsWith("poop_")) {
                        continue;
                    }
                    if (Math.abs(cand.centerX() - existing.centerX()) < 18f
                            && Math.abs(cand.centerY() - existing.centerY()) < 18f) {
                        dup = true;
                        break;
                    }
                }
            }
            if (!dup) {
                out.add(cand);
            }
        }
        return out;
    }

    private static boolean isSubclassNamed(Class<?> cls, String simpleName) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            if (simpleName.equals(c.getSimpleName())) {
                return true;
            }
            c = c.getSuperclass();
        }
        return false;
    }

    private static Object getStatic(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static float getStaticFloat(Class<?> cls, String name, float def) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f.getFloat(null);
        } catch (Throwable t) {
            return def;
        }
    }

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static float getFloat(Object obj, String name, float def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getFloat(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static int getInt(Object obj, String name, int def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getInt(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static boolean getBoolean(Object obj, String name, boolean def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getBoolean(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static void setFloat(Object obj, String name, float value) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setFloat(obj, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static void setBoolean(Object obj, String name, boolean value) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setBoolean(obj, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                return c.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
