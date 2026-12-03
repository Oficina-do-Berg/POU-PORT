package android.util;

/** Android TypedValue resource value container. */
public class TypedValue {
    public static final int COMPLEX_UNIT_PX = 0;
    public static final int COMPLEX_UNIT_DIP = 1;
    public static final int COMPLEX_UNIT_SP = 2;

    public int type;
    public CharSequence string;
    public int data;
    public int assetCookie;
    public int resourceId;

    public TypedValue() {}
}
