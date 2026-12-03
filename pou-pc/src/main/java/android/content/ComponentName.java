package android.content;

/** Minimal Android ComponentName shim. */
public final class ComponentName {
    private final String packageName;
    private final String className;

    public ComponentName() {
        this("me.pou.app", "");
    }

    public ComponentName(String pkg, String cls) {
        this.packageName = pkg != null ? pkg : "";
        this.className = cls != null ? cls : "";
    }

    public String getPackageName() {
        return packageName;
    }

    public String getClassName() {
        return className;
    }
}
