package org.apache.http.client;

import java.io.IOException;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpUriRequest;

/** Legacy Apache HttpClient interface. */
public interface HttpClient {
    HttpResponse execute(HttpUriRequest request) throws IOException;
}
