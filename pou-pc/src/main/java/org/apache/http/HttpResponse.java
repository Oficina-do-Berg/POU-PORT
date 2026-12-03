package org.apache.http;

import java.util.ArrayList;
import java.util.List;

/** Legacy Apache HTTP Response interface with default in-memory implementation. */
public interface HttpResponse {
    Header[] getHeaders(String name);
    HttpEntity getEntity();

    /** Default concrete implementation backed by {@link java.net.http.HttpResponse}. */
    final class BasicImpl implements HttpResponse {
        private final int statusCode;
        private final List<Header> headers;
        private final HttpEntity entity;

        public BasicImpl(int statusCode, List<Header> headers, HttpEntity entity) {
            this.statusCode = statusCode;
            this.headers = headers != null ? headers : List.of();
            this.entity = entity;
        }

        public int getStatusCode() {
            return statusCode;
        }

        @Override
        public Header[] getHeaders(String name) {
            if (name == null) {
                return new Header[0];
            }
            List<Header> matches = new ArrayList<>();
            for (Header h : headers) {
                if (name.equalsIgnoreCase(h.getName())) {
                    matches.add(h);
                }
            }
            return matches.toArray(new Header[0]);
        }

        @Override
        public HttpEntity getEntity() {
            return entity;
        }
    }
}
