package pou.pc.input;

import java.util.Objects;

/**
 * Translates {@link GamepadState} into Pou PC controls:
 * <ul>
 *   <li>Smooth analog tilt ({@code tiltX}, {@code tiltY}) from Left Stick + D-Pad, merged cleanly
 *       with keyboard tilt so keyboard and gamepad never overwrite each other.</li>
 *   <li>Left / Right multi-touch pedals from {@code LT/LB} and {@code RT/RB}.</li>
 *   <li>Virtual touch cursor on Right Stick (auto-hides after 3s idle or on mouse movement),
 *       with {@code A} = touch/drag, {@code B} = Back, {@code Y} = quick tap center/jump,
 *       {@code Start} = menu/pause, and {@code X} = swap tilt/cursor sticks.</li>
 * </ul>
 */
public final class GamepadPouMapper implements GamepadListener {

    public static final float DEFAULT_TILT_SENSITIVITY = 4.5f;
    public static final float DEFAULT_CURSOR_SPEED_PX_PER_SEC = 650.0f;
    public static final float DEFAULT_AUTO_HIDE_DELAY_SEC = 3.0f;
    public static final float DEFAULT_TRIGGER_PRESS_THRESHOLD = 0.25f;
    public static final float DEFAULT_TRIGGER_RELEASE_THRESHOLD = 0.15f;

    private final PouInputSink sink;
    private final Object lock = new Object();

    private int surfaceWidth;
    private int surfaceHeight;
    private float tiltSensitivity = DEFAULT_TILT_SENSITIVITY;
    private float cursorSpeedPxPerSec = DEFAULT_CURSOR_SPEED_PX_PER_SEC;
    private float autoHideDelaySec = DEFAULT_AUTO_HIDE_DELAY_SEC;
    private float triggerPressThreshold = DEFAULT_TRIGGER_PRESS_THRESHOLD;
    private float triggerReleaseThreshold = DEFAULT_TRIGGER_RELEASE_THRESHOLD;

    private boolean stickModeSwapped;

    // Merged tilt state
    private float keyboardTiltX;
    private float keyboardTiltY;
    private float keyboardMaxTilt = DEFAULT_TILT_SENSITIVITY;
    private float gamepadTiltX;
    private float gamepadTiltY;
    private float lastEmittedTiltX = Float.NaN;
    private float lastEmittedTiltY = Float.NaN;

    // Pedal state
    private boolean leftTriggerLatched;
    private boolean rightTriggerLatched;
    private boolean leftPedalDown;
    private boolean rightPedalDown;

    // Virtual cursor state
    private float cursorX;
    private float cursorY;
    private boolean cursorVisible;
    private boolean cursorTouchDown;
    private float cursorIdleSeconds;

    // Edge-trigger state when caller calls update(state, dt) directly without prev
    private GamepadState lastProcessedState = GamepadState.DISCONNECTED;

    public GamepadPouMapper(PouInputSink sink) {
        this(sink, 540, 900);
    }

    public GamepadPouMapper(PouInputSink sink, int initialSurfaceWidth, int initialSurfaceHeight) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.surfaceWidth = Math.max(1, initialSurfaceWidth);
        this.surfaceHeight = Math.max(1, initialSurfaceHeight);
        this.cursorX = this.surfaceWidth * 0.5f;
        this.cursorY = this.surfaceHeight * 0.5f;
    }

    public void setSurfaceSize(int width, int height) {
        synchronized (lock) {
            int oldW = this.surfaceWidth;
            int oldH = this.surfaceHeight;
            int newW = Math.max(1, width);
            int newH = Math.max(1, height);
            if (oldW > 0 && oldH > 0) {
                this.cursorX = GamepadMath.clamp((this.cursorX / oldW) * newW, 0f, newW);
                this.cursorY = GamepadMath.clamp((this.cursorY / oldH) * newH, 0f, newH);
            } else {
                this.cursorX = newW * 0.5f;
                this.cursorY = newH * 0.5f;
            }
            this.surfaceWidth = newW;
            this.surfaceHeight = newH;
        }
    }

    public void setTiltSensitivity(float sensitivity) {
        synchronized (lock) {
            this.tiltSensitivity = Math.max(0.1f, Math.abs(sensitivity));
        }
    }

    public void setCursorSpeedPxPerSec(float speedPxPerSec) {
        synchronized (lock) {
            this.cursorSpeedPxPerSec = Math.max(20f, speedPxPerSec);
        }
    }

    public void setAutoHideDelaySec(float seconds) {
        synchronized (lock) {
            this.autoHideDelaySec = Math.max(0.1f, seconds);
        }
    }

    public boolean isStickModeSwapped() {
        synchronized (lock) {
            return stickModeSwapped;
        }
    }

    public void setStickModeSwapped(boolean swapped) {
        synchronized (lock) {
            this.stickModeSwapped = swapped;
        }
    }

    /** Updates keyboard directional tilt and immediately emits the merged keyboard+gamepad tilt. */
    public void setKeyboardDirection(boolean left, boolean right, boolean up, boolean down, float keyStrength) {
        float strength = Math.abs(keyStrength);
        float kx = ((right ? 1.0f : 0.0f) - (left ? 1.0f : 0.0f)) * strength;
        float ky = ((down ? 1.0f : 0.0f) - (up ? 1.0f : 0.0f)) * strength;
        synchronized (lock) {
            this.keyboardMaxTilt = Math.max(tiltSensitivity, strength);
            this.keyboardTiltX = kx;
            this.keyboardTiltY = ky;
            emitCombinedTiltLocked();
        }
    }

    /** Sets raw keyboard tilt and emits the merged keyboard+gamepad tilt. */
    public void setKeyboardTilt(float tiltX, float tiltY) {
        synchronized (lock) {
            this.keyboardMaxTilt = Math.max(tiltSensitivity, Math.max(Math.abs(tiltX), Math.abs(tiltY)));
            this.keyboardTiltX = tiltX;
            this.keyboardTiltY = tiltY;
            emitCombinedTiltLocked();
        }
    }

    /** Call when the physical mouse moves so the virtual gamepad cursor hides out of the way. */
    public void notifyMouseMoved() {
        synchronized (lock) {
            this.cursorVisible = false;
            this.cursorIdleSeconds = autoHideDelaySec;
        }
    }

    public float getTiltX() {
        synchronized (lock) {
            return computeCombinedTiltXLocked();
        }
    }

    public float getTiltY() {
        synchronized (lock) {
            return computeCombinedTiltYLocked();
        }
    }

    public float getCursorX() {
        synchronized (lock) {
            return cursorX;
        }
    }

    public float getCursorY() {
        synchronized (lock) {
            return cursorY;
        }
    }

    public boolean isCursorVisible() {
        synchronized (lock) {
            return cursorVisible;
        }
    }

    public boolean isCursorTouchDown() {
        synchronized (lock) {
            return cursorTouchDown;
        }
    }

    public boolean isLeftPedalDown() {
        synchronized (lock) {
            return leftPedalDown;
        }
    }

    public boolean isRightPedalDown() {
        synchronized (lock) {
            return rightPedalDown;
        }
    }

    @Override
    public void onControllerConnected(String name, String backend) {
        sink.onControlHint("Controle conectado: " + name + " (" + backend + ")");
    }

    @Override
    public void onControllerDisconnected(String name) {
        handleDisconnected();
        sink.onControlHint("Controle desconectado: " + name);
    }

    @Override
    public void onStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
        update(prev, curr, dtSec);
    }

    /** Convenience overload tracking {@code prev} internally for synchronous callers/tests. */
    public void update(GamepadState curr, float dtSec) {
        GamepadState prev;
        synchronized (lock) {
            prev = this.lastProcessedState;
        }
        update(prev, curr, dtSec);
    }

    /** Processes one state transition and dispatches Pou actions to {@link PouInputSink}. */
    public void update(GamepadState prevState, GamepadState currState, float dtSec) {
        if (currState == null || !currState.connected()) {
            handleDisconnected();
            return;
        }
        GamepadState prev = prevState != null ? prevState : GamepadState.DISCONNECTED;
        float dt = Math.max(0f, dtSec);

        boolean emitToggleHint = false;
        boolean swappedNow = false;

        boolean pedalChanged = false;
        boolean newLeftPedal = false;
        boolean newRightPedal = false;

        boolean emitDown = false;
        boolean emitMove = false;
        boolean emitUp = false;
        float tx = 0f;
        float ty = 0f;

        boolean emitBack = currState.btnEast() && !prev.btnEast();
        boolean emitQuickTap = currState.btnNorth() && !prev.btnNorth();
        boolean emitMenu = currState.btnStart() && !prev.btnStart();
        boolean emitSelect = currState.btnBack() && !prev.btnBack();
        float tapX;
        float tapY;

        synchronized (lock) {
            this.lastProcessedState = currState;

            // X / btnWest toggles tilt vs cursor stick assignment
            if (currState.btnWest() && !prev.btnWest()) {
                this.stickModeSwapped = !this.stickModeSwapped;
                emitToggleHint = true;
                swappedNow = this.stickModeSwapped;
            }

            float tiltStickX = stickModeSwapped ? currState.rightX() : currState.leftX();
            float tiltStickY = stickModeSwapped ? currState.rightY() : currState.leftY();
            float dpadX = (currState.dpadRight() ? 1f : 0f) - (currState.dpadLeft() ? 1f : 0f);
            float dpadY = (currState.dpadDown() ? 1f : 0f) - (currState.dpadUp() ? 1f : 0f);

            this.gamepadTiltX = GamepadMath.clamp(tiltStickX + dpadX, -1f, 1f) * tiltSensitivity;
            this.gamepadTiltY = GamepadMath.clamp(tiltStickY + dpadY, -1f, 1f) * tiltSensitivity;
            emitCombinedTiltLocked();

            // Left / Right pedals via LT/LB and RT/RB with trigger hysteresis
            this.leftTriggerLatched = updateTriggerLatch(currState.leftTrigger(), this.leftTriggerLatched);
            this.rightTriggerLatched = updateTriggerLatch(currState.rightTrigger(), this.rightTriggerLatched);

            newLeftPedal = this.leftTriggerLatched || currState.btnLB();
            newRightPedal = this.rightTriggerLatched || currState.btnRB();
            if (newLeftPedal != this.leftPedalDown || newRightPedal != this.rightPedalDown) {
                this.leftPedalDown = newLeftPedal;
                this.rightPedalDown = newRightPedal;
                pedalChanged = true;
            }

            // Virtual cursor via Right Stick (or Left Stick when swapped)
            float cursorStickX = stickModeSwapped ? currState.leftX() : currState.rightX();
            float cursorStickY = stickModeSwapped ? currState.leftY() : currState.rightY();
            boolean stickMoving = Math.abs(cursorStickX) > 1e-4f || Math.abs(cursorStickY) > 1e-4f;

            float prevCursorX = this.cursorX;
            float prevCursorY = this.cursorY;
            if (stickMoving) {
                float step = cursorSpeedPxPerSec * dt;
                this.cursorX = GamepadMath.clamp(this.cursorX + cursorStickX * step, 0f, surfaceWidth);
                this.cursorY = GamepadMath.clamp(this.cursorY + cursorStickY * step, 0f, surfaceHeight);
                this.cursorVisible = true;
                this.cursorIdleSeconds = 0f;
            } else if (!currState.btnSouth() && this.cursorVisible) {
                this.cursorIdleSeconds += dt;
                if (this.cursorIdleSeconds >= autoHideDelaySec) {
                    this.cursorVisible = false;
                }
            }

            // A / btnSouth = touch down / drag / up at cursor
            boolean southDown = currState.btnSouth();
            boolean prevSouthDown = prev.btnSouth();
            if (southDown && !prevSouthDown) {
                this.cursorVisible = true;
                this.cursorIdleSeconds = 0f;
                this.cursorTouchDown = true;
                emitDown = true;
            } else if (southDown && this.cursorTouchDown) {
                this.cursorIdleSeconds = 0f;
                if (Math.abs(this.cursorX - prevCursorX) > 0.01f
                        || Math.abs(this.cursorY - prevCursorY) > 0.01f) {
                    emitMove = true;
                }
            } else if (!southDown && this.cursorTouchDown) {
                this.cursorTouchDown = false;
                emitUp = true;
            }

            tx = this.cursorX;
            ty = this.cursorY;
            tapX = this.surfaceWidth * 0.5f;
            tapY = this.surfaceHeight * 0.5f;
        }

        if (emitToggleHint) {
            sink.onControlHint(swappedNow
                    ? "Analógicos invertidos: Esquerdo = Cursor, Direito = Inclinar"
                    : "Analógicos padrão: Esquerdo = Inclinar, Direito = Cursor");
        }
        if (pedalChanged) {
            sink.onPedalChanged(newLeftPedal, newRightPedal);
        }
        if (emitDown) {
            sink.onCursorTouchDown(tx, ty);
        } else if (emitMove) {
            sink.onCursorTouchMove(tx, ty);
        } else if (emitUp) {
            sink.onCursorTouchUp(tx, ty);
        }
        if (emitQuickTap) {
            sink.onQuickTap(tapX, tapY);
        }
        if (emitBack) {
            sink.onBackPressed();
        }
        if (emitMenu) {
            sink.onMenuPressed();
        }
        if (emitSelect) {
            sink.onSelectPressed();
        }
    }

    /** Releases any held touches/pedals/tilt contributed by the gamepad upon disconnection. */
    public void handleDisconnected() {
        boolean releaseTouch = false;
        boolean releasePedals = false;
        float tx;
        float ty;
        synchronized (lock) {
            this.lastProcessedState = GamepadState.DISCONNECTED;
            this.gamepadTiltX = 0f;
            this.gamepadTiltY = 0f;
            emitCombinedTiltLocked();

            this.leftTriggerLatched = false;
            this.rightTriggerLatched = false;
            if (this.leftPedalDown || this.rightPedalDown) {
                this.leftPedalDown = false;
                this.rightPedalDown = false;
                releasePedals = true;
            }
            if (this.cursorTouchDown) {
                this.cursorTouchDown = false;
                releaseTouch = true;
            }
            this.cursorVisible = false;
            this.cursorIdleSeconds = autoHideDelaySec;
            tx = this.cursorX;
            ty = this.cursorY;
        }
        if (releaseTouch) {
            sink.onCursorTouchUp(tx, ty);
        }
        if (releasePedals) {
            sink.onPedalChanged(false, false);
        }
    }

    private boolean updateTriggerLatch(float triggerValue, boolean wasLatched) {
        if (wasLatched) {
            return triggerValue >= triggerReleaseThreshold;
        }
        return triggerValue >= triggerPressThreshold;
    }

    private float computeCombinedTiltXLocked() {
        float limit = Math.max(tiltSensitivity, keyboardMaxTilt);
        return GamepadMath.clamp(keyboardTiltX + gamepadTiltX, -limit, limit);
    }

    private float computeCombinedTiltYLocked() {
        float limit = Math.max(tiltSensitivity, keyboardMaxTilt);
        return GamepadMath.clamp(keyboardTiltY + gamepadTiltY, -limit, limit);
    }

    private void emitCombinedTiltLocked() {
        float cx = computeCombinedTiltXLocked();
        float cy = computeCombinedTiltYLocked();
        if (Float.isNaN(lastEmittedTiltX)
                || Math.abs(cx - lastEmittedTiltX) > 1e-4f
                || Math.abs(cy - lastEmittedTiltY) > 1e-4f) {
            lastEmittedTiltX = cx;
            lastEmittedTiltY = cy;
            sink.onTiltChanged(cx, cy);
        }
    }
}
