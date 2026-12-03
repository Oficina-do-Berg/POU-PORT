package org.apache.http.client.methods;

import java.net.URI;
import java.util.List;
import org.apache.http.Header;
import org.apache.http.HttpEntity;

/** Legacy Apache HTTP request interface implemented by {@link HttpGet} and {@link HttpPost}. */
public interface HttpUriRequest {
    void setHeader(String name, String value);
    void removeHeaders(String name);
    String getMethod();
    URI getURI();
    List<Header> getAllHeaders();
    default HttpEntity getEntity() {
        return null;
    }
}
