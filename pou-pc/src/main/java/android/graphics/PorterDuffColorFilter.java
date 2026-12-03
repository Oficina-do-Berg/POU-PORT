package android.graphics;

import java.util.Objects;

/**
 * Porter-Duff tint color filter compatible with {@code android.graphics.PorterDuffColorFilter}.
 */
public class PorterDuffColorFilter extends ColorFilter {
    private final int color;
    private final PorterDuff.Mode mode;

    public PorterDuffColorFilter(int color, PorterDuff.Mode mode) {
        this.color = color;
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    public int getColor() {
        return color;
    }

    public PorterDuff.Mode getMode() {
        return mode;
    }

    @Override
    public int filterColor(int dstArgb) {
        float sa = ((color >>> 24) & 0xFF) / 255.0f;
        float sr = ((color >> 16) & 0xFF) / 255.0f;
        float sg = ((color >> 8) & 0xFF) / 255.0f;
        float sb = (color & 0xFF) / 255.0f;

        float da = ((dstArgb >>> 24) & 0xFF) / 255.0f;
        float dr = ((dstArgb >> 16) & 0xFF) / 255.0f;
        float dg = ((dstArgb >> 8) & 0xFF) / 255.0f;
        float db = (dstArgb & 0xFF) / 255.0f;

        float srp = sr * sa, sgp = sg * sa, sbp = sb * sa;
        float drp = dr * da, dgp = dg * da, dbp = db * da;

        float outA, outR, outG, outB;
        switch (mode) {
            case CLEAR -> { outA = outR = outG = outB = 0f; }
            case SRC -> { outA = sa; outR = srp; outG = sgp; outB = sbp; }
            case DST -> { outA = da; outR = drp; outG = dgp; outB = dbp; }
            case SRC_OVER -> {
                float inv = 1f - sa;
                outA = sa + da * inv;
                outR = srp + drp * inv; outG = sgp + dgp * inv; outB = sbp + dbp * inv;
            }
            case DST_OVER -> {
                float inv = 1f - da;
                outA = da + sa * inv;
                outR = drp + srp * inv; outG = dgp + sgp * inv; outB = dbp + sbp * inv;
            }
            case SRC_IN -> {
                outA = sa * da;
                outR = srp * da; outG = sgp * da; outB = sbp * da;
            }
            case DST_IN -> {
                outA = da * sa;
                outR = drp * sa; outG = dgp * sa; outB = dbp * sa;
            }
            case SRC_OUT -> {
                float inv = 1f - da;
                outA = sa * inv;
                outR = srp * inv; outG = sgp * inv; outB = sbp * inv;
            }
            case DST_OUT -> {
                float inv = 1f - sa;
                outA = da * inv;
                outR = drp * inv; outG = dgp * inv; outB = dbp * inv;
            }
            case SRC_ATOP -> {
                float inv = 1f - sa;
                outA = da;
                outR = srp * da + drp * inv; outG = sgp * da + dgp * inv; outB = sbp * da + dbp * inv;
            }
            case DST_ATOP -> {
                float inv = 1f - da;
                outA = sa;
                outR = drp * sa + srp * inv; outG = dgp * sa + sgp * inv; outB = dbp * sa + sbp * inv;
            }
            case XOR -> {
                float invS = 1f - sa, invD = 1f - da;
                outA = sa * invD + da * invS;
                outR = srp * invD + drp * invS; outG = sgp * invD + dgp * invS; outB = sbp * invD + dbp * invS;
            }
            case MULTIPLY -> {
                outA = sa * da;
                outR = srp * drp; outG = sgp * dgp; outB = sbp * dbp;
            }
            case SCREEN -> {
                outA = sa + da - sa * da;
                outR = srp + drp - srp * drp;
                outG = sgp + dgp - sgp * dgp;
                outB = sbp + dbp - sbp * dbp;
            }
            case ADD -> {
                outA = Math.min(1f, sa + da);
                outR = Math.min(1f, srp + drp);
                outG = Math.min(1f, sgp + dgp);
                outB = Math.min(1f, sbp + dbp);
            }
            case DARKEN -> {
                float invS = 1f - sa, invD = 1f - da;
                outA = sa + da - sa * da;
                outR = Math.min(srp + drp * invS, drp + srp * invD);
                outG = Math.min(sgp + dgp * invS, dgp + sgp * invD);
                outB = Math.min(sbp + dbp * invS, dbp + sbp * invD);
            }
            case LIGHTEN -> {
                float invS = 1f - sa, invD = 1f - da;
                outA = sa + da - sa * da;
                outR = Math.max(srp + drp * invS, drp + srp * invD);
                outG = Math.max(sgp + dgp * invS, dgp + sgp * invD);
                outB = Math.max(sbp + dbp * invS, dbp + sbp * invD);
            }
            default -> {
                float inv = 1f - sa;
                outA = sa + da * inv;
                outR = srp + drp * inv; outG = sgp + dgp * inv; outB = sbp + dbp * inv;
            }
        }

        if (outA <= 0f) {
            return 0;
        }
        int a = clamp255(Math.round(outA * 255.0f));
        int r = clamp255(Math.round((outR / outA) * 255.0f));
        int g = clamp255(Math.round((outG / outA) * 255.0f));
        int b = clamp255(Math.round((outB / outA) * 255.0f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PorterDuffColorFilter that)) return false;
        return color == that.color && mode == that.mode;
    }

    @Override
    public int hashCode() {
        return 31 * color + mode.hashCode();
    }
}
