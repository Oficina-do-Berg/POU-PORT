package pou.pc.input;

import com.sun.jna.IntegerType;
import com.sun.jna.Native;
import com.sun.jna.Structure;
import com.sun.jna.win32.StdCallLibrary;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Minimal JNA wrapper over Windows {@code winmm.dll} joystick APIs ({@code joyGetNumDevs},
 * {@code joyGetDevCapsW}, {@code joyGetPosEx}) for generic USB/DirectInput/Bluetooth gamepads.
 */
final class Win32WinMM {

    private static final Logger LOG = Logger.getLogger(Win32WinMM.class.getName());

    static final int JOYERR_NOERROR = 0;
    static final int JOY_RETURNALL = 0x000000FF;
    static final int MAX_SLOTS = 16;

    public static class UIntPtr extends IntegerType {
        public UIntPtr() {
            this(0L);
        }

        public UIntPtr(long value) {
            super(Native.POINTER_SIZE, value, true);
        }
    }

    @Structure.FieldOrder({
            "wMid", "wPid", "szPname",
            "wXmin", "wXmax", "wYmin", "wYmax", "wZmin", "wZmax",
            "wNumButtons", "wPeriodMin", "wPeriodMax",
            "wRmin", "wRmax", "wUmin", "wUmax", "wVmin", "wVmax",
            "wCaps", "wMaxAxes", "wNumAxes", "wMaxButtons",
            "szRegKey", "szOEMVxD"
    })
    public static class JoyCapsW extends Structure {
        public short wMid;
        public short wPid;
        public char[] szPname = new char[32];
        public int wXmin;
        public int wXmax;
        public int wYmin;
        public int wYmax;
        public int wZmin;
        public int wZmax;
        public int wNumButtons;
        public int wPeriodMin;
        public int wPeriodMax;
        public int wRmin;
        public int wRmax;
        public int wUmin;
        public int wUmax;
        public int wVmin;
        public int wVmax;
        public int wCaps;
        public int wMaxAxes;
        public int wNumAxes;
        public int wMaxButtons;
        public char[] szRegKey = new char[32];
        public char[] szOEMVxD = new char[260];
    }

    @Structure.FieldOrder({
            "dwSize", "dwFlags",
            "dwXpos", "dwYpos", "dwZpos", "dwRpos", "dwUpos", "dwVpos",
            "dwButtons", "dwButtonNumber", "dwPOV",
            "dwReserved1", "dwReserved2"
    })
    public static class JoyInfoEx extends Structure {
        public int dwSize;
        public int dwFlags;
        public int dwXpos;
        public int dwYpos;
        public int dwZpos;
        public int dwRpos;
        public int dwUpos;
        public int dwVpos;
        public int dwButtons;
        public int dwButtonNumber;
        public int dwPOV;
        public int dwReserved1;
        public int dwReserved2;
    }

    public interface WinMMDll extends StdCallLibrary {
        int joyGetNumDevs();
        int joyGetDevCapsW(UIntPtr uJoyID, JoyCapsW pjc, int cbjc);
        int joyGetPosEx(int uJoyID, JoyInfoEx pji);
    }

    private final WinMMDll dll;

    Win32WinMM() {
        WinMMDll loaded = null;
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            try {
                loaded = Native.load("winmm", WinMMDll.class);
                loaded.joyGetNumDevs();
            } catch (Throwable t) {
                LOG.log(Level.FINE, "winmm.dll unavailable: {0}", t.getMessage());
                loaded = null;
            }
        }
        this.dll = loaded;
    }

    boolean isAvailable() {
        return dll != null;
    }

    int getNumDevs() {
        if (dll == null) {
            return 0;
        }
        return Math.max(0, Math.min(MAX_SLOTS, dll.joyGetNumDevs()));
    }

    boolean getDevCaps(int joyId, JoyCapsW outCaps) {
        if (dll == null || joyId < 0) {
            return false;
        }
        return dll.joyGetDevCapsW(new UIntPtr(joyId), outCaps, outCaps.size()) == JOYERR_NOERROR;
    }

    boolean getPosEx(int joyId, JoyInfoEx info) {
        if (dll == null || joyId < 0) {
            return false;
        }
        info.dwSize = info.size();
        info.dwFlags = JOY_RETURNALL;
        return dll.joyGetPosEx(joyId, info) == JOYERR_NOERROR;
    }

    /** Normalizes all 6 WinMM axes from {@link JoyCapsW} + {@link JoyInfoEx} and decodes via {@code mapping}. */
    static GamepadState decode(
            String deviceName,
            JoyCapsW caps,
            JoyInfoEx info,
            GenericGamepadMapping mapping) {

        float nx = GamepadMath.normalizeWinMMAxis(u32(info.dwXpos), u32(caps.wXmin), u32(caps.wXmax));
        float ny = GamepadMath.normalizeWinMMAxis(u32(info.dwYpos), u32(caps.wYmin), u32(caps.wYmax));
        float nz = GamepadMath.normalizeWinMMAxis(u32(info.dwZpos), u32(caps.wZmin), u32(caps.wZmax));
        float nr = GamepadMath.normalizeWinMMAxis(u32(info.dwRpos), u32(caps.wRmin), u32(caps.wRmax));
        float nu = GamepadMath.normalizeWinMMAxis(u32(info.dwUpos), u32(caps.wUmin), u32(caps.wUmax));
        float nv = GamepadMath.normalizeWinMMAxis(u32(info.dwVpos), u32(caps.wVmin), u32(caps.wVmax));

        return mapping.decodeWinMM(
                deviceName,
                caps.wCaps,
                nx, ny, nz, nr, nu, nv,
                info.dwButtons,
                u32(info.dwPOV));
    }

    private static long u32(int v) {
        return Integer.toUnsignedLong(v);
    }
}
