package pou.pc.input;

import java.util.Objects;

/**
 * Immutable normalized snapshot of a single active gamepad/joystick state.
 *
 * <p>Axis sign conventions follow standard desktop/SDL/Android screen coordinates so XInput,
 * WinMM/DirectInput, Pou's {@code TiltController}, and the virtual cursor agree without inversions:
 * <ul>
 *   <li>{@code leftX}, {@code rightX}: {@code -1.0f} = LEFT, {@code +1.0f} = RIGHT</li>
 *   <li>{@code leftY}, {@code rightY}: {@code -1.0f} = UP, {@code +1.0f} = DOWN</li>
 *   <li>{@code leftTrigger}, {@code rightTrigger}: {@code 0.0f} = released, {@code 1.0f} = full press</li>
 * </ul>
 */
public record GamepadState(
        boolean connected,
        String deviceName,
        String backend,
        float leftX,
        float leftY,
        float rightX,
        float rightY,
        float leftTrigger,
        float rightTrigger,
        boolean dpadUp,
        boolean dpadDown,
        boolean dpadLeft,
        boolean dpadRight,
        boolean btnSouth,
        boolean btnEast,
        boolean btnWest,
        boolean btnNorth,
        boolean btnLB,
        boolean btnRB,
        boolean btnBack,
        boolean btnStart,
        boolean btnL3,
        boolean btnR3) {

    public static final String BACKEND_XINPUT = "XInput";
    public static final String BACKEND_WINMM = "Generic USB (WinMM)";
    public static final String BACKEND_LINUX_JS = "Linux Joystick (/dev/input/js)";

    public static final GamepadState DISCONNECTED = new GamepadState(
            false, "", "",
            0f, 0f, 0f, 0f, 0f, 0f,
            false, false, false, false,
            false, false, false, false,
            false, false, false, false, false, false);

    public GamepadState {
        deviceName = Objects.requireNonNullElse(deviceName, "");
        backend = Objects.requireNonNullElse(backend, "");
    }

    /** Returns {@code true} if any button, trigger, D-Pad direction, or analog stick is active. */
    public boolean hasAnyInput() {
        return connected && (hasAnalogOrDpadInput()
                || leftTrigger > 0.05f
                || rightTrigger > 0.05f
                || btnSouth || btnEast || btnWest || btnNorth
                || btnLB || btnRB || btnBack || btnStart || btnL3 || btnR3);
    }

    /** Returns {@code true} if either stick (post-deadzone) or the D-Pad is deflected. */
    public boolean hasAnalogOrDpadInput() {
        return connected && (leftX != 0f || leftY != 0f || rightX != 0f || rightY != 0f
                || dpadUp || dpadDown || dpadLeft || dpadRight);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private boolean connected = true;
        private String deviceName = "";
        private String backend = "";
        private float leftX;
        private float leftY;
        private float rightX;
        private float rightY;
        private float leftTrigger;
        private float rightTrigger;
        private boolean dpadUp;
        private boolean dpadDown;
        private boolean dpadLeft;
        private boolean dpadRight;
        private boolean btnSouth;
        private boolean btnEast;
        private boolean btnWest;
        private boolean btnNorth;
        private boolean btnLB;
        private boolean btnRB;
        private boolean btnBack;
        private boolean btnStart;
        private boolean btnL3;
        private boolean btnR3;

        public Builder connected(boolean connected) { this.connected = connected; return this; }
        public Builder deviceName(String deviceName) { this.deviceName = deviceName; return this; }
        public Builder backend(String backend) { this.backend = backend; return this; }
        public Builder leftStick(float x, float y) { this.leftX = x; this.leftY = y; return this; }
        public Builder rightStick(float x, float y) { this.rightX = x; this.rightY = y; return this; }
        public Builder leftTrigger(float v) { this.leftTrigger = v; return this; }
        public Builder rightTrigger(float v) { this.rightTrigger = v; return this; }
        public Builder dpad(boolean up, boolean down, boolean left, boolean right) {
            this.dpadUp = up; this.dpadDown = down; this.dpadLeft = left; this.dpadRight = right;
            return this;
        }
        public Builder btnSouth(boolean v) { this.btnSouth = v; return this; }
        public Builder btnEast(boolean v) { this.btnEast = v; return this; }
        public Builder btnWest(boolean v) { this.btnWest = v; return this; }
        public Builder btnNorth(boolean v) { this.btnNorth = v; return this; }
        public Builder btnLB(boolean v) { this.btnLB = v; return this; }
        public Builder btnRB(boolean v) { this.btnRB = v; return this; }
        public Builder btnBack(boolean v) { this.btnBack = v; return this; }
        public Builder btnStart(boolean v) { this.btnStart = v; return this; }
        public Builder btnL3(boolean v) { this.btnL3 = v; return this; }
        public Builder btnR3(boolean v) { this.btnR3 = v; return this; }

        public GamepadState build() {
            if (!connected) {
                return DISCONNECTED;
            }
            return new GamepadState(
                    true, deviceName, backend,
                    leftX, leftY, rightX, rightY, leftTrigger, rightTrigger,
                    dpadUp, dpadDown, dpadLeft, dpadRight,
                    btnSouth, btnEast, btnWest, btnNorth,
                    btnLB, btnRB, btnBack, btnStart, btnL3, btnR3);
        }
    }
}
