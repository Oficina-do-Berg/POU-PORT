package pou.pc.input;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Pure-Java Linux gamepad backend reading Linux kernel {@code /dev/input/js*} joystick devices
 * (8-byte {@code struct js_event}) plus {@code /sys/class/input/js*} device metadata.
 *
 * <p>Supports Xbox ({@code xpad}/{@code xone}), PlayStation DualShock 4 &amp; DualSense
 * ({@code hid-sony}/{@code hid-playstation}), Switch Pro, 8BitDo, and generic USB/Bluetooth
 * controllers out of the box with zero native {@code .so} dependencies.</p>
 */
final class LinuxControllerPoller implements ControllerPoller {

    private static final Logger LOG = Logger.getLogger(LinuxControllerPoller.class.getName());
    private static final int MAX_JS_SLOTS = 16;

    // Linux input/joystick.h js_event constants
    static final int JS_EVENT_BUTTON = 0x01;
    static final int JS_EVENT_AXIS = 0x02;
    static final int JS_EVENT_INIT = 0x80;

    enum Layout {
        XBOX_STANDARD,       // 0:LX, 1:LY, 2:LT, 3:RX, 4:RY, 5:RT, 6:HatX, 7:HatY; btns: 0=A,1=B,2=X,3=Y,4=LB,5=RB,6=Back,7=Start,8=Home,9=L3,10=R3
        SONY_HID_STANDARD,   // 0:LX, 1:LY, 2:RX, 3:LT, 4:RT, 5:RY, 6:HatX, 7:HatY; btns: 0=Cross,1=Circle,2=Triangle,3=Square,4=L1,5=R1,6=L2,7=R2,8=Share,9=Opt,10=PS,11=L3,12=R3
        DIRECT_4AXIS         // 0:LX, 1:LY, 2:RX, 3:RY, 4:HatX, 5:HatY; standard buttons
    }

    static final class DeviceState {
        final String id;
        final String name;
        final int vendorId;
        final int productId;
        final Path devPath;
        final boolean[] buttons = new boolean[32];
        final short[] axes = new short[16];
        final short[] initAxes = new short[16];
        int seenAxesMask = 0;
        int seenButtonsMask = 0;
        int maxAxisIndex = -1;
        int maxButtonIndex = -1;
        volatile boolean disconnected = false;
        InputStream stream;
        Thread readerThread;

        DeviceState(String id, String name, int vendorId, int productId, Path devPath) {
            this.id = id;
            this.name = name;
            this.vendorId = vendorId;
            this.productId = productId;
            this.devPath = devPath;
        }

        synchronized void applyJsEvent(int typeByte, int number, short value) {
            int baseType = typeByte & ~JS_EVENT_INIT;
            boolean isInit = (typeByte & JS_EVENT_INIT) != 0;
            if (baseType == JS_EVENT_BUTTON && number >= 0 && number < buttons.length) {
                buttons[number] = value != 0;
                seenButtonsMask |= (1 << Math.min(31, number));
                if (number > maxButtonIndex) {
                    maxButtonIndex = number;
                }
            } else if (baseType == JS_EVENT_AXIS && number >= 0 && number < axes.length) {
                axes[number] = value;
                if (isInit) {
                    initAxes[number] = value;
                }
                seenAxesMask |= (1 << Math.min(15, number));
                if (number > maxAxisIndex) {
                    maxAxisIndex = number;
                }
            }
        }

        synchronized GamepadState toGamepadState(float deadzone, float curveMix) {
            if (disconnected) {
                return null;
            }
            Layout layout = detectLayout();
            float lx = normStick(axes[0]);
            float ly = normStick(axes[1]);
            float rx = 0f;
            float ry = 0f;
            float lt = 0f;
            float rt = 0f;
            float hatX = 0f;
            float hatY = 0f;

            switch (layout) {
                case XBOX_STANDARD -> {
                    lt = normTrigger(axes[2]);
                    rx = normStick(axes[3]);
                    ry = normStick(axes[4]);
                    rt = normTrigger(axes[5]);
                    hatX = normStick(axes[6]);
                    hatY = normStick(axes[7]);
                }
                case SONY_HID_STANDARD -> {
                    rx = normStick(axes[2]);
                    lt = normTrigger(axes[3]);
                    rt = normTrigger(axes[4]);
                    ry = normStick(axes[5]);
                    hatX = normStick(axes[6]);
                    hatY = normStick(axes[7]);
                }
                case DIRECT_4AXIS -> {
                    rx = normStick(axes[2]);
                    ry = normStick(axes[3]);
                    hatX = normStick(axes[4]);
                    hatY = normStick(axes[5]);
                }
            }

            float[] left = GamepadMath.applyRadialDeadzone(lx, ly, deadzone, curveMix);
            float[] right = GamepadMath.applyRadialDeadzone(rx, ry, deadzone, curveMix);

            boolean south = buttons[0];
            boolean east = buttons[1];
            boolean west;
            boolean north;
            boolean lb = buttons[4];
            boolean rb = buttons[5];
            boolean back;
            boolean start;
            boolean l3;
            boolean r3;

            if (layout == Layout.SONY_HID_STANDARD || vendorId == 0x054C || maxButtonIndex >= 11) {
                // hid-sony / hid-playstation js* layout: 2=Triangle(North), 3=Square(West), 6=L2, 7=R2, 8=Share, 9=Opt, 11=L3, 12=R3
                north = buttons[2];
                west = buttons[3];
                if (buttons[6] && lt < 0.05f) lt = 1.0f;
                if (buttons[7] && rt < 0.05f) rt = 1.0f;
                back = buttons[8];
                start = buttons[9];
                l3 = buttons[11];
                r3 = buttons[12];
            } else {
                // Standard Xbox / xpad / SDL js* layout
                west = buttons[2];
                north = buttons[3];
                back = buttons[6];
                start = buttons[7];
                l3 = buttons[9];
                r3 = buttons[10];
            }

            boolean dpadLeft = hatX < -0.5f;
            boolean dpadRight = hatX > 0.5f;
            boolean dpadUp = hatY < -0.5f;
            boolean dpadDown = hatY > 0.5f;

            return GamepadState.builder()
                    .connected(true)
                    .deviceName(name)
                    .backend(GamepadState.BACKEND_LINUX_JS)
                    .leftStick(left[0], left[1])
                    .rightStick(right[0], right[1])
                    .leftTrigger(lt)
                    .rightTrigger(rt)
                    .dpad(dpadUp, dpadDown, dpadLeft, dpadRight)
                    .btnSouth(south)
                    .btnEast(east)
                    .btnWest(west)
                    .btnNorth(north)
                    .btnLB(lb)
                    .btnRB(rb)
                    .btnBack(back)
                    .btnStart(start)
                    .btnL3(l3)
                    .btnR3(r3)
                    .build();
        }

        Layout detectLayout() {
            if (maxAxisIndex <= 5 && initAxes[2] > -12000 && initAxes[3] > -12000 && initAxes[4] > -12000) {
                // Likely 4-axis pad + hat (0..3 sticks, 4..5 hat)
                return Layout.DIRECT_4AXIS;
            }
            // Sony DS4/DualSense on hid-playstation/hid-sony puts Rx/Ry (L2/R2) on axes 3 & 4 (idling near -32767),
            // whereas axis 2 (Right X) idles near 0!
            if (vendorId == 0x054C || (initAxes[3] < -20000 && initAxes[4] < -20000 && Math.abs(initAxes[2]) < 12000)) {
                return Layout.SONY_HID_STANDARD;
            }
            if (initAxes[2] < -20000 && initAxes[5] < -20000) {
                return Layout.XBOX_STANDARD;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("dualshock") || lower.contains("dualsense") || lower.contains("sony") || lower.contains("wireless controller")) {
                return Layout.SONY_HID_STANDARD;
            }
            return Layout.XBOX_STANDARD;
        }

        private static float normStick(short raw) {
            return GamepadMath.normalizeSignedShort(raw);
        }

        private static float normTrigger(short raw) {
            // Linux joydev triggers span -32767 (released) .. +32767 (fully pressed)
            float t = (raw + 32767.0f) / 65534.0f;
            if (t < 0.08f) {
                return 0f;
            }
            return GamepadMath.clamp((t - 0.08f) / 0.92f, 0f, 1f);
        }

        void startReader() {
            Thread t = new Thread(() -> {
                byte[] pkt = new byte[8];
                ByteBuffer bb = ByteBuffer.wrap(pkt).order(ByteOrder.LITTLE_ENDIAN);
                try {
                    while (!disconnected) {
                        int off = 0;
                        while (off < 8) {
                            int r = stream.read(pkt, off, 8 - off);
                            if (r < 0) {
                                disconnected = true;
                                return;
                            }
                            off += r;
                        }
                        bb.rewind();
                        /* int time = */ bb.getInt();
                        short value = bb.getShort();
                        int type = bb.get() & 0xFF;
                        int number = bb.get() & 0xFF;
                        applyJsEvent(type, number, value);
                    }
                } catch (IOException ignored) {
                    disconnected = true;
                } finally {
                    closeStream();
                }
            }, "pou-linux-js-" + id);
            t.setDaemon(true);
            this.readerThread = t;
            t.start();
        }

        void closeStream() {
            disconnected = true;
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private final Map<String, DeviceState> openDevices = new HashMap<>();

    @Override
    public synchronized List<GamepadDeviceInfo> scanConnectedDevices(
            Map<String, GenericGamepadMapping> customMappings,
            GenericGamepadMapping defaultGenericOverride) {
        Set<String> presentIds = new HashSet<>();
        List<GamepadDeviceInfo> list = new ArrayList<>();

        for (int idx = 0; idx < MAX_JS_SLOTS; idx++) {
            Path devPath = Paths.get("/dev/input/js" + idx);
            if (!Files.exists(devPath)) {
                continue;
            }
            String id = "linuxjs:" + idx;
            DeviceState ds = openDevices.get(id);
            if (ds != null && ds.disconnected) {
                ds.closeStream();
                openDevices.remove(id);
                ds = null;
            }
            if (ds == null) {
                String name = readSysfsString(idx, "name", "Linux Gamepad #" + (idx + 1));
                int vid = readSysfsHex(idx, "id/vendor");
                int pid = readSysfsHex(idx, "id/product");
                try {
                    InputStream in = Files.newInputStream(devPath);
                    ds = new DeviceState(id, name, vid, pid, devPath);
                    ds.stream = in;
                    ds.startReader();
                    openDevices.put(id, ds);
                } catch (IOException e) {
                    LOG.log(Level.FINE, "Cannot open {0}: {1}", new Object[] { devPath, e.getMessage() });
                    continue;
                }
            }
            presentIds.add(id);
            list.add(new GamepadDeviceInfo(
                    id,
                    ds.name,
                    GamepadState.BACKEND_LINUX_JS,
                    idx,
                    ds.vendorId,
                    ds.productId));
        }

        // Clean up unplugged entries
        List<String> stale = new ArrayList<>();
        for (String existingId : openDevices.keySet()) {
            if (!presentIds.contains(existingId)) {
                stale.add(existingId);
            }
        }
        for (String id : stale) {
            DeviceState removed = openDevices.remove(id);
            if (removed != null) {
                removed.closeStream();
            }
        }
        return list;
    }

    @Override
    public synchronized GamepadState pollDevice(String deviceId, float deadzone, float curveMix) {
        DeviceState ds = openDevices.get(deviceId);
        if (ds == null || ds.disconnected) {
            return null;
        }
        return ds.toGamepadState(deadzone, curveMix);
    }

    @Override
    public synchronized String getDiagnosticSummary() {
        return "Linux /dev/input/js* (" + openDevices.size() + " open)";
    }

    @Override
    public synchronized void close() {
        for (DeviceState ds : openDevices.values()) {
            ds.closeStream();
        }
        openDevices.clear();
    }

    private static String readSysfsString(int jsIndex, String rel, String fallback) {
        try {
            Path p = Paths.get("/sys/class/input/js" + jsIndex + "/device/" + rel);
            if (Files.isRegularFile(p)) {
                String s = Files.readString(p).trim();
                if (!s.isEmpty()) {
                    return s;
                }
            }
        } catch (IOException ignored) {
        }
        return fallback;
    }

    private static int readSysfsHex(int jsIndex, String rel) {
        String s = readSysfsString(jsIndex, rel, "");
        if (s.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(s.replace("0x", "").replace("0X", ""), 16);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
