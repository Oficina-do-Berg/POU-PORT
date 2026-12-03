package android.util;

/** Android DisplayMetrics screen geometry descriptor. */
public class DisplayMetrics {
    public int widthPixels;
    public int heightPixels;
    public float density;
    public float scaledDensity;
    public int densityDpi;
    public float xdpi;
    public float ydpi;

    public DisplayMetrics() {}

    public void setTo(DisplayMetrics o) {
        if (o != null) {
            this.widthPixels = o.widthPixels;
            this.heightPixels = o.heightPixels;
            this.density = o.density;
            this.scaledDensity = o.scaledDensity;
            this.densityDpi = o.densityDpi;
            this.xdpi = o.xdpi;
            this.ydpi = o.ydpi;
        }
    }
}
