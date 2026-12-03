package pou.pc.input;

import com.sun.jna.Native;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dual-backend Windows controller poller combining XInput ({@code xinput1_4.dll} / {@code 1_3} /
 * {@code 9_1_0}) and WinMM ({@code winmm.dll}) with automatic XInput-vs-WinMM deduplication.
 */
final class WindowsControllerPoller implements ControllerPoller {

    private final Win32XInput xinput;
    private final Win32WinMM winmm;
    private final Win32DeviceLookup deviceLookup;

    // Preallocated XInput state buffers for zero-allocation steady-state polling
    private final Win32XInput.XInputState[] xinputStates = new Win32XInput.XInputState[Win32XInput.MAX_USERS];
    private final int[] lastXInputPackets = new int[Win32XInput.MAX_USERS];
    private final GamepadState[] cachedXInputStates = new GamepadState[Win32XInput.MAX_USERS];
    private final float[] cachedXInputDz = new float[Win32XInput.MAX_USERS];
    private final float[] cachedXInputMix = new float[Win32XInput.MAX_USERS];
    private final String[] xinputNames = new String[Win32XInput.MAX_USERS];

    private final Map<String, WinMMSlot> winmmSlots = new HashMap<>();

    private static final class WinMMSlot {
        final int slotIndex;
        final GamepadDeviceInfo info;
        final Win32WinMM.JoyCapsW caps;
        final Win32WinMM.JoyInfoEx pollInfo;
        final GenericGamepadMapping mapping;

        WinMMSlot(int slotIndex, GamepadDeviceInfo info, Win32WinMM.JoyCapsW caps, GenericGamepadMapping mapping) {
            this.slotIndex = slotIndex;
            this.info = info;
            this.caps = caps;
            this.pollInfo = new Win32WinMM.JoyInfoEx();
            this.mapping = mapping;
        }
    }

    WindowsControllerPoller() {
        this.xinput = new Win32XInput();
        this.winmm = new Win32WinMM();
        this.deviceLookup = new Win32DeviceLookup();
        for (int i = 0; i < Win32XInput.MAX_USERS; i++) {
            xinputStates[i] = new Win32XInput.XInputState();
            lastXInputPackets[i] = Integer.MIN_VALUE;
            xinputNames[i] = "Xbox / XInput Controller #" + (i + 1);
        }
    }

    @Override
    public synchronized List<GamepadDeviceInfo> scanConnectedDevices(
            Map<String, GenericGamepadMapping> customMappings,
            GenericGamepadMapping defaultGenericOverride) {

        List<GamepadDeviceInfo> result = new ArrayList<>();
        int activeXInputCount = 0;

        if (xinput.isAvailable()) {
            for (int slot = 0; slot < Win32XInput.MAX_USERS; slot++) {
                if (xinput.getState(slot, xinputStates[slot]) == Win32XInput.ERROR_SUCCESS) {
                    activeXInputCount++;
                    result.add(new GamepadDeviceInfo(
                            "xinput:" + slot,
                            xinputNames[slot],
                            GamepadState.BACKEND_XINPUT,
                            slot,
                            0,
                            0));
                } else {
                    lastXInputPackets[slot] = Integer.MIN_VALUE;
                    cachedXInputStates[slot] = null;
                }
            }
        }

        winmmSlots.clear();
        if (winmm.isAvailable()) {
            int maxDevs = winmm.getNumDevs();
            Set<Integer> xinputVidPids = null;
            Win32WinMM.JoyInfoEx probeInfo = new Win32WinMM.JoyInfoEx();

            for (int joyId = 0; joyId < maxDevs; joyId++) {
                if (!winmm.getPosEx(joyId, probeInfo)) {
                    continue;
                }
                Win32WinMM.JoyCapsW caps = new Win32WinMM.JoyCapsW();
                if (!winmm.getDevCaps(joyId, caps)) {
                    continue;
                }

                int vid = caps.wMid & 0xFFFF;
                int pid = caps.wPid & 0xFFFF;
                String szPname = Native.toString(caps.szPname);
                String name = deviceLookup.resolveDeviceName(vid, pid, szPname);

                if (activeXInputCount > 0) {
                    if (xinputVidPids == null) {
                        xinputVidPids = deviceLookup.findXInputVidPids();
                    }
                    if (Win32DeviceLookup.shouldSkipWinMMDevice(activeXInputCount, vid, pid, name, xinputVidPids)) {
                        continue;
                    }
                }

                String id = "winmm:" + joyId;
                GenericGamepadMapping mapping = resolveMapping(id, vid, pid, name, customMappings, defaultGenericOverride);
                GamepadDeviceInfo info = new GamepadDeviceInfo(
                        id, name, GamepadState.BACKEND_WINMM, joyId, vid, pid);
                winmmSlots.put(id, new WinMMSlot(joyId, info, caps, mapping));
                result.add(info);
            }
        }

        return result;
    }

    private static GenericGamepadMapping resolveMapping(
            String deviceId,
            int vid,
            int pid,
            String name,
            Map<String, GenericGamepadMapping> customMappings,
            GenericGamepadMapping defaultGenericOverride) {

        if (customMappings != null) {
            GenericGamepadMapping byId = customMappings.get(deviceId);
            if (byId != null) {
                return byId;
            }
            String vidPidKey = String.format(Locale.ROOT, "%04X:%04X", vid & 0xFFFF, pid & 0xFFFF);
            GenericGamepadMapping byVidPid = customMappings.get(vidPidKey);
            if (byVidPid != null) {
                return byVidPid;
            }
        }
        if (defaultGenericOverride != null) {
            return defaultGenericOverride;
        }
        return GenericGamepadMapping.autoDetect(vid, pid, name);
    }

    @Override
    public synchronized GamepadState pollDevice(String deviceId, float deadzone, float curveMix) {
        if (deviceId == null) {
            return null;
        }
        if (deviceId.startsWith("xinput:")) {
            int slot = parseSlot(deviceId, 7);
            if (slot < 0 || slot >= Win32XInput.MAX_USERS || !xinput.isAvailable()) {
                return null;
            }
            Win32XInput.XInputState raw = xinputStates[slot];
            if (xinput.getState(slot, raw) != Win32XInput.ERROR_SUCCESS) {
                lastXInputPackets[slot] = Integer.MIN_VALUE;
                cachedXInputStates[slot] = null;
                return null;
            }
            if (cachedXInputStates[slot] != null
                    && raw.dwPacketNumber == lastXInputPackets[slot]
                    && cachedXInputDz[slot] == deadzone
                    && cachedXInputMix[slot] == curveMix) {
                return cachedXInputStates[slot];
            }
            GamepadState decoded = Win32XInput.decodeXInputState(
                    xinputNames[slot],
                    raw.wButtons,
                    raw.bLeftTrigger,
                    raw.bRightTrigger,
                    raw.sThumbLX,
                    raw.sThumbLY,
                    raw.sThumbRX,
                    raw.sThumbRY,
                    deadzone,
                    curveMix);
            lastXInputPackets[slot] = raw.dwPacketNumber;
            cachedXInputStates[slot] = decoded;
            cachedXInputDz[slot] = deadzone;
            cachedXInputMix[slot] = curveMix;
            return decoded;
        }

        WinMMSlot slot = winmmSlots.get(deviceId);
        if (slot == null || !winmm.isAvailable()) {
            return null;
        }
        if (!winmm.getPosEx(slot.slotIndex, slot.pollInfo)) {
            return null;
        }
        return Win32WinMM.decode(slot.info.name(), slot.caps, slot.pollInfo, slot.mapping);
    }

    private static int parseSlot(String id, int prefixLen) {
        try {
            return Integer.parseInt(id.substring(prefixLen));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public String getDiagnosticSummary() {
        String xinputStr = xinput.isAvailable() ? xinput.getLoadedDllName() : "unavailable";
        String winmmStr = winmm.isAvailable() ? ("winmm.dll (" + winmm.getNumDevs() + " slots)") : "unavailable";
        return "XInput=" + xinputStr + ", WinMM=" + winmmStr;
    }
}
