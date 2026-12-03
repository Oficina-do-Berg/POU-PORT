package android.app;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import javax.swing.JDialog;
import pou.pc.core.DialogSwingBridge;

/**
 * Android AlertDialog and {@link Builder} wired to {@link DialogSwingBridge} so both standard
 * message/button alerts and Pou's inflated custom {@code dialog_*.xml} layouts render as live
 * interactive Swing dialogs with working keyboard input and click callbacks.
 */
public class AlertDialog extends Dialog {

    public static class Builder {
        private final Context context;
        private final int themeResId;
        private CharSequence title;
        private CharSequence message;
        private View contentView;
        private boolean cancelable = true;
        private CharSequence positiveText;
        private DialogInterface.OnClickListener positiveListener;
        private CharSequence negativeText;
        private DialogInterface.OnClickListener negativeListener;
        private CharSequence neutralText;
        private DialogInterface.OnClickListener neutralListener;

        public Builder() {
            this(null, 0);
        }

        public Builder(Context context) {
            this(context, 0);
        }

        public Builder(Context context, int themeResId) {
            this.context = context;
            this.themeResId = themeResId;
        }

        public int getThemeResId() {
            return themeResId;
        }

        public Builder setTitle(int titleId) {
            this.title = context != null ? context.getString(titleId) : "";
            return this;
        }

        public Builder setTitle(CharSequence title) {
            this.title = title;
            return this;
        }

        public Builder setMessage(int messageId) {
            this.message = context != null ? context.getString(messageId) : "";
            return this;
        }

        public Builder setMessage(CharSequence message) {
            this.message = message;
            return this;
        }

        public Builder setCancelable(boolean cancelable) {
            this.cancelable = cancelable;
            return this;
        }

        public Builder setView(View view) {
            this.contentView = view;
            return this;
        }

        public Builder setPositiveButton(int textId, DialogInterface.OnClickListener listener) {
            this.positiveText = context != null ? context.getString(textId) : "OK";
            this.positiveListener = listener;
            return this;
        }

        public Builder setPositiveButton(CharSequence text, DialogInterface.OnClickListener listener) {
            this.positiveText = text;
            this.positiveListener = listener;
            return this;
        }

        public Builder setNegativeButton(int textId, DialogInterface.OnClickListener listener) {
            this.negativeText = context != null ? context.getString(textId) : "Cancel";
            this.negativeListener = listener;
            return this;
        }

        public Builder setNegativeButton(CharSequence text, DialogInterface.OnClickListener listener) {
            this.negativeText = text;
            this.negativeListener = listener;
            return this;
        }

        public Builder setNeutralButton(CharSequence text, DialogInterface.OnClickListener listener) {
            this.neutralText = text;
            this.neutralListener = listener;
            return this;
        }

        public AlertDialog create() {
            AlertDialog dialog = new AlertDialog(context);
            dialog.setTitle(title);
            dialog.setMessage(message);
            dialog.setCancelable(cancelable);
            dialog.setView(contentView);
            dialog.positiveText = positiveText;
            dialog.positiveListener = positiveListener;
            dialog.negativeText = negativeText;
            dialog.negativeListener = negativeListener;
            dialog.neutralText = neutralText;
            dialog.neutralListener = neutralListener;
            return dialog;
        }
    }

    private CharSequence title;
    private CharSequence message;
    private View contentView;
    private CharSequence positiveText;
    private DialogInterface.OnClickListener positiveListener;
    private CharSequence negativeText;
    private DialogInterface.OnClickListener negativeListener;
    private CharSequence neutralText;
    private DialogInterface.OnClickListener neutralListener;
    private volatile JDialog swingPeer;
    private volatile int gamepadSelectedButtonIndex = -1;

    public AlertDialog() {
        super();
    }

    public AlertDialog(Context context) {
        super(context);
    }

    public void setTitle(CharSequence title) {
        this.title = title;
        if (isShowing()) {
            DialogSwingBridge.showDialog(this);
        }
    }

    public CharSequence getTitle() {
        return title;
    }

    public void setMessage(CharSequence message) {
        this.message = message;
        if (isShowing()) {
            DialogSwingBridge.showDialog(this);
        }
    }

    public CharSequence getMessage() {
        return message;
    }

    public void setView(View view) {
        this.contentView = view;
        if (view != null) {
            getWindow().setDecorView(view);
        }
        if (isShowing()) {
            DialogSwingBridge.showDialog(this);
        }
    }

    public View getContentView() {
        return contentView;
    }

    public View findViewById(int id) {
        return contentView != null ? contentView.findViewById(id) : null;
    }

    public boolean hasDialogButtons() {
        return positiveText != null || positiveListener != null
                || negativeText != null || negativeListener != null
                || neutralText != null || neutralListener != null;
    }

    public CharSequence getPositiveText() { return positiveText; }
    public DialogInterface.OnClickListener getPositiveListener() { return positiveListener; }
    public CharSequence getNegativeText() { return negativeText; }
    public DialogInterface.OnClickListener getNegativeListener() { return negativeListener; }
    public CharSequence getNeutralText() { return neutralText; }
    public DialogInterface.OnClickListener getNeutralListener() { return neutralListener; }

    public void clickButton(int which) {
        DialogInterface.OnClickListener listener = switch (which) {
            case DialogInterface.BUTTON_POSITIVE -> positiveListener;
            case DialogInterface.BUTTON_NEGATIVE -> negativeListener;
            case DialogInterface.BUTTON_NEUTRAL -> neutralListener;
            default -> null;
        };
        if (listener != null) {
            listener.onClick(this, which);
        }
        if (isShowing()) {
            dismiss();
        }
    }

    public JDialog getSwingPeer() {
        return swingPeer;
    }

    public void setSwingPeer(JDialog swingPeer) {
        this.swingPeer = swingPeer;
    }

    public int getGamepadSelectedButtonIndex() {
        return gamepadSelectedButtonIndex;
    }

    public void setGamepadSelectedButtonIndex(int idx) {
        this.gamepadSelectedButtonIndex = idx;
    }

    @Override
    public void show() {
        super.show();
        DialogSwingBridge.showDialog(this);
    }

    @Override
    public void dismiss() {
        super.dismiss();
        DialogSwingBridge.dismissDialog(this);
    }
}
