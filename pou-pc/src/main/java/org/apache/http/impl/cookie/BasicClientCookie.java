package org.apache.http.impl.cookie;

import java.util.Date;

/** Legacy Apache BasicClientCookie holder matching Section 2.3 descriptors. */
public class BasicClientCookie {
    private String name;
    private String value;
    private String domain;
    private String path;
    private Date expiryDate;
    private boolean secure;

    public BasicClientCookie() {}

    public BasicClientCookie(String name, String value) {
        this.name = name;
        this.value = value;
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public Date getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(Date expiryDate) {
        this.expiryDate = expiryDate;
    }

    public boolean isSecure() {
        return secure;
    }

    public void setSecure(boolean secure) {
        this.secure = secure;
    }
}
