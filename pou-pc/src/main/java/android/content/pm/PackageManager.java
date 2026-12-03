package android.content.pm;

import android.content.Intent;
import android.os.Bundle;

/**
 * Android PackageManager reporting Pou's package metadata ({@code me.pou.app}, 290, 1.4.141)
 * and desktop hardware capabilities.
 */
public class PackageManager {
    public static final int PERMISSION_GRANTED = 0;
    public static final int PERMISSION_DENIED = -1;

    public static class NameNotFoundException extends Exception {
        public NameNotFoundException() {
            super();
        }

        public NameNotFoundException(String name) {
            super(name);
        }
    }

    public PackageInfo getPackageInfo(String packageName, int flags) throws NameNotFoundException {
        if ("me.pou.app".equals(packageName)) {
            return new PackageInfo();
        }
        throw new NameNotFoundException("Package not installed: " + packageName);
    }

    public boolean hasSystemFeature(String name) {
        if ("android.hardware.microphone".equals(name) || "android.hardware.wifi".equals(name)) {
            return true;
        }
        return false;
    }

    public Intent getLaunchIntentForPackage(String packageName) {
        if ("me.pou.app".equals(packageName)) {
            Intent intent = new Intent("android.intent.action.MAIN");
            intent.setPackageName(packageName);
            return intent;
        }
        // Other packages (e.g. "me.pou.app3d") are not installed on desktop
        return null;
    }

    public String[] getPackagesForUid(int uid) {
        return new String[] { "me.pou.app" };
    }

    public ProviderInfo resolveContentProvider(String name, int flags) {
        if ("me.pou.app.provider".equals(name)) {
            ProviderInfo info = new ProviderInfo();
            info.metaData = new Bundle();
            info.metaData.putInt("android.support.FILE_PROVIDER_PATHS", 0x7f110004);
            return info;
        }
        return null;
    }
}
