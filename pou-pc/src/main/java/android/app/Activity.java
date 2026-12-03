package android.app;

import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;
import java.util.Arrays;
import javax.swing.SwingUtilities;
import pou.pc.core.PouRuntimeConfig;

/**
 * Android Activity lifecycle host implementing desktop UI dispatch, window/display management,
 * content view binding, runtime orientation updates, key/back handling, and permission callbacks.
 */
public class Activity extends ContextThemeWrapper {
    private final Window window;
    private WindowManager windowManager;
    private final OnBackInvokedDispatcher.StubImpl backDispatcher = new OnBackInvokedDispatcher.StubImpl();
    private Application application;
    private Intent intent = new Intent("android.intent.action.MAIN");
    private View contentView;
    private int requestedOrientation = 1;
    private int volumeControlStream = 3;
    private boolean finishing;
    private boolean destroyed;

    public Activity() {
        super();
        PouRuntimeConfig cfg = getRuntimeConfig();
        this.window = new Window(this);
        this.windowManager = new WindowManager.StubImpl(cfg);
    }

    @Override
    public void attachBaseContext(Context newBase) {
        super.attachBaseContext(newBase);
        this.windowManager = new WindowManager.StubImpl(getRuntimeConfig());
    }

    public Application getApplication() {
        if (application == null) {
            application = new Application(getApplicationContext());
        }
        return application;
    }

    public Intent getIntent() {
        return intent;
    }

    public void setIntent(Intent newIntent) {
        this.intent = newIntent != null ? newIntent : new Intent();
    }

    public Window getWindow() {
        return window;
    }

    public WindowManager getWindowManager() {
        return windowManager;
    }

    public OnBackInvokedDispatcher getOnBackInvokedDispatcher() {
        return backDispatcher;
    }

    public void onCreate(Bundle savedInstanceState) {
        destroyed = false;
        finishing = false;
    }

    public void onResume() {}

    public void onPause() {}

    public void onStop() {}

    public void onDestroy() {
        destroyed = true;
    }

    public void onConfigurationChanged(Configuration newConfig) {
        if (newConfig != null) {
            getResources().updateConfiguration(newConfig, null);
        }
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (backDispatcher.dispatchBackInvoked()) {
                return true;
            }
            finish();
            return true;
        }
        return false;
    }

    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {}

    public void onActivityResult(int requestCode, int resultCode, Intent data) {}

    public void setContentView(View view) {
        this.contentView = view;
        if (view != null) {
            this.window.setDecorView(view);
        }
    }

    public View getContentView() {
        return contentView;
    }

    public void setRequestedOrientation(int requestedOrientation) {
        this.requestedOrientation = requestedOrientation;
        getRuntimeConfig().notifyOrientationRequested(requestedOrientation);
    }

    public int getRequestedOrientation() {
        return requestedOrientation;
    }

    public void setVolumeControlStream(int streamType) {
        this.volumeControlStream = streamType;
    }

    public int getVolumeControlStream() {
        return volumeControlStream;
    }

    public void overridePendingTransition(int enterAnim, int exitAnim) {}

    public void runOnUiThread(Runnable action) {
        if (action == null) {
            return;
        }
        PouRuntimeConfig cfg = getRuntimeConfig();
        if (cfg.isUseSwingUi() && SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            cfg.postToUiThread(action);
        }
    }

    public void finish() {
        finishing = true;
        getRuntimeConfig().notifyFinish();
    }

    public void finishAffinity() {
        finish();
    }

    public boolean isFinishing() {
        return finishing;
    }

    public boolean isDestroyed() {
        return destroyed;
    }

    public void recreate() {
        onDestroy();
        onCreate(null);
    }

    public boolean moveTaskToBack(boolean nonRoot) {
        return true;
    }

    public void startActivityForResult(Intent intent, int requestCode) {
        startActivityForResult(intent, requestCode, null);
    }

    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        startActivity(intent, options);
    }

    public void startIntentSenderForResult(
            IntentSender intent,
            int requestCode,
            Intent fillInIntent,
            int flagsMask,
            int flagsValues,
            int extraFlags,
            Bundle options) {}

    public void requestPermissions(String[] permissions, int requestCode) {
        String[] perms = permissions != null ? permissions : new String[0];
        int[] grants = new int[perms.length];
        Arrays.fill(grants, PackageManager.PERMISSION_GRANTED);
        runOnUiThread(() -> onRequestPermissionsResult(requestCode, perms, grants));
    }
}
