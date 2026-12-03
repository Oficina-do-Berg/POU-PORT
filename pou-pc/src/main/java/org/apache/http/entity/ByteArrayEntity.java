package org.apache.http.entity;

import org.apache.http.HttpEntity;

/** Legacy Apache HTTP ByteArrayEntity wrapping a payload byte array. */
public class ByteArrayEntity extends HttpEntity {
    public ByteArrayEntity() {
        super(new byte[0]);
    }

    public ByteArrayEntity(byte[] b) {
        super(b);
    }
}
