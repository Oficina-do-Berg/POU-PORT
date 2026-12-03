package pou.pc.input;

import java.util.List;

/**
 * Standalone native smoke test entry point for verifying JNA + Windows XInput + WinMM +
 * RawInput/Registry device lookup inside both the full JDK and minimal {@code jlink} JRE.
 */
public final class GamepadSmokeMain {

    public static void main(String[] args) {
        System.out.println("Java Version: " + System.getProperty("java.version"));
        System.out.println("VM: " + System.getProperty("java.vm.name"));
        System.out.println("OS: " + System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ")");

        try (GamepadManager manager = new GamepadManager()) {
            System.out.println("Diagnostics: " + manager.getDiagnosticSummary());
            manager.pollOnce(System.currentTimeMillis(), 0.016f);

            List<GamepadDeviceInfo> devices = manager.getConnectedControllers();
            System.out.println("Connected controllers: " + devices.size());
            for (GamepadDeviceInfo dev : devices) {
                System.out.printf(" - [%s] %s (backend=%s, VID=%04X, PID=%04X)%n",
                        dev.id(), dev.name(), dev.backend(), dev.vendorId(), dev.productId());
            }

            GamepadState state = manager.getCurrentState();
            System.out.println("Active state: connected=" + state.connected()
                    + ", name=" + state.deviceName()
                    + ", backend=" + state.backend());

            if (args.length > 0 && "--diag".equals(args[0])) {
                System.out.printf("Decoded rest state: L=(%.2f,%.2f) R=(%.2f,%.2f) LT=%.2f RT=%.2f anyInput=%s%n",
                        state.leftX(), state.leftY(), state.rightX(), state.rightY(),
                        state.leftTrigger(), state.rightTrigger(), state.hasAnyInput());
                dumpHardwareDiagnostics();
            }

            if (args.length > 0 && "--listen".equals(args[0])) {
                System.out.println("Listening for 5 seconds...");
                manager.addListener(new GamepadListener() {
                    @Override
                    public void onControllerConnected(String name, String backend) {
                        System.out.println("[EVENT] Connected: " + name + " (" + backend + ")");
                    }

                    @Override
                    public void onControllerDisconnected(String name) {
                        System.out.println("[EVENT] Disconnected: " + name);
                    }

                    @Override
                    public void onStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
                        if (!curr.equals(prev) && curr.hasAnyInput()) {
                            System.out.printf("[INPUT] L=(%.2f,%.2f) R=(%.2f,%.2f) LT=%.2f RT=%.2f A=%s B=%s X=%s Y=%s%n",
                                    curr.leftX(), curr.leftY(), curr.rightX(), curr.rightY(),
                                    curr.leftTrigger(), curr.rightTrigger(),
                                    curr.btnSouth(), curr.btnEast(), curr.btnWest(), curr.btnNorth());
                        }
                    }
                });
                manager.start();
                try {
                    Thread.sleep(5000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        System.out.println("GamepadSmokeMain OK");
    }

    private static void dumpHardwareDiagnostics() {
        Win32WinMM winmm = new Win32WinMM();
        Win32DeviceLookup lookup = new Win32DeviceLookup();
        System.out.println("RawInput XInput VID/PIDs: " + lookup.findXInputVidPids());
        int n = winmm.getNumDevs();
        Win32WinMM.JoyInfoEx info = new Win32WinMM.JoyInfoEx();
        for (int i = 0; i < n; i++) {
            if (!winmm.getPosEx(i, info)) {
                continue;
            }
            Win32WinMM.JoyCapsW caps = new Win32WinMM.JoyCapsW();
            if (!winmm.getDevCaps(i, caps)) {
                continue;
            }
            System.out.printf(
                    "WinMM[%d]: VID=%04X PID=%04X szPname='%s' numAxes=%d numBtns=%d wCaps=0x%X%n",
                    i, caps.wMid & 0xFFFF, caps.wPid & 0xFFFF,
                    com.sun.jna.Native.toString(caps.szPname),
                    caps.wNumAxes, caps.wNumButtons, caps.wCaps);
            System.out.printf(
                    "  Bounds X=[%d..%d] Y=[%d..%d] Z=[%d..%d] R=[%d..%d] U=[%d..%d] V=[%d..%d]%n",
                    Integer.toUnsignedLong(caps.wXmin), Integer.toUnsignedLong(caps.wXmax),
                    Integer.toUnsignedLong(caps.wYmin), Integer.toUnsignedLong(caps.wYmax),
                    Integer.toUnsignedLong(caps.wZmin), Integer.toUnsignedLong(caps.wZmax),
                    Integer.toUnsignedLong(caps.wRmin), Integer.toUnsignedLong(caps.wRmax),
                    Integer.toUnsignedLong(caps.wUmin), Integer.toUnsignedLong(caps.wUmax),
                    Integer.toUnsignedLong(caps.wVmin), Integer.toUnsignedLong(caps.wVmax));
            System.out.printf(
                    "  Rest Pos X=%d Y=%d Z=%d R=%d U=%d V=%d Buttons=0x%X POV=%d%n",
                    Integer.toUnsignedLong(info.dwXpos), Integer.toUnsignedLong(info.dwYpos),
                    Integer.toUnsignedLong(info.dwZpos), Integer.toUnsignedLong(info.dwRpos),
                    Integer.toUnsignedLong(info.dwUpos), Integer.toUnsignedLong(info.dwVpos),
                    info.dwButtons, Integer.toUnsignedLong(info.dwPOV));
        }
    }
}
