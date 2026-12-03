package pou.pc.input;

/**
 * Target sink receiving translated Pou PC actions from {@link GamepadPouMapper}.
 */
public interface PouInputSink {

    void onTiltChanged(float tiltX, float tiltY);

    void onPedalChanged(boolean leftPedalDown, boolean rightPedalDown);

    void onCursorTouchDown(float surfaceX, float surfaceY);

    void onCursorTouchMove(float surfaceX, float surfaceY);

    void onCursorTouchUp(float surfaceX, float surfaceY);

    void onQuickTap(float surfaceX, float surfaceY);

    void onBackPressed();

    void onMenuPressed();

    default void onSelectPressed() {
    }

    default void onControlHint(String message) {
    }
}
