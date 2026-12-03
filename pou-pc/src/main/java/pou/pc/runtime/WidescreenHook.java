package pou.pc.runtime;

/**
 * Runtime hooks invoked from Pou's widescreen-patched bytecode to preserve balanced physics
 * across 16:9, 21:9, and 32:9 desktop aspect ratios.
 */
public final class WidescreenHook {

    private static final float MAX_ASPECT_SCALAR = 2.40f;
    private static final float MIN_TUMBLE_GRAVITY_RATIO = 1.50f;

    private WidescreenHook() {
    }

    /**
     * Clamps {@code AppView.q} ({@code v54.g}) at 2.40f (exact 16:9 / 9:16 mobile parity)
     * so 21:9 / 32:9 ultrawide monitors do not accelerate minigame physics speeds or spacing.
     */
    public static float clampAspectScalar(float q) {
        if (Float.isNaN(q) || q <= 0.0f) {
            return 2.40f;
        }
        return Math.min(q, MAX_ASPECT_SCALAR);
    }

    /**
     * Ensures Tumble ({@code vy3}) Box2D gravity ({@code AppView.m * -13.0f}) never weakens
     * into low moon gravity when running in widescreen ({@code m = h/w < 1.0}).
     */
    public static float clampTumbleGravityRatio(float m) {
        if (Float.isNaN(m)) {
            return MIN_TUMBLE_GRAVITY_RATIO;
        }
        return Math.max(m, MIN_TUMBLE_GRAVITY_RATIO);
    }
}
