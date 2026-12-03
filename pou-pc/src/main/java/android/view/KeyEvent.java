package android.view;

/** Android KeyEvent carrying keyCode and action constants ({@code KEYCODE_BACK}, {@code KEYCODE_MENU}). */
public class KeyEvent {
    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int KEYCODE_BACK = 4;
    public static final int KEYCODE_MENU = 82;

    private final int action;
    private final int keyCode;

    public KeyEvent() {
        this(ACTION_DOWN, 0);
    }

    public KeyEvent(int action, int keyCode) {
        this.action = action;
        this.keyCode = keyCode;
    }

    public int getAction() {
        return action;
    }

    public int getKeyCode() {
        return keyCode;
    }
}
