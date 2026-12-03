package android.util;

import java.nio.charset.StandardCharsets;

/**
 * Android-compatible Base64 encoder/decoder supporting {@link #DEFAULT},
 * {@link #NO_PADDING}, {@link #NO_WRAP}, {@link #CRLF}, and {@link #URL_SAFE}.
 */
public class Base64 {
    public static final int DEFAULT = 0;
    public static final int NO_PADDING = 1;
    public static final int NO_WRAP = 2;
    public static final int CRLF = 4;
    public static final int URL_SAFE = 8;
    public static final int NO_CLOSE = 16;

    public static byte[] decode(String str, int flags) {
        if (str == null) {
            throw new IllegalArgumentException("Input string is null");
        }
        return decode(str.getBytes(StandardCharsets.US_ASCII), flags);
    }

    public static byte[] decode(byte[] input, int flags) {
        if (input == null) {
            throw new IllegalArgumentException("Input byte[] is null");
        }
        // Android's Base64 decoder ignores ASCII whitespace anywhere in input.
        StringBuilder cleaned = new StringBuilder(input.length);
        for (byte b : input) {
            char c = (char) (b & 0xFF);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                continue;
            }
            if ((flags & URL_SAFE) != 0) {
                if (c == '+') c = '-';
                else if (c == '/') c = '_';
            }
            cleaned.append(c);
        }
        java.util.Base64.Decoder decoder = (flags & URL_SAFE) != 0
                ? java.util.Base64.getUrlDecoder()
                : java.util.Base64.getDecoder();
        return decoder.decode(cleaned.toString());
    }

    public static String encodeToString(byte[] input, int flags) {
        if (input == null) {
            throw new IllegalArgumentException("Input byte[] is null");
        }
        java.util.Base64.Encoder encoder = (flags & URL_SAFE) != 0
                ? java.util.Base64.getUrlEncoder()
                : java.util.Base64.getEncoder();
        if ((flags & NO_PADDING) != 0) {
            encoder = encoder.withoutPadding();
        }
        String raw = encoder.encodeToString(input);
        if ((flags & NO_WRAP) != 0 || raw.isEmpty()) {
            return raw;
        }
        String sep = (flags & CRLF) != 0 ? "\r\n" : "\n";
        StringBuilder wrapped = new StringBuilder(raw.length() + (raw.length() / 76) * 2 + 2);
        for (int i = 0; i < raw.length(); i += 76) {
            int end = Math.min(raw.length(), i + 76);
            wrapped.append(raw, i, end).append(sep);
        }
        return wrapped.toString();
    }
}
