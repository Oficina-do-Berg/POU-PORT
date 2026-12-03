package pou.pc.input;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Objects;

/**
 * Rebindable axis and button mapping profile for generic USB / Bluetooth / DirectInput
 * controllers read via Windows WinMM ({@code joyGetDevCapsW} + {@code joyGetPosEx}).
 */
public final class GenericGamepadMapping {

    public enum Axis {
        NONE, X, Y, Z, R, U, V
    }

    public enum LogicalButton {
        SOUTH,
        EAST,
        WEST,
        NORTH,
        LB,
        RB,
        BACK,
        START,
        L3,
        R3,
        LEFT_TRIGGER_DIGITAL,
        RIGHT_TRIGGER_DIGITAL
    }

    public static final int JOYCAPS_HASZ = 0x0001;
    public static final int JOYCAPS_HASR = 0x0002;
    public static final int JOYCAPS_HASU = 0x0004;
    public static final int JOYCAPS_HASV = 0x0008;
    public static final int JOYCAPS_HASPOV = 0x0010;

    private final String profileName;
    private final Axis leftXAxis;
    private final Axis leftYAxis;
    private final Axis rightXAxis;
    private final Axis rightYAxis;
    private final Axis leftTriggerAxis;
    private final Axis rightTriggerAxis;
    private final boolean invertLeftX;
    private final boolean invertLeftY;
    private final boolean invertRightX;
    private final boolean invertRightY;
    private final boolean triggerAxesFromMin;
    private final float deadzone;
    private final float curveMix;
    private final LogicalButton[] buttonBindings; // length 32

    private GenericGamepadMapping(Builder b) {
        this.profileName = Objects.requireNonNullElse(b.profileName, "Generic");
        this.leftXAxis = b.leftXAxis;
        this.leftYAxis = b.leftYAxis;
        this.rightXAxis = b.rightXAxis;
        this.rightYAxis = b.rightYAxis;
        this.leftTriggerAxis = b.leftTriggerAxis;
        this.rightTriggerAxis = b.rightTriggerAxis;
        this.invertLeftX = b.invertLeftX;
        this.invertLeftY = b.invertLeftY;
        this.invertRightX = b.invertRightX;
        this.invertRightY = b.invertRightY;
        this.triggerAxesFromMin = b.triggerAxesFromMin;
        this.deadzone = GamepadMath.clamp(b.deadzone, 0f, 0.98f);
        this.curveMix = GamepadMath.clamp(b.curveMix, 0f, 1f);
        this.buttonBindings = Arrays.copyOf(b.buttonBindings, 32);
    }

    public String getProfileName() { return profileName; }
    public Axis getLeftXAxis() { return leftXAxis; }
    public Axis getLeftYAxis() { return leftYAxis; }
    public Axis getRightXAxis() { return rightXAxis; }
    public Axis getRightYAxis() { return rightYAxis; }
    public Axis getLeftTriggerAxis() { return leftTriggerAxis; }
    public Axis getRightTriggerAxis() { return rightTriggerAxis; }
    public float getDeadzone() { return deadzone; }
    public float getCurveMix() { return curveMix; }

    public LogicalButton getButtonBinding(int buttonIndex) {
        if (buttonIndex < 0 || buttonIndex >= 32) {
            return null;
        }
        return buttonBindings[buttonIndex];
    }

    /** Returns a copy of this mapping with button {@code buttonIndex} rebound to {@code target}. */
    public GenericGamepadMapping withReboundButton(int buttonIndex, LogicalButton target) {
        return toBuilder().bindButton(buttonIndex, target).build();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Default generic USB / DirectInput mapping:
     * {@code Btn0..3} = South/East/West/North, {@code Btn4/5} = LB/RB,
     * {@code Btn6/7} = L2/R2 digital triggers, {@code Btn8/9} = Back/Start,
     * {@code Btn10/11} = L3/R3, {@code X/Y} = Left Stick, {@code Z/R} = Right Stick.
     */
    public static GenericGamepadMapping genericDefault() {
        return builder()
                .profileName("Generic DirectInput")
                .leftStickAxes(Axis.X, Axis.Y)
                .rightStickAxes(Axis.Z, Axis.R)
                .triggerAxes(Axis.NONE, Axis.NONE, true)
                .deadzone(GamepadMath.DEFAULT_STICK_DEADZONE)
                .bindButton(0, LogicalButton.SOUTH)
                .bindButton(1, LogicalButton.EAST)
                .bindButton(2, LogicalButton.WEST)
                .bindButton(3, LogicalButton.NORTH)
                .bindButton(4, LogicalButton.LB)
                .bindButton(5, LogicalButton.RB)
                .bindButton(6, LogicalButton.LEFT_TRIGGER_DIGITAL)
                .bindButton(7, LogicalButton.RIGHT_TRIGGER_DIGITAL)
                .bindButton(8, LogicalButton.BACK)
                .bindButton(9, LogicalButton.START)
                .bindButton(10, LogicalButton.L3)
                .bindButton(11, LogicalButton.R3)
                .build();
    }

    /** Sony DualShock 4 & DualSense WinMM HID mapping (Cross=Btn1, Circle=Btn2, Square=Btn0, Triangle=Btn3). */
    public static GenericGamepadMapping sonyDualShockOrDualSense() {
        return builder()
                .profileName("PlayStation DualShock/DualSense")
                .leftStickAxes(Axis.X, Axis.Y)
                .rightStickAxes(Axis.Z, Axis.R)
                .triggerAxes(Axis.U, Axis.V, true)
                .deadzone(GamepadMath.DEFAULT_STICK_DEADZONE)
                .bindButton(0, LogicalButton.WEST)
                .bindButton(1, LogicalButton.SOUTH)
                .bindButton(2, LogicalButton.EAST)
                .bindButton(3, LogicalButton.NORTH)
                .bindButton(4, LogicalButton.LB)
                .bindButton(5, LogicalButton.RB)
                .bindButton(6, LogicalButton.LEFT_TRIGGER_DIGITAL)
                .bindButton(7, LogicalButton.RIGHT_TRIGGER_DIGITAL)
                .bindButton(8, LogicalButton.BACK)
                .bindButton(9, LogicalButton.START)
                .bindButton(10, LogicalButton.L3)
                .bindButton(11, LogicalButton.R3)
                .build();
    }

    /** Nintendo Switch Pro / DirectInput mapping (B=Btn0, A=Btn1, Y=Btn2, X=Btn3). */
    public static GenericGamepadMapping nintendoSwitchPro() {
        return builder()
                .profileName("Nintendo Switch Pro")
                .leftStickAxes(Axis.X, Axis.Y)
                .rightStickAxes(Axis.Z, Axis.R)
                .triggerAxes(Axis.NONE, Axis.NONE, true)
                .deadzone(GamepadMath.DEFAULT_STICK_DEADZONE)
                .bindButton(0, LogicalButton.SOUTH)
                .bindButton(1, LogicalButton.EAST)
                .bindButton(2, LogicalButton.WEST)
                .bindButton(3, LogicalButton.NORTH)
                .bindButton(4, LogicalButton.LB)
                .bindButton(5, LogicalButton.RB)
                .bindButton(6, LogicalButton.LEFT_TRIGGER_DIGITAL)
                .bindButton(7, LogicalButton.RIGHT_TRIGGER_DIGITAL)
                .bindButton(8, LogicalButton.BACK)
                .bindButton(9, LogicalButton.START)
                .bindButton(10, LogicalButton.L3)
                .bindButton(11, LogicalButton.R3)
                .build();
    }

    /** Auto-selects the best WinMM profile using USB Vendor ID, Product ID, and device name. */
    public static GenericGamepadMapping autoDetect(int vendorId, int productId, String deviceName) {
        if (vendorId == 0x054C) {
            return sonyDualShockOrDualSense();
        }
        if (vendorId == 0x057E) {
            return nintendoSwitchPro();
        }
        String lower = deviceName == null ? "" : deviceName.toLowerCase(Locale.ROOT);
        if (lower.contains("dualshock") || lower.contains("dualsense") || lower.contains("ps4") || lower.contains("ps5")) {
            return sonyDualShockOrDualSense();
        }
        if (lower.contains("switch") || lower.contains("pro controller") || lower.contains("nintendo")) {
            return nintendoSwitchPro();
        }
        return genericDefault();
    }

    /**
     * Converts raw WinMM axis values, capability flags, 32-bit {@code dwButtons} mask, and
     * {@code dwPOV} angle into a normalized {@link GamepadState}.
     */
    public GamepadState decodeWinMM(
            String deviceName,
            int capsFlags,
            float normX,
            float normY,
            float normZ,
            float normR,
            float normU,
            float normV,
            int dwButtons,
            long dwPov) {

        float rawLx = readAxis(leftXAxis, capsFlags, normX, normY, normZ, normR, normU, normV, invertLeftX);
        float rawLy = readAxis(leftYAxis, capsFlags, normX, normY, normZ, normR, normU, normV, invertLeftY);
        float rawRx = readAxis(rightXAxis, capsFlags, normX, normY, normZ, normR, normU, normV, invertRightX);
        float rawRy = readAxis(rightYAxis, capsFlags, normX, normY, normZ, normR, normU, normV, invertRightY);

        float[] left = GamepadMath.applyRadialDeadzone(rawLx, rawLy, deadzone, curveMix);
        float[] right = GamepadMath.applyRadialDeadzone(rawRx, rawRy, deadzone, curveMix);

        float lt = decodeTriggerAxis(leftTriggerAxis, capsFlags, normX, normY, normZ, normR, normU, normV);
        float rt = decodeTriggerAxis(rightTriggerAxis, capsFlags, normX, normY, normZ, normR, normU, normV);

        boolean[] pov = ((capsFlags & JOYCAPS_HASPOV) != 0)
                ? GamepadMath.decodePovHat(dwPov)
                : new boolean[] { false, false, false, false };

        EnumMap<LogicalButton, Boolean> pressed = new EnumMap<>(LogicalButton.class);
        for (int bit = 0; bit < 32; bit++) {
            if ((dwButtons & (1 << bit)) != 0) {
                LogicalButton logical = buttonBindings[bit];
                if (logical != null) {
                    pressed.put(logical, Boolean.TRUE);
                }
            }
        }

        if (Boolean.TRUE.equals(pressed.get(LogicalButton.LEFT_TRIGGER_DIGITAL))) {
            lt = Math.max(lt, 1.0f);
        }
        if (Boolean.TRUE.equals(pressed.get(LogicalButton.RIGHT_TRIGGER_DIGITAL))) {
            rt = Math.max(rt, 1.0f);
        }

        return new GamepadState(
                true,
                deviceName,
                GamepadState.BACKEND_WINMM,
                left[0], left[1],
                right[0], right[1],
                lt, rt,
                pov[0], pov[2], pov[3], pov[1],
                Boolean.TRUE.equals(pressed.get(LogicalButton.SOUTH)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.EAST)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.WEST)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.NORTH)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.LB)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.RB)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.BACK)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.START)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.L3)),
                Boolean.TRUE.equals(pressed.get(LogicalButton.R3)));
    }

    private float decodeTriggerAxis(
            Axis axis, int capsFlags,
            float x, float y, float z, float r, float u, float v) {
        if (axis == Axis.NONE || !hasAxis(axis, capsFlags)) {
            return 0f;
        }
        float raw = selectAxis(axis, x, y, z, r, u, v);
        float val = triggerAxesFromMin ? (raw + 1.0f) * 0.5f : raw;
        return val <= 0.08f ? 0f : GamepadMath.clamp(val, 0f, 1f);
    }

    private static float readAxis(
            Axis axis, int capsFlags,
            float x, float y, float z, float r, float u, float v, boolean invert) {
        if (!hasAxis(axis, capsFlags)) {
            return 0f;
        }
        float val = selectAxis(axis, x, y, z, r, u, v);
        return invert ? -val : val;
    }

    private static boolean hasAxis(Axis axis, int capsFlags) {
        return switch (axis) {
            case NONE -> false;
            case X, Y -> true;
            case Z -> (capsFlags & JOYCAPS_HASZ) != 0;
            case R -> (capsFlags & JOYCAPS_HASR) != 0;
            case U -> (capsFlags & JOYCAPS_HASU) != 0;
            case V -> (capsFlags & JOYCAPS_HASV) != 0;
        };
    }

    private static float selectAxis(Axis axis, float x, float y, float z, float r, float u, float v) {
        return switch (axis) {
            case NONE -> 0f;
            case X -> x;
            case Y -> y;
            case Z -> z;
            case R -> r;
            case U -> u;
            case V -> v;
        };
    }

    public static final class Builder {
        private String profileName = "Generic";
        private Axis leftXAxis = Axis.X;
        private Axis leftYAxis = Axis.Y;
        private Axis rightXAxis = Axis.Z;
        private Axis rightYAxis = Axis.R;
        private Axis leftTriggerAxis = Axis.NONE;
        private Axis rightTriggerAxis = Axis.NONE;
        private boolean invertLeftX;
        private boolean invertLeftY;
        private boolean invertRightX;
        private boolean invertRightY;
        private boolean triggerAxesFromMin = true;
        private float deadzone = GamepadMath.DEFAULT_STICK_DEADZONE;
        private float curveMix = GamepadMath.DEFAULT_CURVE_MIX;
        private final LogicalButton[] buttonBindings = new LogicalButton[32];

        public Builder() {
        }

        private Builder(GenericGamepadMapping src) {
            this.profileName = src.profileName;
            this.leftXAxis = src.leftXAxis;
            this.leftYAxis = src.leftYAxis;
            this.rightXAxis = src.rightXAxis;
            this.rightYAxis = src.rightYAxis;
            this.leftTriggerAxis = src.leftTriggerAxis;
            this.rightTriggerAxis = src.rightTriggerAxis;
            this.invertLeftX = src.invertLeftX;
            this.invertLeftY = src.invertLeftY;
            this.invertRightX = src.invertRightX;
            this.invertRightY = src.invertRightY;
            this.triggerAxesFromMin = src.triggerAxesFromMin;
            this.deadzone = src.deadzone;
            this.curveMix = src.curveMix;
            System.arraycopy(src.buttonBindings, 0, this.buttonBindings, 0, 32);
        }

        public Builder profileName(String name) { this.profileName = name; return this; }
        public Builder leftStickAxes(Axis x, Axis y) { this.leftXAxis = x; this.leftYAxis = y; return this; }
        public Builder rightStickAxes(Axis x, Axis y) { this.rightXAxis = x; this.rightYAxis = y; return this; }
        public Builder triggerAxes(Axis left, Axis right, boolean fromMinToMax) {
            this.leftTriggerAxis = left;
            this.rightTriggerAxis = right;
            this.triggerAxesFromMin = fromMinToMax;
            return this;
        }
        public Builder invertLeft(boolean invertX, boolean invertY) {
            this.invertLeftX = invertX;
            this.invertLeftY = invertY;
            return this;
        }
        public Builder invertRight(boolean invertX, boolean invertY) {
            this.invertRightX = invertX;
            this.invertRightY = invertY;
            return this;
        }
        public Builder deadzone(float dz) { this.deadzone = dz; return this; }
        public Builder curveMix(float mix) { this.curveMix = mix; return this; }

        public Builder bindButton(int buttonIndex, LogicalButton target) {
            if (buttonIndex >= 0 && buttonIndex < 32) {
                this.buttonBindings[buttonIndex] = target;
            }
            return this;
        }

        public Builder clearButtons() {
            Arrays.fill(this.buttonBindings, null);
            return this;
        }

        public GenericGamepadMapping build() {
            return new GenericGamepadMapping(this);
        }
    }
}
