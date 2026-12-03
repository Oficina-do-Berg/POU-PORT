package org.apache.http.client.methods;

import org.apache.http.HttpEntity;

/** Legacy Apache HTTP POST request carrying an optional {@link HttpEntity} payload. */
public class HttpPost extends AbstractHttpRequest {
    private HttpEntity entity;

    public HttpPost() {
        super(null);
    }

    public HttpPost(String uri) {
        super(uri);
    }

    @Override
    public String getMethod() {
        return "POST";
    }

    public void setEntity(HttpEntity entity) {
        this.entity = entity;
    }

    @Override
    public HttpEntity getEntity() {
        return entity;
    }
}
