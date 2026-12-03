package pou.pc.input;

import com.sun.jna.Native;
import com.sun.jna.Structure;
import com.sun.jna.win32.StdCallLibrary;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Minimal JNA wrapper over Windows XInput ({@code xinput1_4.dll}, fallback {@code xinput1_3.dll},
 * {@code xinput9_1_0.dll}) supporting slots {@code 0..3}.
 */
final class Win32XInput {

    private static final Logger LOG = Logger.getLogger(Win32XInput.class.getName());

    static final int MAX_USERS = 4;
    static final int ERROR_SUCCESS = 0;

    static final int BTN_DPAD_UP = 0x0001;
    static final int BTN_DPAD_DOWN = 0x0002;
    static final int BTN_DPAD_LEFT = 0x0004;
    static final int BTN_DPAD_RIGHT = 0x0008;
    static final int BTN_START = 0x0010;
    static final int BTN_BACK = 0x0020;
    static final int BTN_LEFT_THUMB = 0x0040;
    static final int BTN_RIGHT_THUMB = 0x0080;
    static final int BTN_LEFT_SHOULDER = 0x0100;
    static final int BTN_RIGHT_SHOULDER = 0x0200;
    static final int BTN_A = 0x1000;
    static final int BTN_B = 0x2000;
    static final int BTN_X = 0x4000;
    static final int BTN_Y = 0x8000;

    private static final String[] CANDIDATE_DLLS = { "xinput1_4", "xinput1_3", "xinput9_1_0" };

    public interface XInputDll extends StdCallLibrary {
        int XInputGetState(int dwUserIndex, XInputState pState);
    }

    @Structure.FieldOrder({
            "dwPacketNumber",
            "wButtons",
            "bLeftTrigger",
            "bRightTrigger",
            "sThumbLX",
            "sThumbLY",
            "sThumbRX",
            "sThumbRY"
    })
    public static class XInputState extends Structure {
        public int dwPacketNumber;
        public short wButtons;
        public byte bLeftTrigger;
        public byte bRightTrigger;
        public short sThumbLX;
        public short sThumbLY;
        public short sThumbRX;
        public short sThumbRY;
    }

    private final XInputDll dll;
    private final String loadedDllName;

    Win32XInput() {
        XInputDll loaded = null;
        String name = null;
        if (isWindows()) {
            for (String candidate : CANDIDATE_DLLS) {
                try {
                    XInputDll lib = Native.load(candidate, XInputDll.class);
                    // Probe once to confirm symbol resolution immediately
                    XInputState probe = new XInputState();
                    lib.XInputGetState(0, probe);
                    loaded = lib;
                    name = candidate + ".dll";
                    break;
                } catch (Throwable t) {
                    LOG.log(Level.FINE, "XInput candidate {0} unavailable: {1}", new Object[] { candidate, t.getMessage() });
                }
            }
        }
        this.dll = loaded;
        this.loadedDllName = name;
    }

    boolean isAvailable() {
        return dll != null;
    }

    String getLoadedDllName() {
        return loadedDllName;
    }

    int getState(int userIndex, XInputState outState) {
        if (dll == null || userIndex < 0 || userIndex >= MAX_USERS) {
            return -1;
        }
        return dll.XInputGetState(userIndex, outState);
    }

    /**
     * Converts raw {@code XINPUT_GAMEPAD} fields into a normalized {@link GamepadState}.
     * Note: XInput thumbstick Y uses +32767 = UP, so Y is negated to match desktop/SDL/Pou
     * conventions (-1.0f = UP, +1.0f = DOWN).
     */
    static GamepadState decodeXInputState(
            String deviceName,
            short wButtons,
            byte bLeftTrigger,
            byte bRightTrigger,
            short sThumbLX,
            short sThumbLY,
            short sThumbRX,
            short sThumbRY,
            float deadzone,
            float curveMix) {

        float rawLx = GamepadMath.normalizeSignedShort(sThumbLX);
        float rawLy = -GamepadMath.normalizeSignedShort(sThumbLY);
        float rawRx = GamepadMath.normalizeSignedShort(sThumbRX);
        float rawRy = -GamepadMath.normalizeSignedShort(sThumbRY);

        float[] left = GamepadMath.applyRadialDeadzone(rawLx, rawLy, deadzone, curveMix);
        float[] right = GamepadMath.applyRadialDeadzone(rawRx, rawRy, deadzone, curveMix);

        float lt = GamepadMath.normalizeXInputTrigger(bLeftTrigger & 0xFF, GamepadMath.XINPUT_TRIGGER_THRESHOLD);
        float rt = GamepadMath.normalizeXInputTrigger(bRightTrigger & 0xFF, GamepadMath.XINPUT_TRIGGER_THRESHOLD);

        int btns = wButtons & 0xFFFF;
        return new GamepadState(
                true,
                deviceName,
                GamepadState.BACKEND_XINPUT,
                left[0], left[1],
                right[0], right[1],
                lt, rt,
                (btns & BTN_DPAD_UP) != 0,
                (btns & BTN_DPAD_DOWN) != 0,
                (btns & BTN_DPAD_LEFT) != 0,
                (btns & BTN_DPAD_RIGHT) != 0,
                (btns & BTN_A) != 0,
                (btns & BTN_B) != 0,
                (btns & BTN_X) != 0,
                (btns & BTN_Y) != 0,
                (btns & BTN_LEFT_SHOULDER) != 0,
                (btns & BTN_RIGHT_SHOULDER) != 0,
                (btns & BTN_BACK) != 0,
                (btns & BTN_START) != 0,
                (btns & BTN_LEFT_THUMB) != 0,
                (btns & BTN_RIGHT_THUMB) != 0);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
