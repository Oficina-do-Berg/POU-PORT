package pou.pc.input;

import java.nio.file.Paths;

/** Test bridge exposing package-private {@link LinuxControllerPoller.DeviceState} layout decoding. */
public final class LinuxControllerPollerTestBridge {

    private LinuxControllerPollerTestBridge() {
    }

    public static GamepadState simulateXboxSequence() {
        LinuxControllerPoller.DeviceState ds = new LinuxControllerPoller.DeviceState(
                "linuxjs:0", "Microsoft X-Box 360 pad", 0x045E, 0x028E, Paths.get("/dev/input/js0"));
        int initAxis = LinuxControllerPoller.JS_EVENT_AXIS | LinuxControllerPoller.JS_EVENT_INIT;
        ds.applyJsEvent(initAxis, 0, (short) 0);
        ds.applyJsEvent(initAxis, 1, (short) 0);
        ds.applyJsEvent(initAxis, 2, (short) -32767); // LT released
        ds.applyJsEvent(initAxis, 3, (short) 0);
        ds.applyJsEvent(initAxis, 4, (short) 0);
        ds.applyJsEvent(initAxis, 5, (short) -32767); // RT released
        ds.applyJsEvent(initAxis, 6, (short) 0);
        ds.applyJsEvent(initAxis, 7, (short) 0);

        // Deflect stick, triggers, buttons & D-Pad
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 0, (short) 30000);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 2, (short) 32767);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 5, (short) 32767);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 7, (short) -32767);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 0, (short) 1);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 2, (short) 1);
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 3, (short) 1);
        return ds.toGamepadState(0.15f, 0.2f);
    }

    public static GamepadState simulateSonySequence() {
        LinuxControllerPoller.DeviceState ds = new LinuxControllerPoller.DeviceState(
                "linuxjs:1", "Sony Interactive Entertainment Wireless Controller", 0x054C, 0x0CE6, Paths.get("/dev/input/js1"));
        int initAxis = LinuxControllerPoller.JS_EVENT_AXIS | LinuxControllerPoller.JS_EVENT_INIT;
        ds.applyJsEvent(initAxis, 0, (short) 0);
        ds.applyJsEvent(initAxis, 1, (short) 0);
        ds.applyJsEvent(initAxis, 2, (short) 0);      // RX idle at 0
        ds.applyJsEvent(initAxis, 3, (short) -32767); // L2 idle at -32767
        ds.applyJsEvent(initAxis, 4, (short) -32767); // R2 idle at -32767
        ds.applyJsEvent(initAxis, 5, (short) 0);      // RY idle at 0
        ds.applyJsEvent(initAxis, 6, (short) 0);
        ds.applyJsEvent(initAxis, 7, (short) 0);

        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 2, (short) 30000); // Right stick right
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 3, (short) 32767); // L2 pressed
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 4, (short) 32767); // R2 pressed
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_AXIS, 6, (short) 32767); // D-Pad right
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 2, (short) 1);    // Triangle
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 3, (short) 1);    // Square
        ds.applyJsEvent(LinuxControllerPoller.JS_EVENT_BUTTON, 9, (short) 1);    // Options
        return ds.toGamepadState(0.15f, 0.2f);
    }
}
