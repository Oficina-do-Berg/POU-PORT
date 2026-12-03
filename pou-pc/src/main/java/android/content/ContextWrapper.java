package android.content;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.util.concurrent.Executor;
import pou.pc.core.PouRuntimeConfig;

/** Android ContextWrapper delegating to an attachable base {@link Context}. */
public class ContextWrapper extends Context {
    protected Context mBase;

    public ContextWrapper() {
        super();
    }

    public ContextWrapper(Context base) {
        super(base != null ? base.getRuntimeConfig() : PouRuntimeConfig.getDefault());
        this.mBase = base;
    }

    public ContextWrapper(PouRuntimeConfig config) {
        super(config);
    }

    protected void attachBaseContext(Context base) {
        if (mBase == null && base != null) {
            mBase = base;
            setRuntimeConfig(base.getRuntimeConfig());
        }
    }

    public Context getBaseContext() {
        return mBase;
    }

    @Override
    public Context getApplicationContext() {
        return mBase != null ? mBase.getApplicationContext() : super.getApplicationContext();
    }

    @Override
    public String getPackageName() {
        return mBase != null ? mBase.getPackageName() : super.getPackageName();
    }

    @Override
    public String getOpPackageName() {
        return mBase != null ? mBase.getOpPackageName() : super.getOpPackageName();
    }

    @Override
    public PackageManager getPackageManager() {
        return mBase != null ? mBase.getPackageManager() : super.getPackageManager();
    }

    @Override
    public ApplicationInfo getApplicationInfo() {
        return mBase != null ? mBase.getApplicationInfo() : super.getApplicationInfo();
    }

    @Override
    public AssetManager getAssets() {
        return mBase != null ? mBase.getAssets() : super.getAssets();
    }

    @Override
    public Resources getResources() {
        return mBase != null ? mBase.getResources() : super.getResources();
    }

    @Override
    public Resources.Theme getTheme() {
        return mBase != null ? mBase.getTheme() : super.getTheme();
    }

    @Override
    public Drawable getDrawable(int id) {
        return mBase != null ? mBase.getDrawable(id) : super.getDrawable(id);
    }

    @Override
    public int getColor(int id) {
        return mBase != null ? mBase.getColor(id) : super.getColor(id);
    }

    @Override
    public ContentResolver getContentResolver() {
        return mBase != null ? mBase.getContentResolver() : super.getContentResolver();
    }

    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return mBase != null ? mBase.getSharedPreferences(name, mode) : super.getSharedPreferences(name, mode);
    }

    @Override
    public File getFilesDir() {
        return mBase != null ? mBase.getFilesDir() : super.getFilesDir();
    }

    @Override
    public File getCacheDir() {
        return mBase != null ? mBase.getCacheDir() : super.getCacheDir();
    }

    @Override
    public File getDataDir() {
        return mBase != null ? mBase.getDataDir() : super.getDataDir();
    }

    @Override
    public File getExternalFilesDir(String type) {
        return mBase != null ? mBase.getExternalFilesDir(type) : super.getExternalFilesDir(type);
    }

    @Override
    public File[] getExternalFilesDirs(String type) {
        return mBase != null ? mBase.getExternalFilesDirs(type) : super.getExternalFilesDirs(type);
    }

    @Override
    public File getExternalCacheDir() {
        return mBase != null ? mBase.getExternalCacheDir() : super.getExternalCacheDir();
    }

    @Override
    public File[] getExternalCacheDirs() {
        return mBase != null ? mBase.getExternalCacheDirs() : super.getExternalCacheDirs();
    }

    @Override
    public Looper getMainLooper() {
        return mBase != null ? mBase.getMainLooper() : super.getMainLooper();
    }

    @Override
    public Executor getMainExecutor() {
        return mBase != null ? mBase.getMainExecutor() : super.getMainExecutor();
    }

    @Override
    public Object getSystemService(String name) {
        return mBase != null ? mBase.getSystemService(name) : super.getSystemService(name);
    }

    @Override
    public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter,
                                   String broadcastPermission, Handler scheduler, int flags) {
        return mBase != null
                ? mBase.registerReceiver(receiver, filter, broadcastPermission, scheduler, flags)
                : super.registerReceiver(receiver, filter, broadcastPermission, scheduler, flags);
    }

    @Override
    public void unregisterReceiver(BroadcastReceiver receiver) {
        if (mBase != null) {
            mBase.unregisterReceiver(receiver);
        } else {
            super.unregisterReceiver(receiver);
        }
    }

    @Override
    public void startActivity(Intent intent, Bundle options) {
        if (mBase != null) {
            mBase.startActivity(intent, options);
        } else {
            super.startActivity(intent, options);
        }
    }
}
