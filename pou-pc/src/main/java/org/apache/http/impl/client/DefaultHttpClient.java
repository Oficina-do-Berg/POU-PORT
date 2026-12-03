package org.apache.http.impl.client;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpUriRequest;

/**
 * Legacy Apache {@link DefaultHttpClient} implemented cleanly on top of Java 21
 * {@link java.net.http.HttpClient} with automatic {@link CookieManager} state and full
 * preservation of manual {@code Cookie} / {@code Set-Cookie} headers used by Pou.
 */
public class DefaultHttpClient implements org.apache.http.client.HttpClient {
    private static final Set<String> RESTRICTED_HEADERS = Set.of(
            "connection", "content-length", "expect", "host", "upgrade");

    private final CookieManager cookieManager;
    private final HttpClient httpClient;

    public DefaultHttpClient() {
        this.cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(15))
                .cookieHandler(cookieManager)
                .build();
    }

    public CookieManager getCookieManager() {
        return cookieManager;
    }

    @Override
    public HttpResponse execute(HttpUriRequest request) throws IOException {
        if (request == null || request.getURI() == null) {
            throw new IOException("HttpUriRequest or URI is null");
        }
        URI uri = request.getURI();
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30));

        for (Header h : request.getAllHeaders()) {
            if (h.getName() == null || h.getValue() == null) {
                continue;
            }
            if (RESTRICTED_HEADERS.contains(h.getName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            builder.header(h.getName(), h.getValue());
        }

        String method = request.getMethod() != null ? request.getMethod().toUpperCase(Locale.ROOT) : "GET";
        if ("POST".equals(method)) {
            HttpEntity reqEntity = request.getEntity();
            byte[] payload = reqEntity != null ? reqEntity.getContent().readAllBytes() : new byte[0];
            builder.POST(HttpRequest.BodyPublishers.ofByteArray(payload));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }

        try {
            java.net.http.HttpResponse<byte[]> resp =
                    httpClient.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());

            List<Header> responseHeaders = new ArrayList<>();
            for (var entry : resp.headers().map().entrySet()) {
                String name = entry.getKey();
                for (String value : entry.getValue()) {
                    responseHeaders.add(new HeaderEntry(name, value));
                }
            }
            HttpEntity responseEntity = new HttpEntity(resp.body());
            return new HttpResponse.BasicImpl(resp.statusCode(), responseHeaders, responseEntity);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request interrupted", e);
        }
    }

    private record HeaderEntry(String name, String value) implements Header {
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
