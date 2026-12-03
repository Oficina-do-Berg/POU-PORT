package pou.pc.input;

import java.io.Closeable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Background gamepad polling manager supporting XInput and Generic USB/DirectInput (WinMM)
 * controllers with hot-plug detection, idle power saving (500 ms when disconnected), and
 * high-rate polling (120–240 Hz when connected).
 */
public final class GamepadManager implements Closeable {

    private static final Logger LOG = Logger.getLogger(GamepadManager.class.getName());

    public static final int DEFAULT_ACTIVE_POLL_HZ = 160;
    public static final long DEFAULT_IDLE_POLL_MS = 500L;
    public static final long DEFAULT_HOTPLUG_SCAN_MS = 1500L;
    private static final float AUTO_SWITCH_IDLE_THRESHOLD_SEC = 1.0f;

    private final ControllerPoller poller;
    private final CopyOnWriteArrayList<GamepadListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, GenericGamepadMapping> customMappings = new ConcurrentHashMap<>();

    private final Object waitMonitor = new Object();
    private volatile boolean running;
    private Thread pollThread;

    private volatile int activePollHz = DEFAULT_ACTIVE_POLL_HZ;
    private volatile long idlePollMs = DEFAULT_IDLE_POLL_MS;
    private volatile long hotplugScanMs = DEFAULT_HOTPLUG_SCAN_MS;
    private volatile float stickDeadzone = GamepadMath.DEFAULT_STICK_DEADZONE;
    private volatile float curveMix = GamepadMath.DEFAULT_CURVE_MIX;
    private volatile GenericGamepadMapping defaultGenericOverride;

    private volatile GamepadState currentState = GamepadState.DISCONNECTED;
    private volatile List<GamepadDeviceInfo> connectedDevices = List.of();
    private String activeDeviceId;
    private long lastHotplugScanMs = Long.MIN_VALUE;
    private long lastPollNanos;
    private float activeIdleSeconds;

    public GamepadManager() {
        this(createDefaultPoller());
    }

    private static ControllerPoller createDefaultPoller() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return new WindowsControllerPoller();
        }
        if (os.contains("linux")) {
            return new LinuxControllerPoller();
        }
        return new ControllerPoller() {
            @Override
            public List<GamepadDeviceInfo> scanConnectedDevices(
                    Map<String, GenericGamepadMapping> customMappings,
                    GenericGamepadMapping defaultGenericOverride) {
                return List.of();
            }

            @Override
            public GamepadState pollDevice(String deviceId, float deadzone, float curveMix) {
                return null;
            }

            @Override
            public String getDiagnosticSummary() {
                return "No native poller for OS: " + os;
            }
        };
    }

    GamepadManager(ControllerPoller poller) {
        this.poller = Objects.requireNonNull(poller, "poller");
    }

    public void addListener(GamepadListener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    public void removeListener(GamepadListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /** Sets polling rate while a controller is active, clamped to {@code [60, 240]} Hz. */
    public void setActivePollHz(int hz) {
        this.activePollHz = Math.max(60, Math.min(240, hz));
        wakePollThread();
    }

    public int getActivePollHz() {
        return activePollHz;
    }

    public void setIdlePollMs(long idleMs) {
        this.idlePollMs = Math.max(50L, idleMs);
        wakePollThread();
    }

    public void setHotplugScanMs(long hotplugMs) {
        this.hotplugScanMs = Math.max(100L, hotplugMs);
    }

    public void setStickDeadzone(float deadzone) {
        this.stickDeadzone = GamepadMath.clamp(deadzone, 0f, 0.98f);
    }

    public void setCurveMix(float curveMix) {
        this.curveMix = GamepadMath.clamp(curveMix, 0f, 1f);
    }

    /** Registers a custom WinMM button/axis mapping by device ID (e.g. {@code "winmm:0"}) or {@code "VID:PID"} (e.g. {@code "054C:09CC"}). */
    public void setCustomMapping(String deviceIdOrVidPid, GenericGamepadMapping mapping) {
        if (deviceIdOrVidPid == null) {
            return;
        }
        String key = deviceIdOrVidPid.contains(":") && !deviceIdOrVidPid.startsWith("winmm:")
                ? deviceIdOrVidPid.toUpperCase(Locale.ROOT)
                : deviceIdOrVidPid;
        if (mapping == null) {
            customMappings.remove(key);
        } else {
            customMappings.put(key, mapping);
        }
        lastHotplugScanMs = Long.MIN_VALUE;
    }

    public void setDefaultGenericMapping(GenericGamepadMapping mapping) {
        this.defaultGenericOverride = mapping;
        lastHotplugScanMs = Long.MIN_VALUE;
    }

    public GamepadState getCurrentState() {
        return currentState;
    }

    public List<GamepadDeviceInfo> getConnectedControllers() {
        return connectedDevices;
    }

    public String getDiagnosticSummary() {
        return poller.getDiagnosticSummary();
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        lastHotplugScanMs = Long.MIN_VALUE;
        lastPollNanos = System.nanoTime();
        pollThread = new Thread(this::pollLoop, "pou-gamepad-poller");
        pollThread.setDaemon(true);
        pollThread.start();
    }

    public void stop() {
        Thread threadToJoin;
        synchronized (this) {
            if (!running) {
                return;
            }
            running = false;
            threadToJoin = pollThread;
            pollThread = null;
        }
        wakePollThread();
        if (threadToJoin != null && threadToJoin != Thread.currentThread()) {
            try {
                threadToJoin.join(1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void close() {
        stop();
        poller.close();
    }

    /** Executes one synchronous poll/hot-plug cycle (also usable directly by deterministic tests). */
    public synchronized void pollOnce(long nowMs, float dtSec) {
        boolean needsScan = connectedDevices.isEmpty()
                || lastHotplugScanMs == Long.MIN_VALUE
                || (nowMs - lastHotplugScanMs) >= hotplugScanMs;

        if (needsScan) {
            rescanAndReconcile(nowMs);
        }

        if (activeDeviceId == null) {
            return;
        }

        GamepadState polled = poller.pollDevice(activeDeviceId, stickDeadzone, curveMix);
        if (polled == null) {
            // Active device unplugged mid-interval -> immediately rescan and failover
            rescanAndReconcile(nowMs);
            if (activeDeviceId == null) {
                return;
            }
            polled = poller.pollDevice(activeDeviceId, stickDeadzone, curveMix);
            if (polled == null) {
                return;
            }
        }

        if (polled.hasAnyInput()) {
            activeIdleSeconds = 0f;
        } else {
            activeIdleSeconds += Math.max(0f, dtSec);
            if (connectedDevices.size() > 1 && activeIdleSeconds >= AUTO_SWITCH_IDLE_THRESHOLD_SEC) {
                GamepadState switched = trySwitchToActiveOtherDevice();
                if (switched != null) {
                    polled = switched;
                }
            }
        }

        GamepadState prev = this.currentState;
        this.currentState = polled;
        fireStatePolled(prev, polled, dtSec);
    }

    private void rescanAndReconcile(long nowMs) {
        lastHotplugScanMs = nowMs;
        List<GamepadDeviceInfo> discovered = Collections.unmodifiableList(
                poller.scanConnectedDevices(customMappings, defaultGenericOverride));
        this.connectedDevices = discovered;

        GamepadDeviceInfo stillPresent = findDevice(discovered, activeDeviceId);
        if (stillPresent != null) {
            return;
        }

        if (currentState.connected()) {
            String prevName = currentState.deviceName();
            this.currentState = GamepadState.DISCONNECTED;
            this.activeDeviceId = null;
            this.activeIdleSeconds = 0f;
            fireDisconnected(prevName);
        } else {
            this.activeDeviceId = null;
            this.activeIdleSeconds = 0f;
        }

        if (!discovered.isEmpty()) {
            GamepadDeviceInfo next = discovered.get(0);
            activateDevice(next);
        }
    }

    private GamepadState trySwitchToActiveOtherDevice() {
        for (GamepadDeviceInfo dev : connectedDevices) {
            if (dev.id().equals(activeDeviceId)) {
                continue;
            }
            GamepadState candidate = poller.pollDevice(dev.id(), stickDeadzone, curveMix);
            if (candidate != null && candidate.hasAnyInput()) {
                if (currentState.connected()) {
                    String oldName = currentState.deviceName();
                    this.currentState = GamepadState.DISCONNECTED;
                    fireDisconnected(oldName);
                }
                this.activeDeviceId = dev.id();
                this.activeIdleSeconds = 0f;
                fireConnected(dev.name(), dev.backend());
                return candidate;
            }
        }
        return null;
    }

    private void activateDevice(GamepadDeviceInfo dev) {
        this.activeDeviceId = dev.id();
        this.activeIdleSeconds = 0f;
        GamepadState initial = poller.pollDevice(dev.id(), stickDeadzone, curveMix);
        if (initial == null) {
            initial = GamepadState.builder()
                    .deviceName(dev.name())
                    .backend(dev.backend())
                    .build();
        }
        this.currentState = initial;
        fireConnected(dev.name(), dev.backend());
    }

    private static GamepadDeviceInfo findDevice(List<GamepadDeviceInfo> list, String id) {
        if (id == null) {
            return null;
        }
        for (GamepadDeviceInfo d : list) {
            if (d.id().equals(id)) {
                return d;
            }
        }
        return null;
    }

    private void pollLoop() {
        while (running) {
            try {
                long nowNanos = System.nanoTime();
                float dtSec = Math.min(0.1f, Math.max(0f, (nowNanos - lastPollNanos) / 1_000_000_000.0f));
                lastPollNanos = nowNanos;

                pollOnce(nowNanos / 1_000_000L, dtSec);

                long sleepMs = connectedDevices.isEmpty()
                        ? idlePollMs
                        : Math.max(4L, Math.round(1000.0 / activePollHz));
                synchronized (waitMonitor) {
                    if (running) {
                        waitMonitor.wait(sleepMs);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Throwable t) {
                LOG.log(Level.WARNING, "Gamepad poll cycle failed: {0}", t.getMessage());
            }
        }
    }

    private void wakePollThread() {
        synchronized (waitMonitor) {
            waitMonitor.notifyAll();
        }
    }

    private void fireConnected(String name, String backend) {
        for (GamepadListener l : listeners) {
            l.onControllerConnected(name, backend);
        }
    }

    private void fireDisconnected(String name) {
        for (GamepadListener l : listeners) {
            l.onControllerDisconnected(name);
        }
    }

    private void fireStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
        for (GamepadListener l : listeners) {
            l.onStatePolled(prev, curr, dtSec);
        }
    }
}
