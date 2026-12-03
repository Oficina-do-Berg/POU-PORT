package android.net;

import android.os.Parcelable;
import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

/**
 * Android Uri shim supporting {@link #fromFile(File)}, {@link #parse(String)},
 * {@link #fromParts(String, String, String)}, and {@link Builder}.
 */
public class Uri implements Parcelable {

    public static final class Builder {
        private String scheme;
        private String authority;
        private final StringBuilder path = new StringBuilder();

        public Builder() {}

        public Builder scheme(String scheme) {
            this.scheme = scheme;
            return this;
        }

        public Builder authority(String authority) {
            this.authority = authority;
            return this;
        }

        public Builder appendPath(String newSegment) {
            if (newSegment != null && !newSegment.isEmpty()) {
                if (path.length() == 0 || path.charAt(path.length() - 1) != '/') {
                    path.append('/');
                }
                path.append(newSegment.startsWith("/") ? newSegment.substring(1) : newSegment);
            }
            return this;
        }

        public Uri build() {
            StringBuilder sb = new StringBuilder();
            if (scheme != null && !scheme.isEmpty()) {
                sb.append(scheme).append(':');
            }
            if (authority != null) {
                sb.append("//").append(authority);
            }
            sb.append(path);
            return new Uri(sb.toString(), scheme, authority, path.toString());
        }
    }

    private final String raw;
    private final String scheme;
    private final String authority;
    private final String path;

    public Uri() {
        this("", null, null, null);
    }

    private Uri(String raw, String scheme, String authority, String path) {
        this.raw = raw != null ? raw : "";
        this.scheme = scheme;
        this.authority = authority;
        this.path = path;
    }

    public static Uri fromFile(File file) {
        if (file == null) {
            throw new NullPointerException("file");
        }
        URI javaUri = file.toURI();
        return new Uri(javaUri.toString(), "file", "", file.getPath());
    }

    public static Uri parse(String uriString) {
        if (uriString == null) {
            throw new NullPointerException("uriString");
        }
        try {
            URI u = new URI(uriString);
            return new Uri(uriString, u.getScheme(), u.getAuthority(), u.getPath());
        } catch (URISyntaxException e) {
            int colon = uriString.indexOf(':');
            String sch = colon > 0 ? uriString.substring(0, colon) : null;
            return new Uri(uriString, sch, null, uriString);
        }
    }

    public static Uri fromParts(String scheme, String ssp, String fragment) {
        StringBuilder sb = new StringBuilder();
        if (scheme != null) {
            sb.append(scheme).append(':');
        }
        if (ssp != null) {
            sb.append(ssp);
        }
        if (fragment != null) {
            sb.append('#').append(fragment);
        }
        return new Uri(sb.toString(), scheme, null, ssp);
    }

    public String getScheme() {
        return scheme;
    }

    public String getAuthority() {
        return authority;
    }

    public String getPath() {
        return path;
    }

    public String getQueryParameter(String key) {
        int q = raw.indexOf('?');
        if (q < 0 || key == null) {
            return null;
        }
        String query = raw.substring(q + 1);
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            if (key.equals(k)) {
                return eq >= 0 ? pair.substring(eq + 1) : "";
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return raw;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Uri other && Objects.equals(this.raw, other.raw);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(raw);
    }
}
