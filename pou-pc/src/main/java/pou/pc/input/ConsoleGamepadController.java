package pou.pc.input;

import android.app.AlertDialog;
import android.view.MotionEvent;
import pou.pc.core.DialogSwingBridge;
import pou.pc.runtime.PouGameSession;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Full console-style gamepad controller for Pou PC covering:
 * <ul>
 *   <li>Snap-focus UI navigation across rooms, shops, grids, menus, dialogs, and Swing popups.</li>
 *   <li>Contextual one-button room interactions (feed, soap/shower, pet, toss ball, water flowers).</li>
 *   <li>Auto-focus on "Play Again / Continue" immediately after losing a minigame.</li>
 *   <li>Tailored native joystick/button controls for ALL 28 Pou minigames (tilt, direct drag-X,
 *       hold-jump, tap-flap, dual pedals, 2-button hop, multi-touch Beach Volley, directional
 *       swipes, live aim-ray shooters, live slingshot Hoops, fast grid tap, live row/col slide
 *       for Color Match, instant swap for Food Swap, and continuous hold-to-draw path for
 *       Connect / Connect 2 / Word Find).</li>
 * </ul>
 */
public final class ConsoleGamepadController implements GamepadListener, AutoCloseable {

    private static final float STICK_NAV_THRESHOLD = 0.52f;
    private static final float STICK_EDGE_RESET = 0.25f;
    private static final float NAV_INITIAL_REPEAT_SEC = 0.26f;
    private static final float NAV_HOLD_REPEAT_SEC = 0.11f;
    private static final float GRID_INITIAL_REPEAT_SEC = 0.16f;
    private static final float GRID_HOLD_REPEAT_SEC = 0.08f;
    private static final float TILT_SENSITIVITY = 4.5f;
    private static final float TRIGGER_PRESS = 0.25f;
    private static final float TRIGGER_RELEASE = 0.15f;

    private final PouGameSession session;
    private final PouSceneInspector inspector;
    private final BiConsumer<Boolean, Boolean> pedalCallback;
    private final Consumer<String> toastCallback;
    private final ExecutorService gestureExecutor;
    private final AtomicInteger pendingGestures = new AtomicInteger(0);

    private final Object lock = new Object();

    private volatile boolean playStationController = false;
    private volatile boolean controllerModeActive = false;
    private volatile boolean focusVisible = false;
    private volatile boolean activeTouchGrabHighlight = false;
    private volatile PouSceneInspector.SceneSnapshot latestSnapshot = PouSceneInspector.SceneSnapshot.EMPTY;
    private volatile FocusTarget focusedTarget = null;
    private String lastContextKey = "";
    private String focusedTargetId = null;
    private float snapshotRefreshAccumSec = 0f;

    // Directional repeat state (UI & Grid)
    private int heldNavDx = 0;
    private int heldNavDy = 0;
    private float navRepeatTimerSec = 0f;

    // Right-stick quick-slide/swap state
    private int heldRStickDx = 0;
    private int heldRStickDy = 0;
    private float rStickRepeatTimerSec = 0f;

    // Active Swing AlertDialog popup navigation state
    private int activePopupIdentity = 0;
    private int heldPopupDir = 0;
    private float popupRepeatTimerSec = 0f;

    // Merged keyboard + gamepad tilt state
    private float kbTiltX = 0f;
    private float kbTiltY = 0f;
    private float gpTiltX = 0f;
    private float gpTiltY = 0f;
    private float lastTiltX = Float.NaN;
    private float lastTiltY = Float.NaN;

    // Scene-aware keyboard (WASD / Arrows / Space) state for action minigames
    private boolean kbLeft = false;
    private boolean kbRight = false;
    private boolean kbUp = false;
    private boolean kbDown = false;
    private boolean kbSpace = false;
    private int kbLastHorizDir = 0; // SOCD last-input-wins for crisp A<->D reversal
    private boolean kbMinigameActive = false;
    private String kbContextKey = "";
    private float kbSnapshotRefreshAccumSec = 0f;

    // Trigger hysteresis
    private boolean leftTriggerDown = false;
    private boolean rightTriggerDown = false;
    private boolean prevLeftTriggerDown = false;
    private boolean prevRightTriggerDown = false;

    // Pedal & Jump state
    private boolean lastPedalLeft = false;
    private boolean lastPedalRight = false;
    private boolean holdJumpTouchDown = false;

    // Unified single-pointer continuous drag/aim/path state
    private boolean virtualTouchDown = false;
    private float virtualTouchX = 0f;
    private float virtualTouchY = 0f;

    // Food Drop (jz0) drag-X state
    private float dragVirtualX = Float.NaN;

    // Beach Volley (zl) exact AppView 2-slot multi-touch bridge
    private final TwoPointerTouchBridge volleyTouchBridge;
    private int volleyMoveDir = 0; // -1 left, 0 none, +1 right
    private boolean volleyJumpDown = false;

    // Two-Hop & Swipe edge-trigger stick latches
    private boolean stickLeftLatched = false;
    private boolean stickRightLatched = false;
    private boolean stickUpLatched = false;
    private boolean stickDownLatched = false;

    // Live Aim-Ray (om3 / zm2) & Slingshot (pd1) state
    private float aimAngleRad = (float) (-Math.PI * 0.5);
    private float slingDirX = 0.58f; // points up-right toward hoop
    private float slingDirY = -0.80f;
    private float slingPower = 0.65f;
    private float shotCooldownSec = 0f;
    private volatile boolean aimReticleVisible = false;
    private volatile float aimSurfaceX = 640f;
    private volatile float aimSurfaceY = 300f;

    // Garden Cloud manual flight state (Hold R2/RT + Left Stick in Outside Zone 3)
    private boolean gardenCloudHeld = false;
    private float gardenCloudSurfX = 0f;
    private float gardenCloudSurfY = 0f;

    // Grid Slide (oz) & Swap (yz0) & Path (u20/q20/zc4) state
    private boolean gridSlideActive = false;
    private boolean gridSlideByRightStick = false;
    private float slideOriginSurfX = 0f;
    private float slideOriginSurfY = 0f;
    private int slideAxis = 0; // 1 = horizontal, 2 = vertical
    private int slideStepX = 0;
    private int slideStepY = 0;
    private boolean gridSwapConsumedWhileHeld = false;
    private boolean gridPathActive = false;

    public ConsoleGamepadController(
            PouGameSession session,
            BiConsumer<Boolean, Boolean> pedalCallback,
            Consumer<String> toastCallback) {
        this.session = Objects.requireNonNull(session, "session");
        this.inspector = new PouSceneInspector(session);
        this.volleyTouchBridge = new TwoPointerTouchBridge(session::dispatchMotionEvent);
        this.pedalCallback = pedalCallback != null ? pedalCallback : (l, r) -> {};
        this.toastCallback = toastCallback != null ? toastCallback : s -> {};
        this.gestureExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "pou-console-gesture");
            t.setDaemon(true);
            return t;
        });
    }

    public boolean isPlayStationController() {
        return playStationController;
    }

    public boolean isControllerActive() {
        return controllerModeActive;
    }

    public boolean isFocusVisible() {
        return focusVisible && focusedTarget != null && !aimReticleVisible;
    }

    public boolean isActiveTouchGrabHighlight() {
        return activeTouchGrabHighlight;
    }

    public FocusTarget getFocusedTarget() {
        return focusedTarget;
    }

    public float getCurrentVirtualScale() {
        return latestSnapshot.scale();
    }

    public boolean isAimReticleVisible() {
        return aimReticleVisible;
    }

    public float getAimSurfaceX() {
        return aimSurfaceX;
    }

    public float getAimSurfaceY() {
        return aimSurfaceY;
    }

    public boolean isHintInOutsideSky() {
        PouSceneInspector.SceneSnapshot snap = this.latestSnapshot;
        return snap != null
                && (snap.kind() == PouSceneInspector.SceneKind.OUTSIDE
                || snap.kind() == PouSceneInspector.SceneKind.OUTSIDE_GOAL_POOL);
    }

    public String getActiveMinigameHint() {
        if (!controllerModeActive) {
            return null;
        }
        PouSceneInspector.SceneSnapshot snap = this.latestSnapshot;
        if (snap == null) {
            return null;
        }
        if (snap.kind() == PouSceneInspector.SceneKind.OUTSIDE_GOAL_POOL) {
            return ConsoleUiLocale.outsideGoalPoolHint(snap.selectedPadIndex(), playStationController);
        }
        if (snap.kind() == PouSceneInspector.SceneKind.OUTSIDE && snap.roomIndex() == 3) {
            return ConsoleUiLocale.outsideGardenHint(playStationController);
        }
        if (!snap.contextKey().startsWith("game:")) {
            return null;
        }
        String clsName = snap.contextKey().substring("game:".length());
        return ConsoleUiLocale.minigameHint(snap.kind(), clsName, playStationController);
    }

    /** Hides the console selection highlight and releases any synthetic touch whenever the user uses the mouse. */
    public void notifyMouseUsed() {
        controllerModeActive = false;
        focusVisible = false;
        activeTouchGrabHighlight = false;
        aimReticleVisible = false;
        DialogSwingBridge.setGamepadHighlightActive(false);
        synchronized (lock) {
            kbMinigameActive = false;
            releaseActiveMinigameInputsLocked();
        }
    }

    /** Legacy 4-way keyboard tilt entrypoint (delegates to full scene-aware WASD/Arrow/Space handler). */
    public void setKeyboardDirection(boolean left, boolean right, boolean up, boolean down) {
        setKeyboardInputState(left, right, up, down, kbSpace);
    }

    /**
     * Releases all keyboard keys and any active keyboard-driven minigame touches (e.g. on window focus lost).
     */
    public void clearKeyboardInputState() {
        setKeyboardInputState(false, false, false, false, false);
        synchronized (lock) {
            kbLastHorizDir = 0;
            if (kbMinigameActive) {
                kbMinigameActive = false;
                releaseActiveMinigameInputsLocked();
            }
        }
    }

    /**
     * Scene-aware keyboard controller for WASD / Arrow Keys / Space across all Pou minigames:
     * <ul>
     *   <li><b>Beach Volley ({@code zl}):</b> A/← Left, D/→ Right, W/↑/Space Jump (true 2-pointer multi-touch!).</li>
     *   <li><b>Cliff Jump ({@code ow}) &amp; Cloud Pass ({@code gx}):</b> W/↑/Space Jump / Double-Jump / Hold-to-Rise.</li>
     *   <li><b>Cliff Dash ({@code jw}):</b> W/↑ Lane Up, S/↓ Lane Down.</li>
     *   <li><b>Pet Walk ({@code jj2}):</b> W/↑ Cloud, D/→ Tree, S/↓ Anthill.</li>
     *   <li><b>Hill Drive ({@code rc1}):</b> A/←/S/↓ Brake/Reverse, D/→/W/↑/Space Gas.</li>
     *   <li><b>Sky Hop ({@code qj3}) &amp; Water Hop ({@code v74}):</b> A/←/S/↓ Short Hop, D/→/W/↑/Space Long Hop.</li>
     *   <li><b>Jet Pou ({@code ml1}):</b> W/↑/Space Thrust Flap.</li>
     *   <li><b>Food Drop ({@code jz0}):</b> Hold A/← or D/→ Smooth Horizontal Drag.</li>
     *   <li><b>Sky Jump ({@code xj3}), Free Fall ({@code j21}), Tumble ({@code vy3}) &amp; Rooms:</b> Tilt Accelerometer.</li>
     * </ul>
     * Never activates gamepad focus rings so the mouse stays 100% free and responsive.
     */
    public void setKeyboardInputState(boolean left, boolean right, boolean up, boolean down, boolean space) {
        boolean prevLeft;
        boolean prevRight;
        boolean prevUp;
        boolean prevDown;
        boolean prevSpace;
        boolean anyPressedNow = left || right || up || down || space;

        synchronized (lock) {
            prevLeft = this.kbLeft;
            prevRight = this.kbRight;
            prevUp = this.kbUp;
            prevDown = this.kbDown;
            prevSpace = this.kbSpace;

            if (left == prevLeft && right == prevRight && up == prevUp && down == prevDown && space == prevSpace) {
                return;
            }

            if (left && !prevLeft) {
                kbLastHorizDir = -1;
            } else if (right && !prevRight) {
                kbLastHorizDir = 1;
            } else if (!left && !right) {
                kbLastHorizDir = 0;
            }

            this.kbLeft = left;
            this.kbRight = right;
            this.kbUp = up;
            this.kbDown = down;
            this.kbSpace = space;

            // If user starts pressing keyboard while gamepad mode was active, hand control cleanly to keyboard
            if (anyPressedNow && controllerModeActive) {
                controllerModeActive = false;
                focusVisible = false;
                activeTouchGrabHighlight = false;
                aimReticleVisible = false;
                DialogSwingBridge.setGamepadHighlightActive(false);
            }
        }

        PouSceneInspector.SceneSnapshot snap = inspector.inspect();
        this.latestSnapshot = snap;

        synchronized (lock) {
            if (!snap.contextKey().equals(kbContextKey)) {
                kbContextKey = snap.contextKey();
                if (kbMinigameActive) {
                    kbMinigameActive = false;
                    releaseActiveMinigameInputsLocked();
                }
                dragVirtualX = snap.extraX();
            }

            if (isKeyboardTouchMinigame(snap.kind())) {
                // Zero accelerometer tilt so touch-based minigames never receive stray tilt
                kbTiltX = 0f;
                kbTiltY = 0f;
                emitCombinedTiltLocked();

                kbMinigameActive = anyPressedNow || volleyTouchBridge.isAnyActive()
                        || holdJumpTouchDown || lastPedalLeft || lastPedalRight || virtualTouchDown;

                boolean leftRise = left && !prevLeft;
                boolean rightRise = right && !prevRight;
                boolean upRise = up && !prevUp;
                boolean downRise = down && !prevDown;
                boolean spaceRise = space && !prevSpace;

                applyKeyboardTouchMinigameLocked(
                        snap, left, right, up, down, space,
                        leftRise, rightRise, upRise, downRise, spaceRise);
            } else {
                // Release any lingering action-minigame touches when in menus, overlays, or tilt games
                if (kbMinigameActive) {
                    kbMinigameActive = false;
                    releaseActiveMinigameInputsLocked();
                }
                kbTiltX = ((right ? 1f : 0f) - (left ? 1f : 0f)) * TILT_SENSITIVITY;
                kbTiltY = ((down ? 1f : 0f) - (up ? 1f : 0f)) * TILT_SENSITIVITY;
                emitCombinedTiltLocked();
            }
        }
    }

    /**
     * Periodic (~60 Hz) keyboard update called by {@code PouGameWindow} for smooth continuous
     * horizontal drag in Food Drop ({@code jz0}) and automatic cleanup when a minigame ends or pauses.
     */
    public void tickKeyboard(float dtSec) {
        if (controllerModeActive) {
            return;
        }
        boolean anyHeld;
        boolean active;
        synchronized (lock) {
            anyHeld = kbLeft || kbRight || kbUp || kbDown || kbSpace;
            active = kbMinigameActive;
        }
        if (!anyHeld && !active) {
            return;
        }

        float dt = Math.max(0.001f, Math.min(0.1f, dtSec));
        kbSnapshotRefreshAccumSec += dt;
        PouSceneInspector.SceneSnapshot snap = this.latestSnapshot;
        if (snap == null || snap == PouSceneInspector.SceneSnapshot.EMPTY
                || kbSnapshotRefreshAccumSec >= 0.05f
                || snap.kind() == PouSceneInspector.SceneKind.MINIGAME_DRAG_X) {
            kbSnapshotRefreshAccumSec = 0f;
            snap = inspector.inspect();
            this.latestSnapshot = snap;
        }

        synchronized (lock) {
            if (controllerModeActive) {
                return;
            }
            if (!snap.contextKey().equals(kbContextKey)) {
                kbContextKey = snap.contextKey();
                if (kbMinigameActive) {
                    kbMinigameActive = false;
                    releaseActiveMinigameInputsLocked();
                }
                dragVirtualX = snap.extraX();
                if (!isKeyboardTouchMinigame(snap.kind())) {
                    kbTiltX = ((kbRight ? 1f : 0f) - (kbLeft ? 1f : 0f)) * TILT_SENSITIVITY;
                    kbTiltY = ((kbDown ? 1f : 0f) - (kbUp ? 1f : 0f)) * TILT_SENSITIVITY;
                    emitCombinedTiltLocked();
                }
                return;
            }

            if (snap.kind() == PouSceneInspector.SceneKind.MINIGAME_DRAG_X) {
                int horiz = resolveKeyboardHorizontalDirLocked();
                if (horiz != 0) {
                    float vw = Math.max(200f, snap.virtualWidth());
                    float scale = snap.scale();
                    if (Float.isNaN(dragVirtualX) || dragVirtualX < 0f || dragVirtualX > vw) {
                        dragVirtualX = snap.extraX();
                    }
                    dragVirtualX = GamepadMath.clamp(dragVirtualX + horiz * vw * 1.15f * dt, 36f, vw - 36f);
                    float sx = dragVirtualX * scale;
                    float sy = Math.max(snap.virtualHeight() * 0.6f, snap.extraY()) * scale;
                    updateContinuousSingleTouchLocked(true, sx, sy);
                    kbMinigameActive = true;
                } else if (virtualTouchDown) {
                    updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
                    kbMinigameActive = false;
                }
            }
        }
    }

    private static boolean isKeyboardTouchMinigame(PouSceneInspector.SceneKind kind) {
        return switch (kind) {
            case MINIGAME_VOLLEY,
                 MINIGAME_HOLD_JUMP,
                 MINIGAME_SWIPE_LANES,
                 MINIGAME_SWIPE_3WAY,
                 MINIGAME_PEDAL,
                 MINIGAME_TWO_HOP,
                 MINIGAME_TAP_FLAP,
                 MINIGAME_DRAG_X -> true;
            default -> false;
        };
    }

    private int resolveKeyboardHorizontalDirLocked() {
        if (kbLeft && kbRight) {
            return kbLastHorizDir;
        }
        if (kbLeft) {
            return -1;
        }
        if (kbRight) {
            return 1;
        }
        return 0;
    }

    private void applyKeyboardTouchMinigameLocked(
            PouSceneInspector.SceneSnapshot snap,
            boolean left, boolean right, boolean up, boolean down, boolean space,
            boolean leftRise, boolean rightRise, boolean upRise, boolean downRise, boolean spaceRise) {
        float sw = Math.max(120, session.getSurfaceWidth());
        float sh = Math.max(120, session.getSurfaceHeight());

        switch (snap.kind()) {
            case MINIGAME_VOLLEY -> {
                int move = resolveKeyboardHorizontalDirLocked();
                boolean jump = up || space;
                updateVolleyMultiTouchLocked(move, jump);
                kbMinigameActive = (move != 0 || jump || volleyTouchBridge.isAnyActive());
            }
            case MINIGAME_HOLD_JUMP -> {
                // Cliff Jump (ow) & Cloud Pass (gx): press W / Up / Space to jump/rise, release for double-jump/fall
                boolean hold = up || space;
                float cx = sw * 0.5f;
                float cy = sh * 0.62f;
                if (hold && !holdJumpTouchDown) {
                    holdJumpTouchDown = true;
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, cx, cy));
                } else if (!hold && holdJumpTouchDown) {
                    holdJumpTouchDown = false;
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, cx, cy));
                }
                kbMinigameActive = holdJumpTouchDown;
            }
            case MINIGAME_SWIPE_LANES -> {
                // Cliff Dash (jw): W / Up = switch lane up, S / Down = switch lane down
                float cx = sw * 0.5f;
                float cy = sh * 0.55f;
                float dist = Math.max(180f, 240f * snap.scale());
                if (upRise) {
                    runCrispSwipe(cx, cy + dist * 0.4f, cx, cy - dist * 0.6f);
                } else if (downRise) {
                    runCrispSwipe(cx, cy - dist * 0.4f, cx, cy + dist * 0.6f);
                }
            }
            case MINIGAME_SWIPE_3WAY -> {
                // Pet Walk (jj2): W/Up = Cloud, D/Right = Tree, S/Down = Anthill
                float cx = sw * 0.5f;
                float cy = sh * 0.55f;
                float dist = Math.max(180f, 240f * snap.scale());
                if (upRise) {
                    runCrispSwipe(cx, cy + dist * 0.4f, cx, cy - dist * 0.6f);
                } else if (rightRise) {
                    runCrispSwipe(cx - dist * 0.4f, cy, cx + dist * 0.6f, cy);
                } else if (downRise) {
                    runCrispSwipe(cx, cy - dist * 0.4f, cx, cy + dist * 0.6f);
                }
            }
            case MINIGAME_PEDAL -> {
                // Hill Drive (rc1): A/Left/S/Down = Brake/Reverse, D/Right/W/Up/Space = Gas
                boolean pedalLeft = left || down;
                boolean pedalRight = right || up || space;
                if (pedalLeft != lastPedalLeft || pedalRight != lastPedalRight) {
                    lastPedalLeft = pedalLeft;
                    lastPedalRight = pedalRight;
                    pedalCallback.accept(pedalLeft, pedalRight);
                }
                kbMinigameActive = pedalLeft || pedalRight;
            }
            case MINIGAME_TWO_HOP -> {
                // Sky Hop (qj3) & Water Hop (v74): A/Left/S/Down = 1-step Left, D/Right/W/Up/Space = 2-step Right
                if (leftRise || downRise) {
                    tapSurfaceFast(sw * 0.25f, sh * 0.65f, 55L);
                } else if (rightRise || upRise || spaceRise) {
                    tapSurfaceFast(sw * 0.75f, sh * 0.65f, 55L);
                }
            }
            case MINIGAME_TAP_FLAP -> {
                // Jet Pou (ml1): W / Up / Space triggers a crisp jetpack burst on each key press
                if (upRise || spaceRise) {
                    tapSurfaceFast(sw * 0.5f, sh * 0.62f, 38L);
                }
            }
            case MINIGAME_DRAG_X -> {
                // Food Drop (jz0): start immediate drag on A/D press and release touch on release so mouse stays free
                int horiz = resolveKeyboardHorizontalDirLocked();
                if (horiz != 0) {
                    float vw = Math.max(200f, snap.virtualWidth());
                    float scale = snap.scale();
                    if (Float.isNaN(dragVirtualX) || dragVirtualX < 0f || dragVirtualX > vw) {
                        dragVirtualX = snap.extraX();
                    }
                    float sx = dragVirtualX * scale;
                    float sy = Math.max(snap.virtualHeight() * 0.6f, snap.extraY()) * scale;
                    updateContinuousSingleTouchLocked(true, sx, sy);
                    kbMinigameActive = true;
                } else if (virtualTouchDown) {
                    updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
                    kbMinigameActive = false;
                }
            }
            default -> {
            }
        }
    }

    @Override
    public void onControllerConnected(String deviceName, String backend) {
        String lower = deviceName != null ? deviceName.toLowerCase(Locale.ROOT) : "";
        playStationController = lower.contains("wireless controller")
                || lower.contains("dualshock")
                || lower.contains("dualsense")
                || lower.contains("sony")
                || lower.contains("playstation");
        refreshSceneAndFocus(true);
        controllerModeActive = true;
        focusVisible = true;
    }

    @Override
    public void onControllerDisconnected(String deviceName) {
        synchronized (lock) {
            gpTiltX = 0f;
            gpTiltY = 0f;
            emitCombinedTiltLocked();
            releaseActiveMinigameInputsLocked();
        }
        controllerModeActive = false;
        focusVisible = false;
        activeTouchGrabHighlight = false;
        aimReticleVisible = false;
    }

    @Override
    public void onStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
        if (curr == null || !curr.connected()) {
            return;
        }
        if (prev == null) {
            prev = GamepadState.DISCONNECTED;
        }
        float dt = Math.max(0.001f, Math.min(0.1f, dtSec));

        // Update trigger hysteresis + rising-edge tracking
        prevLeftTriggerDown = leftTriggerDown;
        prevRightTriggerDown = rightTriggerDown;
        leftTriggerDown = leftTriggerDown
                ? curr.leftTrigger() >= TRIGGER_RELEASE
                : curr.leftTrigger() >= TRIGGER_PRESS;
        rightTriggerDown = rightTriggerDown
                ? curr.rightTrigger() >= TRIGGER_RELEASE
                : curr.rightTrigger() >= TRIGGER_PRESS;

        boolean anyInput = hasAnyInput(curr);
        if (anyInput) {
            controllerModeActive = true;
        }
        // When user is actively playing with mouse/keyboard, stay completely passive so idle
        // gamepad never hijacks touch-hold minigames (Star Popper, Pou Popper, Hoops, Food Drop)!
        if (!controllerModeActive) {
            return;
        }

        // If an Android AlertDialog / message popup is open, route gamepad straight to it!
        AlertDialog activePopup = DialogSwingBridge.getTopActiveDialog();
        if (activePopup != null) {
            handleAlertDialogPopup(prev, curr, activePopup, dt);
            return;
        }
        activePopupIdentity = 0;
        heldPopupDir = 0;
        popupRepeatTimerSec = 0f;

        String prevCtx = this.lastContextKey;
        snapshotRefreshAccumSec += dt;
        if (snapshotRefreshAccumSec >= 0.05f || anyInput) {
            snapshotRefreshAccumSec = 0f;
            refreshSceneAndFocus(false);
        }

        PouSceneInspector.SceneSnapshot snap = this.latestSnapshot;
        if (!snap.contextKey().equals(prevCtx)) {
            onContextChanged(snap);
        }

        switch (snap.kind()) {
            case OUTSIDE_GOAL_POOL -> handleOutsideGoalPool(prev, curr, snap, dt);
            case MINIGAME_TILT -> handleTiltMinigame(prev, curr, snap);
            case MINIGAME_DRAG_X -> handleDragXMinigame(prev, curr, snap, dt);
            case MINIGAME_HOLD_JUMP -> handleHoldJumpMinigame(prev, curr, snap);
            case MINIGAME_TAP_FLAP -> handleTapFlapMinigame(prev, curr, snap);
            case MINIGAME_PEDAL -> handlePedalMinigame(prev, curr, snap);
            case MINIGAME_TWO_HOP -> handleTwoHopMinigame(prev, curr, snap);
            case MINIGAME_VOLLEY -> handleVolleyMinigame(prev, curr, snap);
            case MINIGAME_SWIPE_LANES -> handleSwipeLanesMinigame(prev, curr, snap);
            case MINIGAME_SWIPE_3WAY -> handleSwipe3WayMinigame(prev, curr, snap);
            case MINIGAME_AIM_RAY -> handleAimRayMinigame(prev, curr, snap, dt);
            case MINIGAME_SLINGSHOT -> handleSlingshotMinigame(prev, curr, snap, dt);
            case MINIGAME_GRID_TAP -> handleGridTapMinigame(prev, curr, snap, dt, anyInput);
            case MINIGAME_GRID_SLIDE -> handleGridSlideMinigame(prev, curr, snap, dt, anyInput);
            case MINIGAME_GRID_SWAP -> handleGridSwapMinigame(prev, curr, snap, dt, anyInput);
            case MINIGAME_GRID_PATH -> handleGridPathMinigame(prev, curr, snap, dt, anyInput);
            default -> handleFocusNavigation(prev, curr, snap, dt, anyInput);
        }
    }

    private void onContextChanged(PouSceneInspector.SceneSnapshot snap) {
        synchronized (lock) {
            releaseActiveMinigameInputsLocked();
        }
        dragVirtualX = snap.extraX();
        aimAngleRad = (float) (-Math.PI * 0.5);
        aimSurfaceX = session.getSurfaceWidth() * 0.50f;
        aimSurfaceY = session.getSurfaceHeight() * 0.44f;
        slingDirX = 0.58f;
        slingDirY = -0.80f;
        slingPower = 0.65f;
        shotCooldownSec = 0f;
        stickLeftLatched = false;
        stickRightLatched = false;
        stickUpLatched = false;
        stickDownLatched = false;
        heldNavDx = 0;
        heldNavDy = 0;
        heldRStickDx = 0;
        heldRStickDy = 0;
        activeTouchGrabHighlight = false;
    }

    // -------------------------------------------------------------------------
    // 1. UI / Rooms / Overlays / Scrollable Menus
    // -------------------------------------------------------------------------

    private void handleFocusNavigation(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt,
            boolean anyInput) {
        // In Outside Garden (l0 == 3), holding R2/RT grabs Cloud d1 directly so Left Stick flies it freely!
        if (snap.kind() == PouSceneInspector.SceneKind.OUTSIDE && snap.roomIndex() == 3
                && snap.secondaryTarget() != null) {
            if (rightTriggerDown) {
                handleGardenCloudManualFlight(curr, snap, dt);
                return;
            } else if (gardenCloudHeld) {
                synchronized (lock) {
                    updateContinuousSingleTouchLocked(false, gardenCloudSurfX, gardenCloudSurfY);
                    gardenCloudHeld = false;
                }
            }
        }

        synchronized (lock) {
            gpTiltX = 0f;
            gpTiltY = 0f;
            emitCombinedTiltLocked();
            releaseActiveMinigameInputsLocked();
        }
        aimReticleVisible = false;
        activeTouchGrabHighlight = false;

        if (anyInput || controllerModeActive) {
            focusVisible = true;
        }

        int[] dir = readDiscreteDirection(curr);
        stepDirectionalRepeat(snap, dir[0], dir[1], dt, NAV_INITIAL_REPEAT_SEC, NAV_HOLD_REPEAT_SEC);

        // Right Stick vertical scrolling on scrollable menus (of2)
        if (snap.kind() == PouSceneInspector.SceneKind.OVERLAY_SCROLL && Math.abs(curr.rightY()) > 0.25f) {
            scrollOverlayManually(snap, -curr.rightY() * 900f * dt);
        }

        // Button A / Cross (South) -> Activate focused item (or dismiss buttonless modal popups)
        if (curr.btnSouth() && !prev.btnSouth()) {
            FocusTarget target = this.focusedTarget;
            if (target != null) {
                activateTarget(snap, target);
            } else if (snap.kind() == PouSceneInspector.SceneKind.OVERLAY_DIALOG) {
                session.dispatchBackKey();
            }
        }

        // Button B / Circle (East) -> Android Back
        if (curr.btnEast() && !prev.btnEast()) {
            session.dispatchBackKey();
        }

        // Room & Outside fast shortcuts: LB/RB switch rooms, X/Y cycle food/potions
        if (snap.kind() == PouSceneInspector.SceneKind.MAIN_ROOM || snap.kind() == PouSceneInspector.SceneKind.OUTSIDE) {
            if (curr.btnLB() && !prev.btnLB() && snap.roomPrevTarget() != null) {
                tapVirtual(snap.roomPrevTarget().centerX(), snap.roomPrevTarget().centerY(), snap.scale());
            }
            if (curr.btnRB() && !prev.btnRB() && snap.roomNextTarget() != null) {
                tapVirtual(snap.roomNextTarget().centerX(), snap.roomNextTarget().centerY(), snap.scale());
            }
            if (curr.btnWest() && !prev.btnWest() && snap.trayPrevTarget() != null) {
                tapVirtual(snap.trayPrevTarget().centerX(), snap.trayPrevTarget().centerY(), snap.scale());
            }
            if (curr.btnNorth() && !prev.btnNorth() && snap.trayNextTarget() != null) {
                tapVirtual(snap.trayNextTarget().centerX(), snap.trayNextTarget().centerY(), snap.scale());
            }
        }

        if (curr.btnStart() && !prev.btnStart()) {
            if (snap.pauseOrInfoTarget() != null) {
                tapVirtual(snap.pauseOrInfoTarget().centerX(), snap.pauseOrInfoTarget().centerY(), snap.scale());
            } else {
                session.dispatchMenuKey();
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. Swing AlertDialog Popups
    // -------------------------------------------------------------------------

    private void handleAlertDialogPopup(GamepadState prev, GamepadState curr, AlertDialog dialog, float dt) {
        synchronized (lock) {
            gpTiltX = 0f;
            gpTiltY = 0f;
            emitCombinedTiltLocked();
            releaseActiveMinigameInputsLocked();
        }
        focusVisible = false;
        activeTouchGrabHighlight = false;
        aimReticleVisible = false;

        int popupId = System.identityHashCode(dialog);
        if (popupId != activePopupIdentity) {
            activePopupIdentity = popupId;
            heldPopupDir = 0;
            popupRepeatTimerSec = 0f;
            DialogSwingBridge.ensureGamepadSelection(dialog);
        }

        int dir = 0;
        if (curr.dpadLeft() || curr.dpadUp()
                || curr.leftX() < -STICK_NAV_THRESHOLD || curr.leftY() < -STICK_NAV_THRESHOLD) {
            dir = -1;
        } else if (curr.dpadRight() || curr.dpadDown()
                || curr.leftX() > STICK_NAV_THRESHOLD || curr.leftY() > STICK_NAV_THRESHOLD) {
            dir = 1;
        }

        if (dir == 0) {
            heldPopupDir = 0;
            popupRepeatTimerSec = 0f;
        } else if (dir != heldPopupDir) {
            heldPopupDir = dir;
            popupRepeatTimerSec = NAV_INITIAL_REPEAT_SEC;
            DialogSwingBridge.moveGamepadSelection(dialog, dir);
        } else {
            popupRepeatTimerSec -= dt;
            if (popupRepeatTimerSec <= 0f) {
                popupRepeatTimerSec = NAV_HOLD_REPEAT_SEC;
                DialogSwingBridge.moveGamepadSelection(dialog, dir);
            }
        }

        if (curr.btnSouth() && !prev.btnSouth()) {
            DialogSwingBridge.confirmGamepadSelection(dialog);
        } else if (curr.btnEast() && !prev.btnEast()) {
            DialogSwingBridge.cancelOrDismissFromGamepad(dialog);
        }
    }

    // -------------------------------------------------------------------------
    // 3. Action / Motion / Swipe / Shooter Minigames
    // -------------------------------------------------------------------------

    /** Outside Playground Goal (Futebol, s0==1) & Pool (Piscina, s0==2): live Aim Reticle + instant Flick Shot! */
    private void handleOutsideGoalPool(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt) {
        focusVisible = false;
        activeTouchGrabHighlight = false;
        aimReticleVisible = true;

        int sw = Math.max(120, session.getSurfaceWidth());
        int sh = Math.max(120, session.getSurfaceHeight());
        float speed = Math.max(sw, sh) * 0.78f;

        float ax = Math.abs(curr.rightX()) > Math.abs(curr.leftX()) ? curr.rightX() : curr.leftX();
        float ay = Math.abs(curr.rightY()) > Math.abs(curr.leftY()) ? curr.rightY() : curr.leftY();
        if (curr.dpadLeft()) ax = -1f;
        else if (curr.dpadRight()) ax = 1f;
        if (curr.dpadUp()) ay = -1f;
        else if (curr.dpadDown()) ay = 1f;

        aimSurfaceX = GamepadMath.clamp(aimSurfaceX + ax * speed * dt, sw * 0.10f, sw * 0.90f);
        aimSurfaceY = GamepadMath.clamp(aimSurfaceY + ay * speed * dt, sh * 0.16f, sh * 0.66f);

        boolean kick = (curr.btnSouth() && !prev.btnSouth())
                || (rightTriggerDown && !prevRightTriggerDown);
        if (kick && snap.readyFlag()) {
            float scale = snap.scale();
            float ballX = snap.extraX() * scale;
            float ballY = snap.extraY() * scale;
            float dx = aimSurfaceX - ballX;
            float dy = Math.min(-40f * scale, aimSurfaceY - ballY);
            float dist = (float) Math.hypot(dx, dy);
            float ux = dx / Math.max(1f, dist);
            float uy = Math.min(-0.28f, dy / Math.max(1f, dist));
            // Single crisp move step > AppView.i0 (11.25*scale) so ig2.v() launches immediately at exact angle & power!
            float kickStep = Math.max(55f * scale, Math.min(130f * scale, dist * 0.30f));
            final float startX = ballX;
            final float startY = ballY;
            final float endX = ballX + ux * kickStep;
            final float endY = ballY + uy * kickStep;
            gestureExecutor.execute(() -> {
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, startX, startY));
                sleepQuietly(18L);
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_MOVE, endX, endY));
                sleepQuietly(36L);
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, endX, endY));
            });
        }

        // Zone & Sub-mode switching (L1/R1 = Prev/Next Zone, X/Y = Goal <-> Pool, Start = Help, B = House)
        if (curr.btnLB() && !prev.btnLB() && snap.roomPrevTarget() != null) {
            tapVirtual(snap.roomPrevTarget().centerX(), snap.roomPrevTarget().centerY(), snap.scale());
        } else if (curr.btnRB() && !prev.btnRB() && snap.roomNextTarget() != null) {
            tapVirtual(snap.roomNextTarget().centerX(), snap.roomNextTarget().centerY(), snap.scale());
        } else if (curr.btnWest() && !prev.btnWest() && snap.trayPrevTarget() != null) {
            tapVirtual(snap.trayPrevTarget().centerX(), snap.trayPrevTarget().centerY(), snap.scale());
        } else if (curr.btnNorth() && !prev.btnNorth() && snap.trayNextTarget() != null) {
            tapVirtual(snap.trayNextTarget().centerX(), snap.trayNextTarget().centerY(), snap.scale());
        } else if (curr.btnStart() && !prev.btnStart() && snap.pauseOrInfoTarget() != null) {
            tapVirtual(snap.pauseOrInfoTarget().centerX(), snap.pauseOrInfoTarget().centerY(), snap.scale());
        } else if (curr.btnEast() && !prev.btnEast()) {
            session.dispatchBackKey();
        }
    }

    /** Outside Garden (l0 == 3): Hold R2/RT to grab Cloud (d1) and fly it freely over flowers & Pou! */
    private void handleGardenCloudManualFlight(GamepadState curr, PouSceneInspector.SceneSnapshot snap, float dt) {
        focusVisible = false;
        aimReticleVisible = false;
        float scale = snap.scale();
        int sw = Math.max(120, session.getSurfaceWidth());
        int sh = Math.max(120, session.getSurfaceHeight());
        float rainMaxY = Math.max(sh * 0.25f, Math.min(sh * 0.56f, snap.extraY() * scale - 16f));

        if (!gardenCloudHeld) {
            FocusTarget cloud = snap.secondaryTarget();
            float startX = cloud.centerX() * scale;
            float startY = cloud.centerY() * scale;
            gardenCloudSurfX = sw * 0.30f;
            gardenCloudSurfY = rainMaxY * 0.78f;
            synchronized (lock) {
                gardenCloudHeld = true;
                updateContinuousSingleTouchLocked(true, startX, startY);
                updateContinuousSingleTouchLocked(true, gardenCloudSurfX, gardenCloudSurfY);
            }
            return;
        }

        float vx = curr.leftX();
        float vy = curr.leftY();
        if (curr.dpadLeft()) vx = -1f;
        else if (curr.dpadRight()) vx = 1f;
        if (curr.dpadUp()) vy = -1f;
        else if (curr.dpadDown()) vy = 1f;

        float speed = Math.max(sw, sh) * 0.72f;
        gardenCloudSurfX = GamepadMath.clamp(gardenCloudSurfX + vx * speed * dt, sw * 0.05f, sw * 0.95f);
        gardenCloudSurfY = GamepadMath.clamp(gardenCloudSurfY + vy * speed * dt, sh * 0.14f, rainMaxY);
        synchronized (lock) {
            updateContinuousSingleTouchLocked(true, gardenCloudSurfX, gardenCloudSurfY);
        }
    }

    /** Free Fall (j21), Tumble (vy3), Sky Jump (xj3) */
    private void handleTiltMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;
        float tx = curr.leftX();
        float ty = curr.leftY();
        if (curr.dpadLeft()) tx = -1f;
        else if (curr.dpadRight()) tx = 1f;
        if (curr.dpadUp()) ty = -1f;
        else if (curr.dpadDown()) ty = 1f;

        synchronized (lock) {
            gpTiltX = tx * TILT_SENSITIVITY;
            gpTiltY = ty * TILT_SENSITIVITY;
            emitCombinedTiltLocked();
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Food Drop (jz0): direct horizontal finger drag at y = c1 */
    private void handleDragXMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap, float dt) {
        focusVisible = false;
        aimReticleVisible = false;

        float vw = Math.max(200f, snap.virtualWidth());
        float scale = snap.scale();
        if (Float.isNaN(dragVirtualX) || dragVirtualX < 0f || dragVirtualX > vw) {
            dragVirtualX = snap.extraX();
        }

        float vx = curr.leftX();
        if (curr.dpadLeft()) vx = -1f;
        else if (curr.dpadRight()) vx = 1f;

        float boost = (curr.btnLB() || curr.btnRB() || rightTriggerDown || leftTriggerDown) ? 1.65f : 1.0f;
        if (Math.abs(vx) > 0.08f) {
            dragVirtualX = GamepadMath.clamp(dragVirtualX + vx * vw * 1.15f * boost * dt, 36f, vw - 36f);
        }

        float sx = dragVirtualX * scale;
        float sy = Math.max(snap.virtualHeight() * 0.6f, snap.extraY()) * scale;
        synchronized (lock) {
            updateContinuousSingleTouchLocked(true, sx, sy);
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Cloud Pass (gx) & Cliff Jump (ow): hold to rise / higher jump, release to fall */
    private void handleHoldJumpMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;
        boolean hold = curr.btnSouth() || rightTriggerDown || curr.btnRB() || curr.dpadUp() || curr.leftY() < -0.55f;
        float cx = session.getSurfaceWidth() * 0.5f;
        float cy = session.getSurfaceHeight() * 0.62f;

        synchronized (lock) {
            if (hold && !holdJumpTouchDown) {
                holdJumpTouchDown = true;
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, cx, cy));
            } else if (!hold && holdJumpTouchDown) {
                holdJumpTouchDown = false;
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, cx, cy));
            }
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Jet Pou (ml1): each press triggers a jetpack thrust burst */
    private void handleTapFlapMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;
        boolean fire = (curr.btnSouth() && !prev.btnSouth())
                || (rightTriggerDown && !prevRightTriggerDown)
                || (curr.btnRB() && !prev.btnRB())
                || (curr.dpadUp() && !prev.dpadUp());
        if (fire) {
            tapSurfaceFast(session.getSurfaceWidth() * 0.5f, session.getSurfaceHeight() * 0.62f, 38L);
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Hill Drive (rc1): Left = Brake/Reverse, Right = Gas */
    private void handlePedalMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;
        boolean left = leftTriggerDown || curr.btnLB() || curr.btnWest() || curr.dpadLeft() || curr.leftX() < -0.40f;
        boolean right = rightTriggerDown || curr.btnRB() || curr.btnSouth() || curr.dpadRight() || curr.leftX() > 0.40f;

        synchronized (lock) {
            gpTiltX = 0f;
            gpTiltY = 0f;
            emitCombinedTiltLocked();
            if (left != lastPedalLeft || right != lastPedalRight) {
                lastPedalLeft = left;
                lastPedalRight = right;
                pedalCallback.accept(left, right);
            }
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Sky Hop (qj3) & Water Hop (v74): Left-half hop vs Right-half hop */
    private void handleTwoHopMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;

        boolean stickLeftEdge = updateLatch(curr.leftX() < -STICK_NAV_THRESHOLD, curr.leftX() > -STICK_EDGE_RESET, true);
        boolean stickRightEdge = updateLatchRight(curr.leftX() > STICK_NAV_THRESHOLD, curr.leftX() < STICK_EDGE_RESET);

        boolean hopLeft = (curr.dpadLeft() && !prev.dpadLeft())
                || (curr.btnLB() && !prev.btnLB())
                || (leftTriggerDown && !prevLeftTriggerDown)
                || (curr.btnWest() && !prev.btnWest())
                || stickLeftEdge;

        boolean hopRight = (curr.dpadRight() && !prev.dpadRight())
                || (curr.btnRB() && !prev.btnRB())
                || (rightTriggerDown && !prevRightTriggerDown)
                || (curr.btnSouth() && !prev.btnSouth())
                || (curr.btnEast() && !prev.btnEast())
                || stickRightEdge;

        float sw = session.getSurfaceWidth();
        float sh = session.getSurfaceHeight();
        if (hopLeft) {
            tapSurfaceFast(sw * 0.25f, sh * 0.65f, 55L);
        } else if (hopRight) {
            tapSurfaceFast(sw * 0.75f, sh * 0.65f, 55L);
        }
        handleMinigamePauseAndBack(prev, curr, snap, false);
    }

    /** Beach Volley (zl): true 2-pointer multi-touch (Move Left/Right + simultaneous Jump!) */
    private void handleVolleyMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;

        int move = 0;
        if (curr.dpadLeft() || curr.leftX() < -0.35f) move = -1;
        else if (curr.dpadRight() || curr.leftX() > 0.35f) move = 1;
        boolean jump = curr.btnSouth() || curr.btnRB() || rightTriggerDown || curr.dpadUp() || curr.leftY() < -0.55f;

        synchronized (lock) {
            updateVolleyMultiTouchLocked(move, jump);
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Cliff Dash (jw): Up/Down swipes (> 50*f virtual px) to change 3 lanes */
    private void handleSwipeLanesMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;

        boolean stickUpEdge = updateLatchUp(curr.leftY() < -STICK_NAV_THRESHOLD, curr.leftY() > -STICK_EDGE_RESET);
        boolean stickDownEdge = updateLatchDown(curr.leftY() > STICK_NAV_THRESHOLD, curr.leftY() < STICK_EDGE_RESET);

        boolean up = (curr.dpadUp() && !prev.dpadUp())
                || (curr.btnLB() && !prev.btnLB())
                || (curr.btnNorth() && !prev.btnNorth())
                || stickUpEdge;
        boolean down = (curr.dpadDown() && !prev.dpadDown())
                || (curr.btnRB() && !prev.btnRB())
                || (curr.btnSouth() && !prev.btnSouth())
                || stickDownEdge;

        float cx = session.getSurfaceWidth() * 0.5f;
        float cy = session.getSurfaceHeight() * 0.55f;
        float dist = Math.max(180f, 240f * snap.scale());
        if (up) {
            runCrispSwipe(cx, cy + dist * 0.4f, cx, cy - dist * 0.6f);
        } else if (down) {
            runCrispSwipe(cx, cy - dist * 0.4f, cx, cy + dist * 0.6f);
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Pet Walk (jj2): 3-way swipe (Up = Cloud, Right = Tree, Down = Anthill) */
    private void handleSwipe3WayMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap) {
        focusVisible = false;
        aimReticleVisible = false;

        boolean domY = Math.abs(curr.leftY()) >= Math.abs(curr.leftX());
        boolean stickUpEdge = updateLatchUp(domY && curr.leftY() < -STICK_NAV_THRESHOLD, curr.leftY() > -STICK_EDGE_RESET);
        boolean stickDownEdge = updateLatchDown(domY && curr.leftY() > STICK_NAV_THRESHOLD, curr.leftY() < STICK_EDGE_RESET);
        boolean stickRightEdge = updateLatchRight(!domY && curr.leftX() > STICK_NAV_THRESHOLD, curr.leftX() < STICK_EDGE_RESET);

        boolean up = (curr.dpadUp() && !prev.dpadUp()) || (curr.btnNorth() && !prev.btnNorth())
                || (curr.btnSouth() && !prev.btnSouth()) || stickUpEdge;
        boolean right = (curr.dpadRight() && !prev.dpadRight()) || (curr.btnWest() && !prev.btnWest())
                || (curr.btnRB() && !prev.btnRB()) || stickRightEdge;
        boolean down = (curr.dpadDown() && !prev.dpadDown()) || (curr.btnEast() && !prev.btnEast())
                || stickDownEdge;

        float cx = session.getSurfaceWidth() * 0.5f;
        float cy = session.getSurfaceHeight() * 0.55f;
        float dist = Math.max(180f, 240f * snap.scale());
        if (up) {
            runCrispSwipe(cx, cy + dist * 0.4f, cx, cy - dist * 0.6f);
        } else if (right) {
            runCrispSwipe(cx - dist * 0.4f, cy, cx + dist * 0.6f, cy);
        } else if (down) {
            runCrispSwipe(cx, cy - dist * 0.4f, cx, cy + dist * 0.6f);
        }
        handleMinigamePauseAndBack(prev, curr, snap, false);
    }

    /** Star Popper (om3) & Pou Popper (zm2): live touch-hold aim ray + fire on A / RT */
    private void handleAimRayMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap, float dt) {
        focusVisible = false;
        aimReticleVisible = false; // Pou draws its own real live dotted bounce ray while touch is held!

        if (shotCooldownSec > 0f) {
            shotCooldownSec = Math.max(0f, shotCooldownSec - dt);
        }

        // Rotate aim angle smoothly with Stick X or D-Pad Left/Right, or aim directly when stick pushed upward
        float sx = Math.abs(curr.rightX()) > Math.abs(curr.leftX()) ? curr.rightX() : curr.leftX();
        float sy = Math.abs(curr.rightY()) > Math.abs(curr.leftY()) ? curr.rightY() : curr.leftY();
        if (curr.dpadLeft()) sx = -0.85f;
        else if (curr.dpadRight()) sx = 0.85f;

        if (sy < -0.45f && Math.hypot(sx, sy) > 0.55f) {
            float targetAngle = (float) Math.atan2(sy, sx);
            aimAngleRad = GamepadMath.clamp(targetAngle, (float) (-Math.PI + 0.14), -0.14f);
        } else if (Math.abs(sx) > 0.12f) {
            aimAngleRad = GamepadMath.clamp(aimAngleRad + sx * 1.95f * dt, (float) (-Math.PI + 0.14), -0.14f);
        }

        float scale = snap.scale();
        float originX = snap.extraX();
        float originY = snap.extraY();
        float rayDist = 360f;
        float aimSurfX = GamepadMath.clamp((originX + (float) Math.cos(aimAngleRad) * rayDist) * scale,
                12f, Math.max(24f, session.getSurfaceWidth() - 12f));
        // Keep aimSurfY strictly inside om3/zm2 active aiming band [r1..s1] even near horizontal angles!
        float maxAimY = Math.max(95f * scale + 20f, (originY - 36f) * scale);
        float aimSurfY = GamepadMath.clamp((originY + (float) Math.sin(aimAngleRad) * rayDist) * scale,
                Math.max(12f, 95f * scale), maxAimY);

        boolean fire = (curr.btnSouth() && !prev.btnSouth())
                || (rightTriggerDown && !prevRightTriggerDown)
                || (curr.btnRB() && !prev.btnRB());

        synchronized (lock) {
            if (fire && snap.readyFlag() && shotCooldownSec <= 0f) {
                if (virtualTouchDown) {
                    updateContinuousSingleTouchLocked(true, aimSurfX, aimSurfY);
                    updateContinuousSingleTouchLocked(false, aimSurfX, aimSurfY);
                } else {
                    tapSurfaceFast(aimSurfX, aimSurfY, 35L);
                }
                shotCooldownSec = 0.20f;
            } else if (snap.readyFlag() && shotCooldownSec <= 0f) {
                // Keep touch gently held on aimed point so Pou shows its real live bounce guide line!
                updateContinuousSingleTouchLocked(true, aimSurfX, aimSurfY);
            } else if (!snap.readyFlag() && virtualTouchDown) {
                updateContinuousSingleTouchLocked(false, aimSurfX, aimSurfY);
            }
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Hoops (pd1): live slingshot pull-back relative to randomized ball origin (t1, u1) */
    private void handleSlingshotMinigame(GamepadState prev, GamepadState curr, PouSceneInspector.SceneSnapshot snap, float dt) {
        focusVisible = false;
        aimReticleVisible = false; // Pou draws its own real trajectory dots C1/D1 & arrow E1!

        if (shotCooldownSec > 0f) {
            shotCooldownSec = Math.max(0f, shotCooldownSec - dt);
        }

        float sx = Math.abs(curr.rightX()) > Math.abs(curr.leftX()) ? curr.rightX() : curr.leftX();
        float sy = Math.abs(curr.rightY()) > Math.abs(curr.leftY()) ? curr.rightY() : curr.leftY();
        if (curr.dpadLeft()) sx = -0.8f;
        else if (curr.dpadRight()) sx = 0.8f;
        if (curr.dpadUp()) sy = -0.8f;
        else if (curr.dpadDown()) sy = 0.8f;

        if (Math.hypot(sx, sy) > 0.14f) {
            // Adjust launch aim direction & power intuitively
            slingDirX = GamepadMath.clamp(slingDirX + sx * 1.25f * dt, -0.35f, 1.0f);
            slingDirY = GamepadMath.clamp(slingDirY + sy * 1.25f * dt, -1.0f, -0.15f);
            float mag = (float) Math.hypot(slingDirX, slingDirY);
            if (mag > 1.0f) {
                slingDirX /= mag;
                slingDirY /= mag;
            }
            slingPower = GamepadMath.clamp(mag, 0.25f, 1.0f);
        }

        float scale = snap.scale();
        float originX = snap.extraX();
        float originY = snap.extraY();
        float maxPullVirtual = 270f;
        // Pullback finger sits OPPOSITE the desired launch direction!
        float pullSurfX = GamepadMath.clamp((originX - slingDirX * maxPullVirtual) * scale,
                10f, Math.max(20f, session.getSurfaceWidth() - 10f));
        float pullSurfY = GamepadMath.clamp((originY - slingDirY * maxPullVirtual) * scale,
                Math.max(12f, 95f * scale), Math.max(20f, session.getSurfaceHeight() - 10f));

        boolean fire = (curr.btnSouth() && !prev.btnSouth())
                || (rightTriggerDown && !prevRightTriggerDown)
                || (curr.btnRB() && !prev.btnRB());

        synchronized (lock) {
            if (fire && snap.readyFlag() && shotCooldownSec <= 0f) {
                if (virtualTouchDown) {
                    updateContinuousSingleTouchLocked(true, pullSurfX, pullSurfY);
                    updateContinuousSingleTouchLocked(false, pullSurfX, pullSurfY);
                } else {
                    tapSurfaceFast(pullSurfX, pullSurfY, 35L);
                }
                shotCooldownSec = 0.28f;
            } else if (snap.readyFlag() && shotCooldownSec <= 0f) {
                updateContinuousSingleTouchLocked(true, pullSurfX, pullSurfY);
            } else if (!snap.readyFlag() && virtualTouchDown) {
                updateContinuousSingleTouchLocked(false, pullSurfX, pullSurfY);
            }
        }
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    // -------------------------------------------------------------------------
    // 4. Grid / Tap / Slide / Swap / Draw-Path Minigames
    // -------------------------------------------------------------------------

    /** Sad Tap (l03), Color Tap (sz), Match Tap (tx1), Memory (a32), Find Pou (mw0), Pou Sounds (dn2), Sudoku (qq3) */
    private void handleGridTapMinigame(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt,
            boolean anyInput) {
        synchronized (lock) {
            gpTiltX = 0f;
            gpTiltY = 0f;
            emitCombinedTiltLocked();
            releaseActiveMinigameInputsLocked();
        }
        aimReticleVisible = false;
        activeTouchGrabHighlight = false;
        if (anyInput || controllerModeActive) {
            focusVisible = true;
        }

        int[] dir = readDiscreteDirection(curr);
        stepDirectionalRepeat(snap, dir[0], dir[1], dt, GRID_INITIAL_REPEAT_SEC, GRID_HOLD_REPEAT_SEC);

        // Tap focused cell with A/Cross or RT!
        boolean tapNow = (curr.btnSouth() && !prev.btnSouth()) || (rightTriggerDown && !prevRightTriggerDown);
        if (tapNow) {
            FocusTarget target = this.focusedTarget;
            if (target != null) {
                tapSurfaceFast(target.centerX() * snap.scale(), target.centerY() * snap.scale(), 38L);
            }
        }

        // Sudoku (qq3): LB/RB cycles selected digit 1..9 without leaving current grid cell!
        if ("game:qq3".equals(snap.contextKey()) && !snap.padTargets().isEmpty()) {
            int count = snap.padTargets().size();
            int curIdx = snap.selectedPadIndex() >= 0 ? snap.selectedPadIndex() : 0;
            if (curr.btnLB() && !prev.btnLB()) {
                FocusTarget pad = snap.padTargets().get(Math.floorMod(curIdx - 1, count));
                tapSurfaceFast(pad.centerX() * snap.scale(), pad.centerY() * snap.scale(), 40L);
            } else if (curr.btnRB() && !prev.btnRB()) {
                FocusTarget pad = snap.padTargets().get(Math.floorMod(curIdx + 1, count));
                tapSurfaceFast(pad.centerX() * snap.scale(), pad.centerY() * snap.scale(), 40L);
            }
        }

        // Pou Sounds (dn2): instant 4-pad Simon shortcuts (X=TL, Y=TR, LB=BL, RB=BR) alongside D-Pad+A!
        if ("game:dn2".equals(snap.contextKey()) && snap.targets().size() >= 4) {
            int padIdx = -1;
            if (curr.btnWest() && !prev.btnWest()) padIdx = 0;
            else if (curr.btnNorth() && !prev.btnNorth()) padIdx = 1;
            else if (curr.btnLB() && !prev.btnLB()) padIdx = 2;
            else if (curr.btnRB() && !prev.btnRB()) padIdx = 3;
            if (padIdx >= 0) {
                FocusTarget pad = snap.targets().get(padIdx);
                focusedTarget = pad;
                focusedTargetId = pad.id();
                tapSurfaceFast(pad.centerX() * snap.scale(), pad.centerY() * snap.scale(), 42L);
            }
        }

        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    /** Color Match (oz): Hold A + Move (or push Right Stick) slides entire row/column live! */
    private void handleGridSlideMinigame(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt,
            boolean anyInput) {
        aimReticleVisible = false;
        if (anyInput || controllerModeActive) {
            focusVisible = true;
        }

        float scale = snap.scale();
        float cellW = Math.max(40f, snap.cellWidth()) * scale;
        float cellH = Math.max(40f, snap.cellHeight()) * scale;

        // Shuffle shortcut (Y / Triangle or LB)
        if (((curr.btnNorth() && !prev.btnNorth()) || (curr.btnLB() && !prev.btnLB()))
                && snap.secondaryTarget() != null && !gridSlideActive) {
            tapVirtual(snap.secondaryTarget().centerX(), snap.secondaryTarget().centerY(), scale);
        }

        int[] lDir = readDiscreteDirection(curr);
        int[] rDir = readRightStickDirection(curr);
        boolean holdGrab = curr.btnSouth() || rightTriggerDown;

        // Mode A: Hold A/RT + D-Pad/Left Stick slides row/column live!
        if (holdGrab && !gridSlideByRightStick) {
            if (!gridSlideActive) {
                FocusTarget target = this.focusedTarget;
                if (target != null) {
                    startGridSlide(target.centerX() * scale, target.centerY() * scale, false);
                }
            }
            if (gridSlideActive) {
                stepSlideRepeat(lDir[0], lDir[1], dt, cellW, cellH);
            }
        } else if (!holdGrab && gridSlideActive && !gridSlideByRightStick) {
            finishGridSlide();
        }

        // Mode B: Right Stick directly grabs & slides focused tile without holding A!
        if (!holdGrab) {
            if (rDir[0] != 0 || rDir[1] != 0) {
                if (!gridSlideActive) {
                    FocusTarget target = this.focusedTarget;
                    if (target != null) {
                        startGridSlide(target.centerX() * scale, target.centerY() * scale, true);
                        applySlideDelta(rDir[0], rDir[1], cellW, cellH);
                        heldRStickDx = rDir[0];
                        heldRStickDy = rDir[1];
                        rStickRepeatTimerSec = GRID_INITIAL_REPEAT_SEC;
                    }
                } else if (gridSlideByRightStick) {
                    if (rDir[0] != heldRStickDx || rDir[1] != heldRStickDy) {
                        heldRStickDx = rDir[0];
                        heldRStickDy = rDir[1];
                        rStickRepeatTimerSec = GRID_INITIAL_REPEAT_SEC;
                        applySlideDelta(rDir[0], rDir[1], cellW, cellH);
                    } else {
                        rStickRepeatTimerSec -= dt;
                        if (rStickRepeatTimerSec <= 0f) {
                            rStickRepeatTimerSec = GRID_HOLD_REPEAT_SEC;
                            applySlideDelta(rDir[0], rDir[1], cellW, cellH);
                        }
                    }
                }
            } else {
                heldRStickDx = 0;
                heldRStickDy = 0;
                if (gridSlideActive && gridSlideByRightStick) {
                    finishGridSlide();
                }
                // Normal cursor movement across grid when not sliding
                stepDirectionalRepeat(snap, lDir[0], lDir[1], dt, GRID_INITIAL_REPEAT_SEC, GRID_HOLD_REPEAT_SEC);
            }
        }

        activeTouchGrabHighlight = gridSlideActive;
        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    private void startGridSlide(float surfX, float surfY, boolean byRightStick) {
        synchronized (lock) {
            gridSlideActive = true;
            gridSlideByRightStick = byRightStick;
            slideOriginSurfX = surfX;
            slideOriginSurfY = surfY;
            slideAxis = 0;
            slideStepX = 0;
            slideStepY = 0;
            heldNavDx = 0;
            heldNavDy = 0;
            updateContinuousSingleTouchLocked(true, surfX, surfY);
        }
    }

    private void stepSlideRepeat(int dx, int dy, float dt, float cellW, float cellH) {
        if (dx == 0 && dy == 0) {
            heldNavDx = 0;
            heldNavDy = 0;
            navRepeatTimerSec = 0f;
            return;
        }
        if (dx != heldNavDx || dy != heldNavDy) {
            heldNavDx = dx;
            heldNavDy = dy;
            navRepeatTimerSec = GRID_INITIAL_REPEAT_SEC;
            applySlideDelta(dx, dy, cellW, cellH);
        } else {
            navRepeatTimerSec -= dt;
            if (navRepeatTimerSec <= 0f) {
                navRepeatTimerSec = GRID_HOLD_REPEAT_SEC;
                applySlideDelta(dx, dy, cellW, cellH);
            }
        }
    }

    private void applySlideDelta(int dx, int dy, float cellW, float cellH) {
        if (!gridSlideActive || (dx == 0 && dy == 0)) {
            return;
        }
        if (slideAxis == 0) {
            slideAxis = (dx != 0) ? 1 : 2;
        }
        if (slideAxis == 1 && dx != 0) {
            slideStepX = Math.max(-5, Math.min(5, slideStepX + dx));
        } else if (slideAxis == 2 && dy != 0) {
            slideStepY = Math.max(-6, Math.min(6, slideStepY + dy));
        } else {
            return;
        }
        float targetX = slideOriginSurfX + slideStepX * cellW;
        float targetY = slideOriginSurfY + slideStepY * cellH;
        synchronized (lock) {
            // Send intermediate step past AppView.i0 so Pou locks axis & animates smoothly
            float midX = (virtualTouchX + targetX) * 0.5f;
            float midY = (virtualTouchY + targetY) * 0.5f;
            updateContinuousSingleTouchLocked(true, midX, midY);
            updateContinuousSingleTouchLocked(true, targetX, targetY);
        }
    }

    private void finishGridSlide() {
        synchronized (lock) {
            if (gridSlideActive) {
                updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
                gridSlideActive = false;
                gridSlideByRightStick = false;
                slideAxis = 0;
                slideStepX = 0;
                slideStepY = 0;
            }
        }
    }

    /** Food Swap (yz0): Tap A to select/swap OR Hold A + Move / Right Stick flick to instant-swap! */
    private void handleGridSwapMinigame(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt,
            boolean anyInput) {
        aimReticleVisible = false;
        if (anyInput || controllerModeActive) {
            focusVisible = true;
        }

        int[] lDir = readDiscreteDirection(curr);
        int[] rDir = readRightStickDirection(curr);
        boolean holdingA = curr.btnSouth() || rightTriggerDown;
        boolean justPressedA = (curr.btnSouth() && !prev.btnSouth()) || (rightTriggerDown && !prevRightTriggerDown);
        boolean justReleasedA = (!curr.btnSouth() && prev.btnSouth()) || (!rightTriggerDown && prevRightTriggerDown);

        if (justPressedA) {
            gridSwapConsumedWhileHeld = false;
        }

        // Right Stick flick swaps immediately with neighbor!
        if ((rDir[0] != 0 || rDir[1] != 0) && (rDir[0] != heldRStickDx || rDir[1] != heldRStickDy)) {
            heldRStickDx = rDir[0];
            heldRStickDy = rDir[1];
            performGridSwapInDirection(snap, rDir[0], rDir[1]);
        } else if (rDir[0] == 0 && rDir[1] == 0) {
            heldRStickDx = 0;
            heldRStickDy = 0;
        }

        if (holdingA) {
            activeTouchGrabHighlight = true;
            if ((lDir[0] != 0 || lDir[1] != 0) && !gridSwapConsumedWhileHeld) {
                gridSwapConsumedWhileHeld = true;
                heldNavDx = lDir[0];
                heldNavDy = lDir[1];
                performGridSwapInDirection(snap, lDir[0], lDir[1]);
            }
        } else {
            activeTouchGrabHighlight = false;
            if (justReleasedA && !gridSwapConsumedWhileHeld) {
                // Quick tap A without directional hold -> native tap-to-select / tap-adjacent-to-swap!
                FocusTarget target = this.focusedTarget;
                if (target != null) {
                    tapSurfaceFast(target.centerX() * snap.scale(), target.centerY() * snap.scale(), 40L);
                }
            }
            stepDirectionalRepeat(snap, lDir[0], lDir[1], dt, GRID_INITIAL_REPEAT_SEC, GRID_HOLD_REPEAT_SEC);
        }

        handleMinigamePauseAndBack(prev, curr, snap, true);
    }

    private void performGridSwapInDirection(PouSceneInspector.SceneSnapshot snap, int dx, int dy) {
        FocusTarget current = this.focusedTarget;
        if (current == null || (dx == 0 && dy == 0)) {
            return;
        }
        FocusTarget neighbor = findBestDirectionalNeighbor(snap, current, dx, dy);
        if (neighbor == null) {
            return;
        }
        float scale = snap.scale();
        float x1 = current.centerX() * scale;
        float y1 = current.centerY() * scale;
        float x2 = neighbor.centerX() * scale;
        float y2 = neighbor.centerY() * scale;
        runCrispSwipe(x1, y1, x2, y2);
        focusedTarget = neighbor;
        focusedTargetId = neighbor.id();
    }

    /** Connect (u20), Connect 2 (q20), Word Find (zc4): Hold A + Move draws live continuous touch path! */
    private void handleGridPathMinigame(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            float dt,
            boolean anyInput) {
        aimReticleVisible = false;
        if (anyInput || controllerModeActive) {
            focusVisible = true;
        }

        boolean holdDraw = curr.btnSouth() || rightTriggerDown;
        float scale = snap.scale();

        if (holdDraw && !gridPathActive) {
            FocusTarget target = this.focusedTarget;
            if (target != null) {
                synchronized (lock) {
                    gridPathActive = true;
                    updateContinuousSingleTouchLocked(true, target.centerX() * scale, target.centerY() * scale);
                }
            }
        } else if (!holdDraw && gridPathActive) {
            synchronized (lock) {
                updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
                gridPathActive = false;
            }
        }

        int[] dir = readDiscreteDirection(curr);
        FocusTarget before = this.focusedTarget;
        stepDirectionalRepeat(snap, dir[0], dir[1], dt, GRID_INITIAL_REPEAT_SEC, GRID_HOLD_REPEAT_SEC);
        FocusTarget after = this.focusedTarget;

        // While holding A, slide the held touch smoothly to each newly focused cell!
        if (gridPathActive && after != null && (before == null || !after.id().equals(before.id()))) {
            float nx = after.centerX() * scale;
            float ny = after.centerY() * scale;
            synchronized (lock) {
                float mx = (virtualTouchX + nx) * 0.5f;
                float my = (virtualTouchY + ny) * 0.5f;
                updateContinuousSingleTouchLocked(true, mx, my);
                updateContinuousSingleTouchLocked(true, nx, ny);
            }
        }

        activeTouchGrabHighlight = gridPathActive;
        // B cancels active path first; if not drawing, B pauses/exits
        if (curr.btnEast() && !prev.btnEast()) {
            if (gridPathActive) {
                synchronized (lock) {
                    updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
                    gridPathActive = false;
                }
            } else {
                session.dispatchBackKey();
            }
        } else if (curr.btnStart() && !prev.btnStart()) {
            if (snap.pauseOrInfoTarget() != null) {
                tapVirtual(snap.pauseOrInfoTarget().centerX(), snap.pauseOrInfoTarget().centerY(), scale);
            } else {
                session.dispatchBackKey();
            }
        }
    }

    // -------------------------------------------------------------------------
    // Shared Input & Multi-Touch Helpers
    // -------------------------------------------------------------------------

    private void handleMinigamePauseAndBack(
            GamepadState prev,
            GamepadState curr,
            PouSceneInspector.SceneSnapshot snap,
            boolean allowEastBack) {
        if (curr.btnStart() && !prev.btnStart()) {
            if (snap.pauseOrInfoTarget() != null) {
                tapVirtual(snap.pauseOrInfoTarget().centerX(), snap.pauseOrInfoTarget().centerY(), snap.scale());
            } else {
                session.dispatchBackKey();
            }
        } else if (allowEastBack && curr.btnEast() && !prev.btnEast()) {
            session.dispatchBackKey();
        }
    }

    private void updateContinuousSingleTouchLocked(boolean down, float sx, float sy) {
        if (down) {
            if (!virtualTouchDown) {
                virtualTouchDown = true;
                virtualTouchX = sx;
                virtualTouchY = sy;
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, sx, sy));
            } else if (Math.abs(sx - virtualTouchX) > 0.5f || Math.abs(sy - virtualTouchY) > 0.5f) {
                virtualTouchX = sx;
                virtualTouchY = sy;
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_MOVE, sx, sy));
            }
        } else if (virtualTouchDown) {
            virtualTouchDown = false;
            virtualTouchX = sx;
            virtualTouchY = sy;
            session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, sx, sy));
        }
    }

    private void updateVolleyMultiTouchLocked(int newMoveDir, boolean newJumpDown) {
        if (newMoveDir == volleyMoveDir && newJumpDown == volleyJumpDown) {
            return;
        }
        float sw = Math.max(120, session.getSurfaceWidth());
        float sh = Math.max(120, session.getSurfaceHeight());
        float y = sh * 0.85f;
        float moveX = (newMoveDir < 0) ? sw * 0.125f : sw * 0.375f;
        float jumpX = sw * 0.75f;

        volleyTouchBridge.update(newMoveDir != 0, moveX, y, newJumpDown, jumpX, y);
        volleyMoveDir = newMoveDir;
        volleyJumpDown = newJumpDown;
    }

    private void releaseActiveMinigameInputsLocked() {
        if (lastPedalLeft || lastPedalRight) {
            lastPedalLeft = false;
            lastPedalRight = false;
            pedalCallback.accept(false, false);
        }
        if (holdJumpTouchDown) {
            holdJumpTouchDown = false;
            session.dispatchMotionEvent(MotionEvent.obtain(
                    MotionEvent.ACTION_UP,
                    session.getSurfaceWidth() * 0.5f,
                    session.getSurfaceHeight() * 0.62f));
        }
        if (virtualTouchDown) {
            updateContinuousSingleTouchLocked(false, virtualTouchX, virtualTouchY);
        }
        if (volleyMoveDir != 0 || volleyJumpDown || volleyTouchBridge.isAnyActive()) {
            volleyTouchBridge.releaseAll();
            volleyMoveDir = 0;
            volleyJumpDown = false;
        }
        gridSlideActive = false;
        gridSlideByRightStick = false;
        gridPathActive = false;
        gardenCloudHeld = false;
        activeTouchGrabHighlight = false;
    }

    private boolean updateLatch(boolean pressed, boolean released, boolean isLeft) {
        if (pressed && !stickLeftLatched) {
            stickLeftLatched = true;
            return true;
        }
        if (released) {
            stickLeftLatched = false;
        }
        return false;
    }

    private boolean updateLatchRight(boolean pressed, boolean released) {
        if (pressed && !stickRightLatched) {
            stickRightLatched = true;
            return true;
        }
        if (released) {
            stickRightLatched = false;
        }
        return false;
    }

    private boolean updateLatchUp(boolean pressed, boolean released) {
        if (pressed && !stickUpLatched) {
            stickUpLatched = true;
            return true;
        }
        if (released) {
            stickUpLatched = false;
        }
        return false;
    }

    private boolean updateLatchDown(boolean pressed, boolean released) {
        if (pressed && !stickDownLatched) {
            stickDownLatched = true;
            return true;
        }
        if (released) {
            stickDownLatched = false;
        }
        return false;
    }

    private static int[] readDiscreteDirection(GamepadState curr) {
        int dx = 0;
        int dy = 0;
        if (curr.dpadLeft() || curr.leftX() < -STICK_NAV_THRESHOLD) dx = -1;
        else if (curr.dpadRight() || curr.leftX() > STICK_NAV_THRESHOLD) dx = 1;
        if (curr.dpadUp() || curr.leftY() < -STICK_NAV_THRESHOLD) dy = -1;
        else if (curr.dpadDown() || curr.leftY() > STICK_NAV_THRESHOLD) dy = 1;

        if (dx != 0 && dy != 0 && !curr.dpadLeft() && !curr.dpadRight() && !curr.dpadUp() && !curr.dpadDown()) {
            if (Math.abs(curr.leftX()) >= Math.abs(curr.leftY())) {
                dy = 0;
            } else {
                dx = 0;
            }
        }
        return new int[] { dx, dy };
    }

    private static int[] readRightStickDirection(GamepadState curr) {
        int dx = 0;
        int dy = 0;
        if (curr.rightX() < -STICK_NAV_THRESHOLD) dx = -1;
        else if (curr.rightX() > STICK_NAV_THRESHOLD) dx = 1;
        if (curr.rightY() < -STICK_NAV_THRESHOLD) dy = -1;
        else if (curr.rightY() > STICK_NAV_THRESHOLD) dy = 1;
        if (dx != 0 && dy != 0) {
            if (Math.abs(curr.rightX()) >= Math.abs(curr.rightY())) dy = 0;
            else dx = 0;
        }
        return new int[] { dx, dy };
    }

    private void stepDirectionalRepeat(
            PouSceneInspector.SceneSnapshot snap,
            int dx, int dy, float dt,
            float initialDelay, float repeatDelay) {
        if (dx == 0 && dy == 0) {
            heldNavDx = 0;
            heldNavDy = 0;
            navRepeatTimerSec = 0f;
        } else if (dx != heldNavDx || dy != heldNavDy) {
            heldNavDx = dx;
            heldNavDy = dy;
            navRepeatTimerSec = initialDelay;
            moveFocus(snap, dx, dy);
        } else {
            navRepeatTimerSec -= dt;
            if (navRepeatTimerSec <= 0f) {
                navRepeatTimerSec = repeatDelay;
                moveFocus(snap, dx, dy);
            }
        }
    }

    private void refreshSceneAndFocus(boolean forceResetDefault) {
        PouSceneInspector.SceneSnapshot snap = inspector.inspect();
        this.latestSnapshot = snap;

        boolean contextChanged = !snap.contextKey().equals(lastContextKey);
        lastContextKey = snap.contextKey();

        List<FocusTarget> targets = snap.targets();
        if (targets.isEmpty()) {
            focusedTarget = null;
            return;
        }

        if (!forceResetDefault && !contextChanged && focusedTargetId != null) {
            for (FocusTarget ft : targets) {
                if (focusedTargetId.equals(ft.id())) {
                    focusedTarget = ft;
                    return;
                }
            }
        }

        FocusTarget best = targets.stream()
                .min(Comparator.comparingInt(FocusTarget::priorityGroup)
                        .thenComparingDouble(FocusTarget::top)
                        .thenComparingDouble(FocusTarget::left))
                .orElse(targets.get(0));
        focusedTarget = best;
        focusedTargetId = best.id();
    }

    private void moveFocus(PouSceneInspector.SceneSnapshot snap, int dx, int dy) {
        List<FocusTarget> targets = snap.targets();
        if (targets.isEmpty()) {
            return;
        }
        FocusTarget current = this.focusedTarget;
        if (current == null) {
            refreshSceneAndFocus(true);
            return;
        }
        FocusTarget best = findBestDirectionalNeighbor(snap, current, dx, dy);
        if (best != null) {
            focusedTarget = best;
            focusedTargetId = best.id();
            if (best.isScrollItem()) {
                inspector.ensureScrollItemVisible(snap, best);
                refreshSceneAndFocus(false);
            }
        }
    }

    private FocusTarget findBestDirectionalNeighbor(
            PouSceneInspector.SceneSnapshot snap,
            FocusTarget current,
            int dx, int dy) {
        FocusTarget best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        float cx = current.centerX();
        float cy = current.centerY();

        for (FocusTarget cand : snap.targets()) {
            if (cand.id().equals(current.id())) {
                continue;
            }
            float vx = cand.centerX() - cx;
            float vy = cand.centerY() - cy;

            float along = vx * dx + vy * dy;
            if (along <= 10f) {
                continue;
            }
            float perp = Math.abs(vx * dy - vy * dx);

            double perpWeight = (dx != 0) ? 2.6 : 2.2;
            double score = along + perp * perpWeight;
            if (cand.priorityGroup() != current.priorityGroup()) {
                score += 180.0;
            }
            if (score < bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        return best;
    }

    private void scrollOverlayManually(PouSceneInspector.SceneSnapshot snap, float deltaY) {
        if (snap.scrollOverlay() == null || Math.abs(deltaY) < 1f) {
            return;
        }
        if (inspector.scrollOverlayBy(snap.scrollOverlay(), deltaY)) {
            refreshSceneAndFocus(false);
        }
    }

    private void activateTarget(PouSceneInspector.SceneSnapshot snap, FocusTarget target) {
        float scale = snap.scale();
        if (scale <= 0f) {
            return;
        }
        float sx = target.centerX() * scale;
        float sy = target.centerY() * scale;
        final float startX = sx;
        final float startY = sy;
        final float pouX = snap.pouVirtualX() * scale;
        final float pouY = snap.pouVirtualY() * scale;

        switch (target.actionKind()) {
            case CLEAN_POOP -> {
                float[] safeVirtual = inspector.findSafePoopTapVirtual(target);
                if (safeVirtual != null) {
                    tapSurface(safeVirtual[0] * scale, safeVirtual[1] * scale);
                } else {
                    inspector.cleanPoopDirectly(target.id());
                }
            }
            case TAP, SLIDE_GRID, SWAP_GRID, DRAW_PATH -> {
                if (target.isScrollItem()) {
                    inspector.ensureScrollItemVisible(snap, target);
                    refreshSceneAndFocus(false);
                    FocusTarget refreshed = this.focusedTarget;
                    if (refreshed != null && refreshed.id().equals(target.id())) {
                        sx = refreshed.centerX() * scale;
                        sy = refreshed.centerY() * scale;
                    }
                }
                tapSurface(sx, sy);
            }
            case DRAG_TO_POU -> runAnimatedDrag(startX, startY, pouX, pouY + 12f * scale, 12, 18);
            case RUB_POU -> {
                float sweep = 95f * scale;
                float topY = pouY - 35f * scale;
                gestureExecutor.execute(() -> {
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, startX, startY));
                    sleepQuietly(25L);
                    interpolateMove(startX, startY, pouX - sweep, topY, 8, 16);
                    for (int pass = 0; pass < 3; pass++) {
                        interpolateMove(pouX - sweep, topY, pouX + sweep, topY + 25f * scale, 7, 18);
                        interpolateMove(pouX + sweep, topY + 25f * scale, pouX - sweep, topY, 7, 18);
                    }
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, pouX, topY));
                });
            }
            case TOSS_BALL -> runAnimatedDrag(startX, startY, pouX + 40f * scale, startY - 380f * scale, 6, 15);
            case PET_POU -> {
                float sweep = 80f * scale;
                gestureExecutor.execute(() -> {
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, pouX - sweep, pouY));
                    sleepQuietly(20L);
                    for (int pass = 0; pass < 2; pass++) {
                        interpolateMove(pouX - sweep, pouY, pouX + sweep, pouY, 6, 18);
                        interpolateMove(pouX + sweep, pouY, pouX - sweep, pouY, 6, 18);
                    }
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, pouX, pouY));
                });
            }
            case WATER_FLOWERS -> {
                // Drag Cloud (d1) above rain ceiling (y < 0.6*vh), sweep across all 5 flowers on left,
                // and if Pou is dirty outdoors (snap.readyFlag()), also shower Pou on right!
                float rainY = Math.min(snap.virtualHeight() * 0.44f, snap.extraY() - 35f) * scale;
                float leftFlowerX = snap.virtualWidth() * 0.08f * scale;
                float rightFlowerX = snap.virtualWidth() * 0.46f * scale;
                boolean washPouToo = snap.readyFlag();
                float pouShowerX = Math.max(snap.extraX() + 45f, snap.virtualWidth() * 0.80f) * scale;
                gestureExecutor.execute(() -> {
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, startX, startY));
                    sleepQuietly(30L);
                    interpolateMove(startX, startY, leftFlowerX, rainY, 8, 18);
                    // Sweep back and forth across all 5 flowers long enough to bloom completely!
                    interpolateMove(leftFlowerX, rainY, rightFlowerX, rainY, 16, 32);
                    interpolateMove(rightFlowerX, rainY, leftFlowerX, rainY, 16, 32);
                    sleepQuietly(280L);
                    if (washPouToo) {
                        interpolateMove(leftFlowerX, rainY, pouShowerX, rainY, 10, 22);
                        sleepQuietly(850L);
                        session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, pouShowerX, rainY));
                    } else {
                        session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, leftFlowerX, rainY));
                    }
                });
            }
        }
    }

    private void tapVirtual(float vx, float vy, float scale) {
        tapSurface(vx * scale, vy * scale);
    }

    private void tapSurface(float sx, float sy) {
        tapSurfaceFast(sx, sy, 48L);
    }

    private void tapSurfaceFast(float sx, float sy, long holdMs) {
        if (pendingGestures.get() >= 3) {
            return;
        }
        pendingGestures.incrementAndGet();
        gestureExecutor.execute(() -> {
            try {
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, sx, sy));
                sleepQuietly(holdMs);
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, sx, sy));
                // Wait >1 Pou 62.5 TPS logic tick (16ms) so AppView processes H=true and resets D=false
                sleepQuietly(24L);
            } finally {
                pendingGestures.decrementAndGet();
            }
        });
    }

    private void runCrispSwipe(float x1, float y1, float x2, float y2) {
        if (pendingGestures.get() >= 2) {
            return;
        }
        pendingGestures.incrementAndGet();
        gestureExecutor.execute(() -> {
            try {
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, x1, y1));
                // Wait >1 logic tick (16ms) so AppView dispatches v54.q() (sets jj2.m1 = true!)
                sleepQuietly(20L);
                interpolateMove(x1, y1, x2, y2, 2, 16L);
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, x2, y2));
                // Wait >1 logic tick (16ms) so AppView clears D=false / C=false before any next swipe!
                sleepQuietly(24L);
            } finally {
                pendingGestures.decrementAndGet();
            }
        });
    }

    private void runAnimatedDrag(float x1, float y1, float x2, float y2, int steps, long stepMs) {
        gestureExecutor.execute(() -> {
            session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, x1, y1));
            sleepQuietly(22L);
            interpolateMove(x1, y1, x2, y2, steps, stepMs);
            session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, x2, y2));
        });
    }

    private void interpolateMove(float x1, float y1, float x2, float y2, int steps, long stepMs) {
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            session.dispatchMotionEvent(MotionEvent.obtain(
                    MotionEvent.ACTION_MOVE,
                    x1 + (x2 - x1) * t,
                    y1 + (y2 - y1) * t));
            sleepQuietly(stepMs);
        }
    }

    private void emitCombinedTiltLocked() {
        float x = GamepadMath.clamp(kbTiltX + gpTiltX, -TILT_SENSITIVITY, TILT_SENSITIVITY);
        float y = GamepadMath.clamp(kbTiltY + gpTiltY, -TILT_SENSITIVITY, TILT_SENSITIVITY);
        if (x != lastTiltX || y != lastTiltY) {
            lastTiltX = x;
            lastTiltY = y;
            session.getRuntimeConfig().getTiltController().setKeyboardTilt(x, y);
        }
    }

    private static boolean hasAnyInput(GamepadState s) {
        return Math.abs(s.leftX()) > 0.25f || Math.abs(s.leftY()) > 0.25f
                || Math.abs(s.rightX()) > 0.25f || Math.abs(s.rightY()) > 0.25f
                || s.leftTrigger() > 0.25f || s.rightTrigger() > 0.25f
                || s.dpadUp() || s.dpadDown() || s.dpadLeft() || s.dpadRight()
                || s.btnSouth() || s.btnEast() || s.btnWest() || s.btnNorth()
                || s.btnLB() || s.btnRB() || s.btnStart() || s.btnBack();
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        gestureExecutor.shutdownNow();
    }
}
