package org.apache.http.client.methods;

/** Legacy Apache HTTP GET request. */
public class HttpGet extends AbstractHttpRequest {
    public HttpGet() {
        super(null);
    }

    public HttpGet(String uri) {
        super(uri);
    }

    @Override
    public String getMethod() {
        return "GET";
    }
}
