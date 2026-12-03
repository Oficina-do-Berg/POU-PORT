package android.os;

/** Android Bundle storing saved instance state or Intent extras. */
public final class Bundle extends BaseBundle implements Parcelable {
    public Bundle() {}

    public Bundle(int capacity) {}

    public Bundle(Bundle b) {
        if (b != null) {
            this.map.putAll(b.map);
        }
    }
}
