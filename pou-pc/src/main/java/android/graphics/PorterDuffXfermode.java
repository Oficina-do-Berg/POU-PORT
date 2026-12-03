package android.graphics;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.util.Objects;

/**
 * Porter-Duff transfer mode compatible with {@code android.graphics.PorterDuffXfermode}.
 */
public class PorterDuffXfermode extends Xfermode {
    private final PorterDuff.Mode mode;

    public PorterDuffXfermode(PorterDuff.Mode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    public PorterDuff.Mode getMode() {
        return mode;
    }

    Composite toAwtComposite(float alpha) {
        float a = Math.max(0.0f, Math.min(1.0f, alpha));
        int rule = switch (mode) {
            case CLEAR -> AlphaComposite.CLEAR;
            case SRC -> AlphaComposite.SRC;
            case DST -> AlphaComposite.DST;
            case SRC_OVER -> AlphaComposite.SRC_OVER;
            case DST_OVER -> AlphaComposite.DST_OVER;
            case SRC_IN -> AlphaComposite.SRC_IN;
            case DST_IN -> AlphaComposite.DST_IN;
            case SRC_OUT -> AlphaComposite.SRC_OUT;
            case DST_OUT -> AlphaComposite.DST_OUT;
            case SRC_ATOP -> AlphaComposite.SRC_ATOP;
            case DST_ATOP -> AlphaComposite.DST_ATOP;
            case XOR -> AlphaComposite.XOR;
            default -> AlphaComposite.SRC_OVER;
        };
        return AlphaComposite.getInstance(rule, a);
    }
}
