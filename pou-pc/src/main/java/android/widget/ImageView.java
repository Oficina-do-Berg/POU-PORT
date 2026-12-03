package android.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;

/** Android ImageView holding a {@link Bitmap} rendered in Swing dialogs (e.g. login captcha). */
public class ImageView extends View {
    private volatile Bitmap bitmap;
    private Runnable bitmapChangeListener;

    public ImageView() {
        super();
    }

    public ImageView(Context context) {
        super(context);
    }

    public void setImageBitmap(Bitmap bm) {
        this.bitmap = bm;
        Runnable listener = this.bitmapChangeListener;
        if (listener != null) {
            listener.run();
        }
    }

    public Bitmap getImageBitmap() {
        return bitmap;
    }

    public void setBitmapChangeListener(Runnable listener) {
        this.bitmapChangeListener = listener;
    }
}
