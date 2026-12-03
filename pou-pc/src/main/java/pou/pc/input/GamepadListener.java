package pou.pc.input;

/**
 * Listener notified about controller hot-plug transitions and polled state snapshots.
 */
public interface GamepadListener {

    default void onControllerConnected(String name, String backend) {
    }

    default void onControllerDisconnected(String name) {
    }

    default void onStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
    }
}
