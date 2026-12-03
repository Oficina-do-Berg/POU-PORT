package android.content;

import android.net.Uri;
import android.os.Bundle;
import android.os.Parcelable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Android Intent container carrying action, component/package, data URI, MIME type,
 * flags, and typed extras.
 */
public class Intent implements Parcelable {
    public static final String ACTION_VIEW = "android.intent.action.VIEW";
    public static final String ACTION_SEND = "android.intent.action.SEND";
    public static final String ACTION_MAIN = "android.intent.action.MAIN";
    public static final String EXTRA_STREAM = "android.intent.extra.STREAM";
    public static final int FLAG_ACTIVITY_NEW_TASK = 0x10000000;
    public static final int FLAG_GRANT_READ_URI_PERMISSION = 0x00000001;

    private String action;
    private String type;
    private String packageName;
    private Uri data;
    private Class<?> componentClass;
    private int flags;
    private final Map<String, Object> extras = new LinkedHashMap<>();

    public Intent() {}

    public Intent(String action) {
        this.action = action;
    }

    public Intent(String action, Uri uri) {
        this.action = action;
        this.data = uri;
    }

    public Intent(Context packageContext, Class<?> cls) {
        this.packageName = packageContext != null ? packageContext.getPackageName() : null;
        this.componentClass = cls;
    }

    public static Intent createChooser(Intent target, CharSequence title) {
        Intent chooser = new Intent("android.intent.action.CHOOSER");
        chooser.putExtra("android.intent.extra.INTENT", target);
        if (title != null) {
            chooser.putExtra("android.intent.extra.TITLE", title.toString());
        }
        return chooser;
    }

    public String getAction() {
        return action;
    }

    public Intent setAction(String action) {
        this.action = action;
        return this;
    }

    public String getType() {
        return type;
    }

    public Intent setType(String type) {
        this.type = type;
        return this;
    }

    public Uri getData() {
        return data;
    }

    public Intent setData(Uri data) {
        this.data = data;
        return this;
    }

    public String getPackage() {
        return packageName;
    }

    public Intent setPackageName(String packageName) {
        this.packageName = packageName;
        return this;
    }

    public Class<?> getComponentClass() {
        return componentClass;
    }

    public int getFlags() {
        return flags;
    }

    public Intent setFlags(int flags) {
        this.flags = flags;
        return this;
    }

    public Intent addFlags(int flags) {
        this.flags |= flags;
        return this;
    }

    public Intent putExtra(String name, int value) {
        extras.put(name, value);
        return this;
    }

    public Intent putExtra(String name, String value) {
        extras.put(name, value);
        return this;
    }

    public Intent putExtra(String name, Parcelable value) {
        extras.put(name, value);
        return this;
    }

    public Intent putExtras(Bundle extras) {
        return this;
    }

    public int getIntExtra(String name, int defaultValue) {
        Object v = extras.get(name);
        return v instanceof Number n ? n.intValue() : defaultValue;
    }

    public String getStringExtra(String name) {
        Object v = extras.get(name);
        return v instanceof String s ? s : null;
    }

    public Parcelable getParcelableExtra(String name) {
        Object v = extras.get(name);
        return v instanceof Parcelable p ? p : null;
    }
}
