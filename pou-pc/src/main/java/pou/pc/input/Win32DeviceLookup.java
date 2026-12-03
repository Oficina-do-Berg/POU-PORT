package pou.pc.input;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight Windows device identification and XInput-vs-WinMM deduplication helpers using
 * {@code user32.dll} Raw Input device enumeration and {@code advapi32.dll} joystick OEM names.
 */
final class Win32DeviceLookup {

    private static final int RIM_TYPEHID = 2;
    private static final int RIDI_DEVICENAME = 0x20000007;

    private static final Pointer HKEY_CURRENT_USER = Pointer.createConstant((long) 0x80000001);
    private static final Pointer HKEY_LOCAL_MACHINE = Pointer.createConstant((long) 0x80000002);
    private static final int KEY_READ = 0x20019;
    private static final int REG_SZ = 1;

    private static final Pattern VID_PID_PATTERN =
            Pattern.compile("VID_([0-9A-F]{4})&PID_([0-9A-F]{4})");

    private static final Map<Integer, String> KNOWN_NAMES = createKnownNameTable();

    @Structure.FieldOrder({ "hDevice", "dwType" })
    public static class RawInputDeviceList extends Structure {
        public Pointer hDevice;
        public int dwType;
    }

    public interface User32RawInput extends StdCallLibrary {
        int GetRawInputDeviceList(Pointer pRawInputDeviceList, IntByReference puiNumDevices, int cbSize);
        int GetRawInputDeviceInfoW(Pointer hDevice, int uiCommand, char[] pData, IntByReference pcbSize);
    }

    public interface Advapi32Reg extends StdCallLibrary {
        int RegOpenKeyExW(Pointer hKey, String lpSubKey, int ulOptions, int samDesired, PointerByReference phkResult);
        int RegQueryValueExW(Pointer hKey, String lpValueName, Pointer lpReserved, IntByReference lpType, char[] lpData, IntByReference lpcbData);
        int RegCloseKey(Pointer hKey);
    }

    private final User32RawInput user32;
    private final Advapi32Reg advapi32;

    Win32DeviceLookup() {
        User32RawInput u32 = null;
        Advapi32Reg adv = null;
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            try {
                u32 = Native.load("user32", User32RawInput.class);
            } catch (Throwable ignored) {
            }
            try {
                adv = Native.load("advapi32", Advapi32Reg.class, W32APIOptions.UNICODE_OPTIONS);
            } catch (Throwable ignored) {
            }
        }
        this.user32 = u32;
        this.advapi32 = adv;
    }

    /**
     * Queries Windows Raw Input HID paths and returns packed {@code (vid << 16) | pid} keys
     * for devices that expose Microsoft's {@code IG_} XInput interface marker.
     */
    Set<Integer> findXInputVidPids() {
        if (user32 == null) {
            return Collections.emptySet();
        }
        try {
            int structSize = new RawInputDeviceList().size();
            IntByReference countRef = new IntByReference();
            if (user32.GetRawInputDeviceList(null, countRef, structSize) != 0) {
                return Collections.emptySet();
            }
            int count = countRef.getValue();
            if (count <= 0 || count > 256) {
                return Collections.emptySet();
            }
            Memory buffer = new Memory((long) count * structSize);
            int read = user32.GetRawInputDeviceList(buffer, countRef, structSize);
            if (read <= 0) {
                return Collections.emptySet();
            }

            Set<Integer> xinputDevices = new HashSet<>();
            for (int i = 0; i < read; i++) {
                long offset = (long) i * structSize;
                Pointer hDev = buffer.getPointer(offset);
                int dwType = buffer.getInt(offset + Native.POINTER_SIZE);
                if (dwType != RIM_TYPEHID || hDev == null) {
                    continue;
                }
                String path = readRawDeviceName(hDev);
                if (path != null) {
                    Integer vidPid = extractXInputVidPid(path);
                    if (vidPid != null) {
                        xinputDevices.add(vidPid);
                    }
                }
            }
            return xinputDevices;
        } catch (Throwable t) {
            return Collections.emptySet();
        }
    }

    private String readRawDeviceName(Pointer hDevice) {
        IntByReference charLen = new IntByReference();
        int rc = user32.GetRawInputDeviceInfoW(hDevice, RIDI_DEVICENAME, null, charLen);
        if (rc < 0 || charLen.getValue() <= 0 || charLen.getValue() > 2048) {
            return null;
        }
        int len = charLen.getValue() + 2;
        char[] chars = new char[len];
        IntByReference bufLen = new IntByReference(len);
        int copied = user32.GetRawInputDeviceInfoW(hDevice, RIDI_DEVICENAME, chars, bufLen);
        if (copied <= 0) {
            return null;
        }
        return Native.toString(chars);
    }

    /** Extracts packed {@code (vid << 16) | pid} if {@code hidPath} contains {@code IG_}. */
    static Integer extractXInputVidPid(String hidPath) {
        if (hidPath == null || hidPath.isEmpty()) {
            return null;
        }
        String upper = hidPath.toUpperCase(Locale.ROOT);
        if (!upper.contains("&IG_") && !upper.contains("#IG_")) {
            return null;
        }
        Matcher m = VID_PID_PATTERN.matcher(upper);
        if (!m.find()) {
            return null;
        }
        int vid = Integer.parseInt(m.group(1), 16);
        int pid = Integer.parseInt(m.group(2), 16);
        return packVidPid(vid, pid);
    }

    static int packVidPid(int vendorId, int productId) {
        return ((vendorId & 0xFFFF) << 16) | (productId & 0xFFFF);
    }

    /**
     * Resolves a human-friendly WinMM controller name using Windows' Joystick OEM registry,
     * known VID/PID table, and {@code JOYCAPS.szPname} fallback.
     */
    String resolveDeviceName(int vendorId, int productId, String szPname) {
        if (vendorId != 0 && productId != 0) {
            String oem = queryJoystickOemName(vendorId, productId);
            if (oem != null && !oem.isBlank()) {
                return oem.trim();
            }
            String known = KNOWN_NAMES.get(packVidPid(vendorId, productId));
            if (known != null) {
                return known;
            }
        }
        if (szPname != null && !szPname.isBlank()
                && !isGenericMicrosoftDriverName(szPname)) {
            return szPname.trim();
        }
        if (vendorId != 0 || productId != 0) {
            return String.format(Locale.ROOT, "Generic USB Controller (%04X:%04X)", vendorId & 0xFFFF, productId & 0xFFFF);
        }
        return "Generic USB Controller";
    }

    static boolean isGenericMicrosoftDriverName(String szPname) {
        if (szPname == null) {
            return true;
        }
        String lower = szPname.trim().toLowerCase(Locale.ROOT);
        return lower.isEmpty()
                || lower.equals("microsoft pc-joystick driver")
                || (lower.contains("microsoft") && lower.contains("joystick"));
    }

    private String queryJoystickOemName(int vendorId, int productId) {
        if (advapi32 == null) {
            return null;
        }
        String subKey = String.format(
                Locale.ROOT,
                "System\\CurrentControlSet\\Control\\MediaProperties\\PrivateProperties\\Joystick\\OEM\\VID_%04X&PID_%04X",
                vendorId & 0xFFFF,
                productId & 0xFFFF);
        String name = readRegSz(HKEY_CURRENT_USER, subKey, "OEMName");
        if (name != null) {
            return name;
        }
        return readRegSz(HKEY_LOCAL_MACHINE, subKey, "OEMName");
    }

    private String readRegSz(Pointer rootKey, String subKey, String valueName) {
        PointerByReference hkResult = new PointerByReference();
        if (advapi32.RegOpenKeyExW(rootKey, subKey, 0, KEY_READ, hkResult) != 0) {
            return null;
        }
        Pointer hKey = hkResult.getValue();
        try {
            IntByReference typeRef = new IntByReference();
            char[] buf = new char[128];
            IntByReference bytesRef = new IntByReference(buf.length * 2);
            if (advapi32.RegQueryValueExW(hKey, valueName, null, typeRef, buf, bytesRef) == 0
                    && typeRef.getValue() == REG_SZ) {
                String val = Native.toString(buf);
                return val.isBlank() ? null : val;
            }
            return null;
        } finally {
            advapi32.RegCloseKey(hKey);
        }
    }

    /**
     * Determines whether a WinMM device should be skipped because it duplicates an active XInput slot.
     */
    static boolean shouldSkipWinMMDevice(
            int activeXInputCount,
            int vendorId,
            int productId,
            String resolvedName,
            Set<Integer> rawInputXInputVidPids) {

        if (activeXInputCount <= 0) {
            return false;
        }
        if (rawInputXInputVidPids != null
                && rawInputXInputVidPids.contains(packVidPid(vendorId, productId))) {
            return true;
        }
        if ((vendorId & 0xFFFF) == 0x045E) {
            return true;
        }
        if (resolvedName != null) {
            String lower = resolvedName.toLowerCase(Locale.ROOT);
            if (lower.contains("xbox") || lower.contains("x-box") || lower.contains("xinput")) {
                return true;
            }
        }
        return false;
    }

    private static Map<Integer, String> createKnownNameTable() {
        Map<Integer, String> map = new HashMap<>();
        map.put(packVidPid(0x054C, 0x05C4), "Sony DualShock 4");
        map.put(packVidPid(0x054C, 0x09CC), "Sony DualShock 4 v2");
        map.put(packVidPid(0x054C, 0x0CE6), "Sony DualSense");
        map.put(packVidPid(0x054C, 0x0DF2), "Sony DualSense Edge");
        map.put(packVidPid(0x057E, 0x2009), "Nintendo Switch Pro Controller");
        map.put(packVidPid(0x057E, 0x2006), "Nintendo Joy-Con (L)");
        map.put(packVidPid(0x057E, 0x2007), "Nintendo Joy-Con (R)");
        map.put(packVidPid(0x046D, 0xC216), "Logitech Dual Action");
        map.put(packVidPid(0x046D, 0xC218), "Logitech RumblePad 2");
        map.put(packVidPid(0x046D, 0xC21D), "Logitech F310 (XInput)");
        map.put(packVidPid(0x046D, 0xC21E), "Logitech F510 (XInput)");
        map.put(packVidPid(0x046D, 0xC21F), "Logitech F710 (XInput)");
        map.put(packVidPid(0x045E, 0x028E), "Xbox 360 Controller");
        map.put(packVidPid(0x045E, 0x02D1), "Xbox One Controller");
        map.put(packVidPid(0x045E, 0x02EA), "Xbox One S Controller");
        map.put(packVidPid(0x045E, 0x0B12), "Xbox Series X|S Controller");
        map.put(packVidPid(0x045E, 0x0B13), "Xbox Series X|S Bluetooth Controller");
        return Collections.unmodifiableMap(map);
    }
}
