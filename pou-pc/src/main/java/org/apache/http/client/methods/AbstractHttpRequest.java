package org.apache.http.client.methods;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.http.Header;

/** Shared base implementation for {@link HttpGet} and {@link HttpPost}. */
abstract class AbstractHttpRequest implements HttpUriRequest {
    private final URI uri;
    private final List<Header> headers = new ArrayList<>();

    protected AbstractHttpRequest(String uri) {
        this.uri = uri != null ? URI.create(uri) : null;
    }

    @Override
    public URI getURI() {
        return uri;
    }

    @Override
    public synchronized void setHeader(String name, String value) {
        if (name == null) {
            return;
        }
        removeHeaders(name);
        headers.add(new SimpleHeader(name, value));
    }

    @Override
    public synchronized void removeHeaders(String name) {
        if (name == null) {
            return;
        }
        headers.removeIf(h -> name.equalsIgnoreCase(h.getName()));
    }

    @Override
    public synchronized List<Header> getAllHeaders() {
        return Collections.unmodifiableList(new ArrayList<>(headers));
    }

    record SimpleHeader(String name, String value) implements Header {
        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getValue() {
            return value;
        }
    }
}
