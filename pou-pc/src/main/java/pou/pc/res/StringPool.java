package pou.pc.res;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Decoder for Android {@code ResStringPool_header} (chunk type {@code 0x0001}).
 * Supports both UTF-8 ({@code UTF8_FLAG = 0x0100}) and UTF-16LE string pools,
 * including 1- and 2-unit length prefixes.
 */
public final class StringPool {
    public static final int CHUNK_TYPE = 0x0001;
    public static final int SORTED_FLAG = 1;
    public static final int UTF8_FLAG = 1 << 8;

    private final String[] strings;
    private final int flags;

    private StringPool(String[] strings, int flags) {
        this.strings = strings;
        this.flags = flags;
    }

    /**
     * Parses a string pool chunk starting at {@code chunkOffset} inside {@code buf}.
     * {@code buf} must use {@link java.nio.ByteOrder#LITTLE_ENDIAN}.
     */
    public static StringPool parse(ByteBuffer buf, int chunkOffset) {
        int type = buf.getShort(chunkOffset) & 0xFFFF;
        if (type != CHUNK_TYPE) {
            throw new IllegalArgumentException(
                    String.format("Expected StringPool chunk 0x0001, got 0x%04x at %d", type, chunkOffset));
        }
        int headerSize = buf.getShort(chunkOffset + 2) & 0xFFFF;
        int stringCount = buf.getInt(chunkOffset + 8);
        int flags = buf.getInt(chunkOffset + 16);
        int stringsStart = buf.getInt(chunkOffset + 20);
        boolean utf8 = (flags & UTF8_FLAG) != 0;

        String[] strings = new String[stringCount];
        int offsetsBase = chunkOffset + headerSize;
        int dataBase = chunkOffset + stringsStart;

        for (int i = 0; i < stringCount; i++) {
            int strOffset = buf.getInt(offsetsBase + i * 4);
            int p = dataBase + strOffset;
            strings[i] = utf8 ? readUtf8String(buf, p) : readUtf16String(buf, p);
        }
        return new StringPool(strings, flags);
    }

    private static String readUtf8String(ByteBuffer buf, int pos) {
        // First length is UTF-16 code unit count (skipped), second is UTF-8 byte count.
        int[] cursor = {pos};
        readLength8(buf, cursor);
        int byteLen = readLength8(buf, cursor);
        byte[] bytes = new byte[byteLen];
        for (int i = 0; i < byteLen; i++) {
            bytes[i] = buf.get(cursor[0] + i);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static int readLength8(ByteBuffer buf, int[] cursor) {
        int b0 = buf.get(cursor[0]++) & 0xFF;
        if ((b0 & 0x80) == 0) {
            return b0;
        }
        int b1 = buf.get(cursor[0]++) & 0xFF;
        return ((b0 & 0x7F) << 8) | b1;
    }

    private static String readUtf16String(ByteBuffer buf, int pos) {
        int u16Len = buf.getShort(pos) & 0xFFFF;
        pos += 2;
        if ((u16Len & 0x8000) != 0) {
            int low = buf.getShort(pos) & 0xFFFF;
            pos += 2;
            u16Len = ((u16Len & 0x7FFF) << 16) | low;
        }
        byte[] bytes = new byte[u16Len * 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = buf.get(pos + i);
        }
        return new String(bytes, StandardCharsets.UTF_16LE);
    }

    public int size() {
        return strings.length;
    }

    public boolean isUtf8() {
        return (flags & UTF8_FLAG) != 0;
    }

    public boolean isSorted() {
        return (flags & SORTED_FLAG) != 0;
    }

    /** Returns the string at {@code index}, or {@code null} if {@code index < 0}. */
    public String get(int index) {
        if (index < 0) {
            return null;
        }
        if (index >= strings.length) {
            throw new IndexOutOfBoundsException("StringPool index " + index + " >= " + strings.length);
        }
        return strings[index];
    }

    /** Returns the string at {@code index}, or {@code null} if out of bounds. */
    public String getOrNull(int index) {
        return (index >= 0 && index < strings.length) ? strings[index] : null;
    }
}
