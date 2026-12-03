package pou.pc.res;

import java.nio.ByteBuffer;

/**
 * Typed Android {@code Res_value} representation (8-byte structure in ARSC and AXML).
 */
public record ResValue(int dataType, int data) {
    public static final int TYPE_NULL = 0x00;
    public static final int TYPE_REFERENCE = 0x01;
    public static final int TYPE_ATTRIBUTE = 0x02;
    public static final int TYPE_STRING = 0x03;
    public static final int TYPE_FLOAT = 0x04;
    public static final int TYPE_DIMENSION = 0x05;
    public static final int TYPE_FRACTION = 0x06;
    public static final int TYPE_DYNAMIC_REFERENCE = 0x07;
    public static final int TYPE_DYNAMIC_ATTRIBUTE = 0x08;
    public static final int TYPE_INT_DEC = 0x10;
    public static final int TYPE_INT_HEX = 0x11;
    public static final int TYPE_INT_BOOLEAN = 0x12;
    public static final int TYPE_INT_COLOR_ARGB8 = 0x1C;
    public static final int TYPE_INT_COLOR_RGB8 = 0x1D;
    public static final int TYPE_INT_COLOR_ARGB4 = 0x1E;
    public static final int TYPE_INT_COLOR_RGB4 = 0x1F;

    public static final int DATA_NULL_UNDEFINED = 0;
    public static final int DATA_NULL_EMPTY = 1;

    public static final int COMPLEX_UNIT_SHIFT = 0;
    public static final int COMPLEX_UNIT_MASK = 0x0F;
    public static final int COMPLEX_UNIT_PX = 0;
    public static final int COMPLEX_UNIT_DIP = 1;
    public static final int COMPLEX_UNIT_SP = 2;
    public static final int COMPLEX_UNIT_PT = 3;
    public static final int COMPLEX_UNIT_IN = 4;
    public static final int COMPLEX_UNIT_MM = 5;

    public static final int COMPLEX_UNIT_FRACTION = 0;
    public static final int COMPLEX_UNIT_FRACTION_PARENT = 1;

    public static final int COMPLEX_RADIX_SHIFT = 4;
    public static final int COMPLEX_RADIX_MASK = 0x03;
    public static final int COMPLEX_MANTISSA_MASK = 0xFFFFFF00;

    private static final float[] RADIX_MULTS = {
            0x1.0p-8f,   // 23p0
            0x1.0p-15f,  // 16p7
            0x1.0p-23f,  // 8p15
            0x1.0p-31f   // 0p23
    };

    private static final String[] DIMENSION_UNITS = {"px", "dp", "sp", "pt", "in", "mm"};
    private static final String[] FRACTION_UNITS = {"%", "%p"};

    /** Reads an 8-byte {@code Res_value} starting at {@code offset}. */
    public static ResValue read(ByteBuffer buf, int offset) {
        int dataType = buf.get(offset + 3) & 0xFF;
        int data = buf.getInt(offset + 4);
        return new ResValue(dataType, data);
    }

    public boolean isNull() {
        return dataType == TYPE_NULL;
    }

    public boolean isReference() {
        return dataType == TYPE_REFERENCE || dataType == TYPE_DYNAMIC_REFERENCE;
    }

    public boolean isAttribute() {
        return dataType == TYPE_ATTRIBUTE || dataType == TYPE_DYNAMIC_ATTRIBUTE;
    }

    public boolean isString() {
        return dataType == TYPE_STRING;
    }

    public boolean isColor() {
        return dataType >= TYPE_INT_COLOR_ARGB8 && dataType <= TYPE_INT_COLOR_RGB4;
    }

    public boolean isInteger() {
        return dataType == TYPE_INT_DEC || dataType == TYPE_INT_HEX;
    }

    public boolean isBoolean() {
        return dataType == TYPE_INT_BOOLEAN;
    }

    public float asFloat() {
        return Float.intBitsToFloat(data);
    }

    /** Decodes AOSP fixed-point complex value (dimension or fraction) to float. */
    public static float complexToFloat(int complex) {
        return (complex & COMPLEX_MANTISSA_MASK) * RADIX_MULTS[(complex >> COMPLEX_RADIX_SHIFT) & COMPLEX_RADIX_MASK];
    }

    public static int getComplexUnit(int complex) {
        return (complex >> COMPLEX_UNIT_SHIFT) & COMPLEX_UNIT_MASK;
    }

    /**
     * Converts a {@link #TYPE_DIMENSION} (or {@link #TYPE_FLOAT}) value to pixels using
     * Android {@code DisplayMetrics}-style {@code density} (e.g. {@code dpi / 160f})
     * and {@code scaledDensity}.
     */
    public float toDimensionPixels(float density, float scaledDensity) {
        if (dataType == TYPE_FLOAT) {
            return asFloat() * density;
        }
        if (dataType != TYPE_DIMENSION) {
            throw new IllegalStateException("Expected dimension value, got type 0x" + Integer.toHexString(dataType));
        }
        float value = complexToFloat(data);
        int unit = getComplexUnit(data);
        return switch (unit) {
            case COMPLEX_UNIT_PX -> value;
            case COMPLEX_UNIT_DIP -> value * density;
            case COMPLEX_UNIT_SP -> value * scaledDensity;
            case COMPLEX_UNIT_PT -> value * (density * 160.0f) * (1.0f / 72.0f);
            case COMPLEX_UNIT_IN -> value * (density * 160.0f);
            case COMPLEX_UNIT_MM -> value * (density * 160.0f) * (1.0f / 25.4f);
            default -> throw new IllegalStateException("Unknown dimension unit: " + unit);
        };
    }

    /** Normalizes any color type to 32-bit ARGB {@code 0xAARRGGBB}. */
    public int toArgbColor() {
        return switch (dataType) {
            case TYPE_INT_COLOR_ARGB8, TYPE_INT_COLOR_ARGB4 -> data;
            case TYPE_INT_COLOR_RGB8, TYPE_INT_COLOR_RGB4 -> data | 0xFF000000;
            default -> throw new IllegalStateException("Expected color value, got type 0x" + Integer.toHexString(dataType));
        };
    }

    /** Formats this value into a human-readable string (using {@code pool} for {@link #TYPE_STRING}). */
    public String format(StringPool pool) {
        return switch (dataType) {
            case TYPE_NULL -> data == DATA_NULL_EMPTY ? "@empty" : "@null";
            case TYPE_REFERENCE, TYPE_DYNAMIC_REFERENCE ->
                    data == 0 ? "@null" : String.format("@0x%08x", data);
            case TYPE_ATTRIBUTE, TYPE_DYNAMIC_ATTRIBUTE ->
                    String.format("?0x%08x", data);
            case TYPE_STRING -> {
                String s = pool != null ? pool.getOrNull(data) : null;
                yield s != null ? s : String.format("string#%d", data);
            }
            case TYPE_FLOAT -> Float.toString(asFloat());
            case TYPE_DIMENSION -> {
                int unit = getComplexUnit(data);
                String u = unit >= 0 && unit < DIMENSION_UNITS.length ? DIMENSION_UNITS[unit] : ("?u" + unit);
                yield formatScalar(complexToFloat(data)) + u;
            }
            case TYPE_FRACTION -> {
                int unit = getComplexUnit(data);
                String u = unit >= 0 && unit < FRACTION_UNITS.length ? FRACTION_UNITS[unit] : ("?f" + unit);
                yield formatScalar(complexToFloat(data) * 100.0f) + u;
            }
            case TYPE_INT_DEC -> Integer.toString(data);
            case TYPE_INT_HEX -> String.format("0x%x", data);
            case TYPE_INT_BOOLEAN -> Boolean.toString(data != 0);
            case TYPE_INT_COLOR_ARGB8, TYPE_INT_COLOR_RGB8, TYPE_INT_COLOR_ARGB4, TYPE_INT_COLOR_RGB4 ->
                    String.format("#%08x", toArgbColor());
            default -> String.format("type=0x%02x:0x%08x", dataType, data);
        };
    }

    private static String formatScalar(float v) {
        if (v == (long) v) {
            return Long.toString((long) v);
        }
        return Float.toString(v);
    }
}
