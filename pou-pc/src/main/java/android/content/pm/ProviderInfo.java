package android.content.pm;

import android.content.res.XmlResourceParser;
import android.os.Bundle;

/** Android ProviderInfo metadata for {@code me.pou.app.provider}. */
public class ProviderInfo {
    public String authority = "me.pou.app.provider";
    public String packageName = "me.pou.app";
    public boolean grantUriPermissions = true;
    public boolean exported = false;
    public Bundle metaData = new Bundle();

    public ProviderInfo() {}

    public XmlResourceParser loadXmlMetaData(PackageManager pm, String name) {
        return new XmlResourceParser();
    }
}
