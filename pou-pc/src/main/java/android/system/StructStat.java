package android.system;

/** Android StructStat file metadata shim. */
public final class StructStat {
    public int st_mode;

    public StructStat() {}

    public StructStat(int mode) {
        this.st_mode = mode;
    }
}
