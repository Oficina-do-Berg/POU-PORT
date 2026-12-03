package pou.pc.input;

import java.util.List;
import java.util.Map;

/**
 * Internal controller backend abstraction enabling deterministic unit testing of
 * {@link GamepadManager} hot-plug, idle cadence, failover, and listener events.
 */
interface ControllerPoller {

    List<GamepadDeviceInfo> scanConnectedDevices(
            Map<String, GenericGamepadMapping> customMappings,
            GenericGamepadMapping defaultGenericOverride);

    /**
     * Polls the given controller ID. Returns {@code null} if the device has disconnected.
     */
    GamepadState pollDevice(String deviceId, float deadzone, float curveMix);

    default String getDiagnosticSummary() {
        return "Custom poller";
    }

    default void close() {
    }
}
