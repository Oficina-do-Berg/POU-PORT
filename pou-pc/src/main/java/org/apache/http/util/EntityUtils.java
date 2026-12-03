package org.apache.http.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.apache.http.HttpEntity;

/** Legacy Apache EntityUtils helper converting {@link HttpEntity} streams to String or byte[]. */
public final class EntityUtils {
    private EntityUtils() {}

    public static byte[] toByteArray(HttpEntity entity) throws IOException {
        if (entity == null) {
            return null;
        }
        try (InputStream is = entity.getContent()) {
            return is != null ? is.readAllBytes() : new byte[0];
        }
    }

    public static String toString(HttpEntity entity) throws IOException {
        return toString(entity, StandardCharsets.UTF_8);
    }

    public static String toString(HttpEntity entity, String defaultCharset) throws IOException {
        Charset cs = defaultCharset != null ? Charset.forName(defaultCharset) : StandardCharsets.UTF_8;
        return toString(entity, cs);
    }

    public static String toString(HttpEntity entity, Charset defaultCharset) throws IOException {
        if (entity == null) {
            return null;
        }
        byte[] data = toByteArray(entity);
        return data != null ? new String(data, defaultCharset != null ? defaultCharset : StandardCharsets.UTF_8) : "";
    }
}
