package android.content;

import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.hardware.SensorManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.LayoutInflater;
import android.view.WindowManager;
import java.io.File;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import pou.pc.core.PouRuntimeConfig;

/**
 * Android Context base class wired to {@link PouRuntimeConfig} for isolated PC storage,
 * resources, preferences, system services, and desktop UI dispatch.
 */
public class Context {
    public static final String POWER_SERVICE = "power";
    public static final String WINDOW_SERVICE = "window";
    public static final String SENSOR_SERVICE = "sensor";
    public static final String WIFI_SERVICE = "wifi";
    public static final String ALARM_SERVICE = "alarm";
    public static final String NOTIFICATION_SERVICE = "notification";
    public static final String LAYOUT_INFLATER_SERVICE = "layout_inflater";
    public static final String APP_OPS_SERVICE = "appops";

    private PouRuntimeConfig runtimeConfig;
    private Resources resources;
    private AssetManager assetManager;
    private ContentResolver contentResolver;
    private PackageManager packageManager;
    private ApplicationInfo applicationInfo;

    private final Map<String, Object> serviceCache = new ConcurrentHashMap<>();
    private final Map<BroadcastReceiver, IntentFilter> registeredReceivers = new ConcurrentHashMap<>();

    public Context() {
        this(PouRuntimeConfig.getDefault());
    }

    public Context(PouRuntimeConfig runtimeConfig) {
        this.runtimeConfig = Objects.requireNonNull(runtimeConfig, "runtimeConfig");
    }

    public PouRuntimeConfig getRuntimeConfig() {
        return runtimeConfig;
    }

    public void setRuntimeConfig(PouRuntimeConfig runtimeConfig) {
        this.runtimeConfig = Objects.requireNonNull(runtimeConfig, "runtimeConfig");
        this.assetManager = null;
        this.resources = null;
        this.serviceCache.clear();
    }

    public Context getApplicationContext() {
        return this;
    }

    public String getPackageName() {
        return "me.pou.app";
    }

    public String getOpPackageName() {
        return getPackageName();
    }

    public PackageManager getPackageManager() {
        if (packageManager == null) {
            packageManager = new PackageManager();
        }
        return packageManager;
    }

    public ApplicationInfo getApplicationInfo() {
        if (applicationInfo == null) {
            applicationInfo = new ApplicationInfo();
        }
        return applicationInfo;
    }

    public AssetManager getAssets() {
        if (assetManager == null) {
            assetManager = new AssetManager(runtimeConfig);
        }
        return assetManager;
    }

    public Resources getResources() {
        if (resources == null) {
            resources = new Resources(runtimeConfig, getAssets());
        }
        return resources;
    }

    public Resources.Theme getTheme() {
        return getResources().getTheme();
    }

    public String getString(int resId) {
        return getResources().getString(resId);
    }

    public Drawable getDrawable(int id) {
        return getResources().getDrawable(id);
    }

    public int getColor(int id) {
        return getResources().getColor(id);
    }

    public ContentResolver getContentResolver() {
        if (contentResolver == null) {
            contentResolver = new ContentResolver();
        }
        return contentResolver;
    }

    public SharedPreferences getSharedPreferences(String name, int mode) {
        return runtimeConfig.getPreferencesRegistry().getSharedPreferences(name);
    }

    public File getFilesDir() {
        return runtimeConfig.getFilesDir().toFile();
    }

    public File getCacheDir() {
        return runtimeConfig.getCacheDir().toFile();
    }

    public File getDataDir() {
        return runtimeConfig.getDataDir().toFile();
    }

    public File getExternalFilesDir(String type) {
        return runtimeConfig.getExternalFilesDir(type).toFile();
    }

    public File[] getExternalFilesDirs(String type) {
        return new File[] { getExternalFilesDir(type) };
    }

    public File getExternalCacheDir() {
        return runtimeConfig.getExternalCacheDir().toFile();
    }

    public File[] getExternalCacheDirs() {
        return new File[] { getExternalCacheDir() };
    }

    public Looper getMainLooper() {
        return Looper.getMainLooper();
    }

    public Executor getMainExecutor() {
        return runtimeConfig::postToUiThread;
    }

    public boolean isRestricted() {
        return false;
    }

    public Context createDeviceProtectedStorageContext() {
        return this;
    }

    public Context createConfigurationContext(Configuration overrideConfiguration) {
        Context copy = new Context(runtimeConfig);
        if (overrideConfiguration != null) {
            copy.getResources().updateConfiguration(overrideConfiguration, null);
        }
        return copy;
    }

    public int checkPermission(String permission, int pid, int uid) {
        return PackageManager.PERMISSION_GRANTED;
    }

    public Object getSystemService(String name) {
        if (name == null) {
            return null;
        }
        return serviceCache.computeIfAbsent(name, key -> switch (key) {
            case POWER_SERVICE -> new PowerManager();
            case WINDOW_SERVICE -> new WindowManager.StubImpl(runtimeConfig);
            case SENSOR_SERVICE -> new SensorManager(runtimeConfig.getTiltController());
            case WIFI_SERVICE -> new WifiManager();
            case ALARM_SERVICE -> new AlarmManager();
            case NOTIFICATION_SERVICE -> new NotificationManager();
            case LAYOUT_INFLATER_SERVICE -> LayoutInflater.from(this);
            case APP_OPS_SERVICE -> new AppOpsManager();
            default -> null;
        });
    }

    @SuppressWarnings("unchecked")
    public <T> T getSystemService(Class<T> serviceClass) {
        if (serviceClass == null) {
            return null;
        }
        String key = serviceClass.getName();
        if (serviceClass == WindowManager.class) key = WINDOW_SERVICE;
        else if (serviceClass == SensorManager.class) key = SENSOR_SERVICE;
        else if (serviceClass == WifiManager.class) key = WIFI_SERVICE;
        else if (serviceClass == PowerManager.class) key = POWER_SERVICE;
        else if (serviceClass == NotificationManager.class) key = NOTIFICATION_SERVICE;
        else if (serviceClass == AlarmManager.class) key = ALARM_SERVICE;
        else if (serviceClass == LayoutInflater.class) key = LAYOUT_INFLATER_SERVICE;
        else if (serviceClass == AppOpsManager.class) key = APP_OPS_SERVICE;
        Object svc = getSystemService(key);
        return serviceClass.isInstance(svc) ? (T) svc : null;
    }

    public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter) {
        return registerReceiver(receiver, filter, null, null);
    }

    public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter,
                                   String broadcastPermission, Handler scheduler) {
        if (receiver != null) {
            registeredReceivers.put(receiver, filter != null ? filter : new IntentFilter());
        }
        return null;
    }

    public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter,
                                   String broadcastPermission, Handler scheduler, int flags) {
        return registerReceiver(receiver, filter, broadcastPermission, scheduler);
    }

    public void unregisterReceiver(BroadcastReceiver receiver) {
        if (receiver != null) {
            registeredReceivers.remove(receiver);
        }
    }

    public void startActivity(Intent intent) {
        runtimeConfig.notifyStartActivity(intent);
    }

    public void startActivity(Intent intent, Bundle options) {
        startActivity(intent);
    }

    public void startActivities(Intent[] intents, Bundle options) {
        if (intents != null) {
            for (Intent intent : intents) {
                startActivity(intent);
            }
        }
    }

    public ComponentName startService(Intent service) {
        return new ComponentName(getPackageName(), service != null && service.getComponentClass() != null
                ? service.getComponentClass().getName() : "");
    }

    public ComponentName startForegroundService(Intent service) {
        return startService(service);
    }
}
