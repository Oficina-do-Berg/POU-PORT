package pou.pc.input;

/**
 * Pure math helpers for stick radial deadzone, response curve shaping, WinMM/XInput axis
 * normalization, trigger thresholding, and 8-way POV hat angle decoding.
 */
public final class GamepadMath {

    public static final float DEFAULT_STICK_DEADZONE = 0.18f;
    public static final float DEFAULT_CURVE_MIX = 0.55f;
    public static final int XINPUT_TRIGGER_THRESHOLD = 30;
    public static final long WINMM_POV_CENTERED = 0xFFFFL;

    private GamepadMath() {
    }

    /**
     * Applies radial deadzone and default smooth response curve to a raw {@code [-1..+1]} stick pair.
     */
    public static float[] applyRadialDeadzone(float rawX, float rawY, float deadzone) {
        return applyRadialDeadzone(rawX, rawY, deadzone, DEFAULT_CURVE_MIX);
    }

    /**
     * Applies a radial deadzone and blended linear/quadratic response curve.
     *
     * @param rawX     raw X in {@code [-1, +1]}
     * @param rawY     raw Y in {@code [-1, +1]}
     * @param deadzone inner radial deadzone in {@code [0, 0.98]}
     * @param curveMix {@code 1.0f} = purely linear, {@code 0.0f} = purely quadratic, {@code 0.55f} = smooth blend
     * @return 2-element array {@code [x, y]} within the unit circle
     */
    public static float[] applyRadialDeadzone(float rawX, float rawY, float deadzone, float curveMix) {
        if (!Float.isFinite(rawX) || !Float.isFinite(rawY)) {
            return new float[] { 0f, 0f };
        }
        float dz = clamp(deadzone, 0f, 0.98f);
        float mix = clamp(curveMix, 0f, 1f);
        float mag = (float) Math.hypot(rawX, rawY);
        if (mag <= dz || mag < 1e-6f) {
            return new float[] { 0f, 0f };
        }
        float rescaled = Math.min(1.0f, (mag - dz) / (1.0f - dz));
        float curved = mix * rescaled + (1.0f - mix) * (rescaled * rescaled);
        float scale = curved / mag;
        return new float[] {
                clamp(rawX * scale, -1f, 1f),
                clamp(rawY * scale, -1f, 1f)
        };
    }

    /** Normalizes signed 16-bit XInput thumbstick value ({@code -32768..32767}) into {@code [-1..+1]}. */
    public static float normalizeSignedShort(short raw) {
        if (raw < 0) {
            return raw / 32768.0f;
        }
        return raw / 32767.0f;
    }

    /** Normalizes unsigned 8-bit XInput trigger byte ({@code 0..255}) into {@code [0..1]}. */
    public static float normalizeXInputTrigger(int unsignedByte, int threshold) {
        int clampedRaw = Math.max(0, Math.min(255, unsignedByte));
        int thresh = Math.max(0, Math.min(254, threshold));
        if (clampedRaw <= thresh) {
            return 0f;
        }
        return clamp((clampedRaw - thresh) / (255.0f - thresh), 0f, 1f);
    }

    /**
     * Normalizes an unsigned WinMM {@code JOYINFOEX} axis value using {@code JOYCAPS} min/max
     * bounds into {@code [-1.0f, +1.0f]}. Returns {@code 0f} when {@code max <= min}.
     */
    public static float normalizeWinMMAxis(long rawUnsigned, long minUnsigned, long maxUnsigned) {
        if (maxUnsigned <= minUnsigned) {
            return 0f;
        }
        double clamped = Math.max(minUnsigned, Math.min(maxUnsigned, rawUnsigned));
        double norm = (2.0 * (clamped - minUnsigned) / (double) (maxUnsigned - minUnsigned)) - 1.0;
        return clamp((float) norm, -1f, 1f);
    }

    /**
     * Decodes a WinMM {@code dwPOV} angle (hundredths of a degree {@code 0..35999}, or {@code 65535}
     * when centered) into {@code [up, right, down, left]}.
     */
    public static boolean[] decodePovHat(long dwPov) {
        if (dwPov == WINMM_POV_CENTERED || dwPov < 0 || dwPov >= 36000L) {
            return new boolean[] { false, false, false, false };
        }
        boolean up = dwPov <= 6750L || dwPov >= 29250L;
        boolean right = dwPov >= 2250L && dwPov <= 15750L;
        boolean down = dwPov >= 11250L && dwPov <= 24750L;
        boolean left = dwPov >= 20250L && dwPov <= 33750L;
        return new boolean[] { up, right, down, left };
    }

    public static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(min, Math.min(max, value));
    }
}
