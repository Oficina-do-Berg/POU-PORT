package pou.pc.res;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Android {@code ResTable_config} parser and AOSP-compatible resource configuration matcher.
 */
public final class ResConfig {
    public static final int DENSITY_DEFAULT = 0;
    public static final int DENSITY_ANY = 0xFFFE;
    public static final int DENSITY_NONE = 0xFFFF;

    public static final int SCREENLAYOUT_SIZE_MASK = 0x0F;
    public static final int SCREENLAYOUT_LONG_MASK = 0x30;
    public static final int SCREENLAYOUT_LAYOUTDIR_MASK = 0xC0;
    public static final int SCREENLAYOUT_LAYOUTDIR_LTR = 0x40;
    public static final int SCREENLAYOUT_LAYOUTDIR_RTL = 0x80;

    public static final int SCREENLAYOUT_ROUND_MASK = 0x03;
    public static final int UI_MODE_TYPE_MASK = 0x0F;
    public static final int UI_MODE_TYPE_NORMAL = 1;
    public static final int UI_MODE_NIGHT_MASK = 0x30;
    public static final int UI_MODE_NIGHT_NO = 0x10;

    public final int mcc;
    public final int mnc;
    public final String language;
    public final String country;
    public final int orientation;
    public final int touchscreen;
    public final int density;
    public final int keyboard;
    public final int navigation;
    public final int inputFlags;
    public final int screenWidth;
    public final int screenHeight;
    public final int sdkVersion;
    public final int minorVersion;
    public final int screenLayout;
    public final int uiMode;
    public final int smallestScreenWidthDp;
    public final int screenWidthDp;
    public final int screenHeightDp;
    public final String localeScript;
    public final String localeVariant;
    public final int screenLayout2;
    public final int colorMode;

    private ResConfig(
            int mcc, int mnc, String language, String country,
            int orientation, int touchscreen, int density,
            int keyboard, int navigation, int inputFlags,
            int screenWidth, int screenHeight,
            int sdkVersion, int minorVersion,
            int screenLayout, int uiMode, int smallestScreenWidthDp,
            int screenWidthDp, int screenHeightDp,
            String localeScript, String localeVariant,
            int screenLayout2, int colorMode) {
        this.mcc = mcc;
        this.mnc = mnc;
        this.language = language;
        this.country = country;
        this.orientation = orientation;
        this.touchscreen = touchscreen;
        this.density = density;
        this.keyboard = keyboard;
        this.navigation = navigation;
        this.inputFlags = inputFlags;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.sdkVersion = sdkVersion;
        this.minorVersion = minorVersion;
        this.screenLayout = screenLayout;
        this.uiMode = uiMode;
        this.smallestScreenWidthDp = smallestScreenWidthDp;
        this.screenWidthDp = screenWidthDp;
        this.screenHeightDp = screenHeightDp;
        this.localeScript = localeScript;
        this.localeVariant = localeVariant;
        this.screenLayout2 = screenLayout2;
        this.colorMode = colorMode;
    }

    /** Parses a {@code ResTable_config} block starting at {@code offset}. */
    public static ResConfig parse(ByteBuffer buf, int offset) {
        int size = buf.getInt(offset);
        int mcc = size >= 6 ? (buf.getShort(offset + 4) & 0xFFFF) : 0;
        int mnc = size >= 8 ? (buf.getShort(offset + 6) & 0xFFFF) : 0;
        String lang = size >= 10 ? decodePackedLocaleField(buf.get(offset + 8), buf.get(offset + 9), 'a') : "";
        String country = size >= 12 ? decodePackedLocaleField(buf.get(offset + 10), buf.get(offset + 11), '0') : "";
        int orientation = size >= 13 ? (buf.get(offset + 12) & 0xFF) : 0;
        int touchscreen = size >= 14 ? (buf.get(offset + 13) & 0xFF) : 0;
        int density = size >= 16 ? (buf.getShort(offset + 14) & 0xFFFF) : 0;
        int keyboard = size >= 17 ? (buf.get(offset + 16) & 0xFF) : 0;
        int navigation = size >= 18 ? (buf.get(offset + 17) & 0xFF) : 0;
        int inputFlags = size >= 19 ? (buf.get(offset + 18) & 0xFF) : 0;
        int sw = size >= 22 ? (buf.getShort(offset + 20) & 0xFFFF) : 0;
        int sh = size >= 24 ? (buf.getShort(offset + 22) & 0xFFFF) : 0;
        int sdk = size >= 26 ? (buf.getShort(offset + 24) & 0xFFFF) : 0;
        int minor = size >= 28 ? (buf.getShort(offset + 26) & 0xFFFF) : 0;
        int sl = size >= 29 ? (buf.get(offset + 28) & 0xFF) : 0;
        int ui = size >= 30 ? (buf.get(offset + 29) & 0xFF) : 0;
        int smallestSwDp = size >= 32 ? (buf.getShort(offset + 30) & 0xFFFF) : 0;
        int swDp = size >= 34 ? (buf.getShort(offset + 32) & 0xFFFF) : 0;
        int shDp = size >= 36 ? (buf.getShort(offset + 34) & 0xFFFF) : 0;
        String script = size >= 40 ? readAsciiZ(buf, offset + 36, 4) : "";
        String variant = size >= 48 ? readAsciiZ(buf, offset + 40, 8) : "";
        int sl2 = size >= 50 ? (buf.get(offset + 48) & 0xFF) : 0;
        int colorMode = size >= 50 ? (buf.get(offset + 49) & 0xFF) : 0;
        return new ResConfig(
                mcc, mnc, lang, country, orientation, touchscreen, density,
                keyboard, navigation, inputFlags, sw, sh, sdk, minor,
                sl, ui, smallestSwDp, swDp, shDp, script, variant, sl2, colorMode
        );
    }

    private static String decodePackedLocaleField(byte b0, byte b1, char base) {
        if (b0 == 0 && b1 == 0) {
            return "";
        }
        if ((b0 & 0x80) == 0) {
            return new String(new byte[]{b0, b1}, StandardCharsets.US_ASCII);
        }
        int first = b1 & 0x1F;
        int second = ((b1 >> 5) & 0x07) | ((b0 & 0x03) << 3);
        int third = (b0 >> 2) & 0x1F;
        return "" + (char) (base + first) + (char) (base + second) + (char) (base + third);
    }

    private static String readAsciiZ(ByteBuffer buf, int off, int maxLen) {
        StringBuilder sb = new StringBuilder(maxLen);
        for (int i = 0; i < maxLen; i++) {
            byte b = buf.get(off + i);
            if (b == 0) {
                break;
            }
            sb.append((char) (b & 0xFF));
        }
        return sb.toString();
    }

    public boolean hasLocale() {
        return !language.isEmpty() || !country.isEmpty() || !localeScript.isEmpty() || !localeVariant.isEmpty();
    }

    public Locale toLocale() {
        if (!hasLocale()) {
            return Locale.ROOT;
        }
        Locale.Builder b = new Locale.Builder();
        if (!language.isEmpty()) {
            b.setLanguage(canonicalizeLanguage(language));
        }
        if (!localeScript.isEmpty()) {
            b.setScript(localeScript);
        }
        if (!country.isEmpty()) {
            b.setRegion(country);
        }
        if (!localeVariant.isEmpty()) {
            b.setVariant(localeVariant);
        }
        return b.build();
    }

    private static String canonicalizeLanguage(String lang) {
        return switch (lang.toLowerCase(Locale.ROOT)) {
            case "in" -> "id";
            case "iw" -> "he";
            case "ji" -> "yi";
            default -> lang;
        };
    }

    private static boolean languageMatches(String cfgLang, String reqLang) {
        if (cfgLang.equalsIgnoreCase(reqLang)) {
            return true;
        }
        return canonicalizeLanguage(cfgLang).equalsIgnoreCase(canonicalizeLanguage(reqLang));
    }

    /**
     * Checks whether this config is compatible with the requested locale and device profile.
     * Note: density never disqualifies a config, matching Android's {@code ResTable_config::match}.
     */
    public boolean matches(Locale requestedLocale, int targetSdk, int targetSmallestSwDp, int targetSwDp, int targetShDp) {
        if (mcc != 0 || mnc != 0) {
            return false;
        }
        if (hasLocale()) {
            if (requestedLocale == null) {
                return false;
            }
            String reqLang = requestedLocale.getLanguage();
            if (reqLang.isEmpty() || !languageMatches(language, reqLang)) {
                return false;
            }
            if (!country.isEmpty()) {
                String reqCountry = requestedLocale.getCountry();
                if (!country.equalsIgnoreCase(reqCountry)) {
                    return false;
                }
            }
            if (!localeScript.isEmpty()) {
                String reqScript = requestedLocale.getScript();
                if (!localeScript.equalsIgnoreCase(reqScript)) {
                    return false;
                }
            }
            if (!localeVariant.isEmpty()) {
                String reqVar = requestedLocale.getVariant();
                if (!localeVariant.equalsIgnoreCase(reqVar)) {
                    return false;
                }
            }
        }

        int layoutDir = screenLayout & SCREENLAYOUT_LAYOUTDIR_MASK;
        if (layoutDir == SCREENLAYOUT_LAYOUTDIR_RTL) {
            return false;
        }
        int uiType = uiMode & UI_MODE_TYPE_MASK;
        if (uiType != 0 && uiType != UI_MODE_TYPE_NORMAL) {
            return false;
        }
        int night = uiMode & UI_MODE_NIGHT_MASK;
        if (night != 0 && night != UI_MODE_NIGHT_NO) {
            return false;
        }
        if ((screenLayout2 & SCREENLAYOUT_ROUND_MASK) == 2) {
            return false;
        }
        if (orientation != 0) {
            return false;
        }
        int screenSize = screenLayout & SCREENLAYOUT_SIZE_MASK;
        if (screenSize != 0 && screenSize != 2) {
            return false;
        }
        if (smallestScreenWidthDp != 0 && smallestScreenWidthDp > targetSmallestSwDp) {
            return false;
        }
        if (screenWidthDp != 0 && screenWidthDp > targetSwDp) {
            return false;
        }
        if (screenHeightDp != 0 && screenHeightDp > targetShDp) {
            return false;
        }
        if (sdkVersion != 0 && sdkVersion > targetSdk) {
            return false;
        }
        return true;
    }

    /**
     * Returns {@code true} if {@code this} config is strictly preferred over {@code other}
     * according to Android resource specificity rules.
     */
    public boolean isBetterThan(ResConfig other, Locale requestedLocale, int targetDensity) {
        if (other == null) {
            return true;
        }
        // 1. Locale specificity (most important for string/localized lookups)
        int locCmp = Integer.compare(localeScore(requestedLocale), other.localeScore(requestedLocale));
        if (locCmp != 0) {
            return locCmp > 0;
        }
        // 2. Layout direction
        int ldThis = (screenLayout & SCREENLAYOUT_LAYOUTDIR_MASK) != 0 ? 1 : 0;
        int ldOther = (other.screenLayout & SCREENLAYOUT_LAYOUTDIR_MASK) != 0 ? 1 : 0;
        if (ldThis != ldOther) {
            return ldThis > ldOther;
        }
        // 3. Screen dp qualifiers
        if (smallestScreenWidthDp != other.smallestScreenWidthDp) {
            return smallestScreenWidthDp > other.smallestScreenWidthDp;
        }
        if (screenWidthDp != other.screenWidthDp) {
            return screenWidthDp > other.screenWidthDp;
        }
        if (screenHeightDp != other.screenHeightDp) {
            return screenHeightDp > other.screenHeightDp;
        }
        // 4. Screen layout size
        int szThis = screenLayout & SCREENLAYOUT_SIZE_MASK;
        int szOther = other.screenLayout & SCREENLAYOUT_SIZE_MASK;
        if (szThis != szOther) {
            return szThis > szOther;
        }
        // 5. UI mode
        if (uiMode != other.uiMode) {
            return uiMode > other.uiMode;
        }
        // 6. Density
        if (density != other.density) {
            return isDensityBetterThan(density, other.density, targetDensity);
        }
        // 7. SDK version
        if (sdkVersion != other.sdkVersion) {
            return sdkVersion > other.sdkVersion;
        }
        return false;
    }

    private int localeScore(Locale req) {
        if (!hasLocale()) {
            return 0;
        }
        int score = 0;
        if (!language.isEmpty()) {
            score += (req != null && language.equalsIgnoreCase(req.getLanguage())) ? 12 : 10;
        }
        if (!localeScript.isEmpty()) {
            score += (req != null && localeScript.equalsIgnoreCase(req.getScript())) ? 6 : 2;
        }
        if (!country.isEmpty()) {
            score += 4;
        }
        if (!localeVariant.isEmpty()) {
            score += 1;
        }
        return score;
    }

    private static boolean isDensityBetterThan(int d1, int d2, int reqDensity) {
        // Treat DENSITY_ANY (0xFFFE) as best when targetDensity > 0.
        if (reqDensity > 0) {
            if (d1 == DENSITY_ANY) return true;
            if (d2 == DENSITY_ANY) return false;
        }
        if (d1 == DENSITY_NONE && d2 == DENSITY_DEFAULT) {
            return true;
        }
        if (d2 == DENSITY_NONE && d1 == DENSITY_DEFAULT) {
            return false;
        }
        if (d1 == DENSITY_NONE && d2 != DENSITY_NONE) {
            return reqDensity == 0;
        }
        if (d2 == DENSITY_NONE && d1 != DENSITY_NONE) {
            return reqDensity != 0;
        }
        if (reqDensity <= 0) {
            return d1 < d2;
        }

        int low = d1;
        int high = d2;
        boolean lowIsFirst = true;
        if (low > high) {
            low = d2;
            high = d1;
            lowIsFirst = false;
        }
        int lowVal = (low == DENSITY_DEFAULT || low == DENSITY_NONE) ? 160 : low;
        int highVal = (high == DENSITY_DEFAULT || high == DENSITY_NONE) ? 160 : high;

        if (reqDensity >= highVal) {
            return !lowIsFirst; // higher density is closer to reqDensity
        }
        if (reqDensity <= lowVal) {
            return lowIsFirst;  // lower density is closer to reqDensity
        }
        // lowVal < reqDensity < highVal: Android prefers scaling down from higher density unless much farther
        long scoreLow = ((2L * lowVal) - reqDensity) * highVal;
        long scoreHigh = (long) reqDensity * reqDensity;
        return scoreLow >= scoreHigh ? lowIsFirst : !lowIsFirst;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (!language.isEmpty()) sb.append(language);
        if (!localeScript.isEmpty()) sb.append('-').append(localeScript);
        if (!country.isEmpty()) sb.append("-r").append(country);
        if (!localeVariant.isEmpty()) sb.append('-').append(localeVariant);
        if (density != 0) {
            if (!sb.isEmpty()) sb.append(',');
            if (density == DENSITY_ANY) sb.append("anydpi");
            else if (density == DENSITY_NONE) sb.append("nodpi");
            else sb.append(density).append("dpi");
        }
        if (sdkVersion != 0) {
            if (!sb.isEmpty()) sb.append(',');
            sb.append('v').append(sdkVersion);
        }
        return sb.isEmpty() ? "<default>" : sb.toString();
    }
}
