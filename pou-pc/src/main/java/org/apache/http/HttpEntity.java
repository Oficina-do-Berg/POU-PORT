package org.apache.http;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Legacy Apache HTTP entity backed by an in-memory byte buffer. */
public class HttpEntity {
    protected byte[] rawBytes;

    public HttpEntity() {
        this.rawBytes = new byte[0];
    }

    public HttpEntity(byte[] bytes) {
        this.rawBytes = bytes != null ? bytes : new byte[0];
    }

    public InputStream getContent() throws IOException {
        return new ByteArrayInputStream(rawBytes);
    }

    public long getContentLength() {
        return rawBytes.length;
    }

    public byte[] getRawBytes() {
        return rawBytes;
    }
}
