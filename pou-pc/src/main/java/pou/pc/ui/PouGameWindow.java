package pou.pc.ui;

import android.graphics.Canvas;
import android.view.MotionEvent;
import pou.pc.achievements.PouAchievementManager;
import pou.pc.core.PouRuntimeConfig;
import pou.pc.input.ConsoleFocusRenderer;
import pou.pc.input.ConsoleGamepadController;
import pou.pc.input.GamepadListener;
import pou.pc.input.GamepadManager;
import pou.pc.input.GamepadState;
import pou.pc.input.TwoPointerTouchBridge;
import pou.pc.res.ArscTable;
import pou.pc.runtime.FramePacer;
import pou.pc.runtime.HighFpsClockHook;
import pou.pc.runtime.PouCheatManager;
import pou.pc.runtime.PouGameSession;
import pou.pc.runtime.PouSettings;

import javax.imageio.ImageIO;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Transparency;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferStrategy;
import java.awt.image.BufferedImage;
import java.awt.image.VolatileImage;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GPU-accelerated desktop window for Pou PC featuring:
 * <ul>
 *   <li>Active {@link java.awt.Canvas} + {@link BufferStrategy} + D3D {@link VolatileImage} rendering
 *       supporting unlocked high frame rates (Auto Monitor Hz / 60 / 120 / 144 / 165 / 240 / Unlimited).</li>
 *   <li>Native Widescreen 16:9 (default), Ultrawide / Free Window, and Classic Portrait modes.</li>
 *   <li>Universal XInput + DirectInput/WinMM generic controller support with hot-plug, analog tilt,
 *       trigger multi-touch pedals, and an on-screen virtual cursor.</li>
 * </ul>
 */
public final class PouGameWindow extends JFrame {

    private static final String WINDOW_TITLE = "Pou PC — Ported by Berg";
    private static final String GITHUB_URL = "https://github.com/Oficina-do-Berg";
    private static final double PORTRAIT_RATIO = 1080.0 / 1800.0;
    private static final double WIDESCREEN_RATIO = 16.0 / 9.0;
    private static final long MOUSE_IDLE_HIDE_MS = 2500L;
    private static final int MOUSE_WAKE_DISTANCE_PX = 3;

    static {
        // Ensure Swing JMenuBar dropdowns render cleanly over heavyweight java.awt.Canvas
        JPopupMenu.setDefaultLightWeightPopupEnabled(false);
        ToolTipManager.sharedInstance().setLightWeightPopupEnabled(false);
    }

    private final PouGameSession session;
    private final PouSettings settings;
    private final Runnable onSwitchApkRequested;
    private final ActiveGameCanvas gameCanvas;
    private final GamepadManager gamepadManager;
    private final ConsoleGamepadController consoleController;
    private final PouCheatManager cheatManager;
    private final PouAchievementManager achievementManager;
    private javax.swing.Timer cheatToggleTimer;
    private javax.swing.Timer achievementPollTimer;
    private javax.swing.Timer keyboardTickTimer;
    private long lastKeyboardTickNs = 0L;

    private boolean fullscreen = false;
    private volatile PouSettings.DisplayMode displayMode;
    private volatile boolean showFpsOsd;
    private int currentRequestedOrientation = 1; // 1 = portrait, 0 = landscape
    private Rectangle windowedBounds;

    // Menu references kept in sync with hotkeys & hot-plug events
    private final Map<PouSettings.DisplayMode, JRadioButtonMenuItem> displayModeItems = new EnumMap<>(PouSettings.DisplayMode.class);
    private final Map<FramePacer.FpsMode, JRadioButtonMenuItem> fpsModeItems = new EnumMap<>(FramePacer.FpsMode.class);
    private JCheckBoxMenuItem fpsOsdCheckItem;
    private JMenuItem controllerStatusItem;

    // Viewport geometry (volatile for zero-lock reads on render thread)
    private volatile int vpX = 0;
    private volatile int vpY = 0;
    private volatile int vpW = 1280;
    private volatile int vpH = 720;
    private volatile double dpiScaleX = 1.0;
    private volatile double dpiScaleY = 1.0;

    // Unified touch / pedal / tilt / WASD input state
    private final Object inputLock = new Object();
    private final TwoPointerTouchBridge pedalTouchBridge;
    private boolean mouseDown = false;
    private float mouseTouchX = 0f;
    private float mouseTouchY = 0f;
    private boolean kbLeftPedal = false;
    private boolean kbRightPedal = false;
    private boolean gpLeftPedal = false;
    private boolean gpRightPedal = false;
    private boolean effectiveLeftPedal = false;
    private boolean effectiveRightPedal = false;
    private boolean keyA = false;
    private boolean keyLeft = false;
    private boolean keyD = false;
    private boolean keyRight = false;
    private boolean keyW = false;
    private boolean keyUp = false;
    private boolean keyS = false;
    private boolean keyDown = false;
    private boolean keySpace = false;

    // Connected gamepad display info (persisted across menu bar locale rebuilds)
    private volatile String connectedControllerName = null;
    private volatile String connectedControllerBackend = null;

    // Auto-hide mouse cursor on inactivity or gamepad usage
    private final Cursor blankCursor = createBlankCursor();
    private volatile long lastMouseActivityMs = System.currentTimeMillis();
    private volatile long cursorHiddenAtMs = 0L;
    private volatile boolean cursorHidden = false;
    private int lastMouseMoveX = Integer.MIN_VALUE;
    private int lastMouseMoveY = Integer.MIN_VALUE;
    private javax.swing.Timer mouseIdleTimer;

    // Toast overlay
    private volatile String activeToastText = null;
    private volatile long toastExpireTimeMs = 0L;
    private volatile boolean pendingRestartInPlace = false;
    private final Object lifecycleLock = new Object();
    private javax.swing.Timer deferredFinishTimer = null;

    public PouGameWindow(PouGameSession session, PouSettings settings, Runnable onSwitchApkRequested) {
        super(WINDOW_TITLE);
        this.session = session;
        this.settings = settings;
        this.onSwitchApkRequested = onSwitchApkRequested;
        this.displayMode = settings.getDisplayMode();
        this.showFpsOsd = settings.isShowFpsOsd();
        this.cheatManager = new PouCheatManager(session);
        this.achievementManager = new PouAchievementManager(session);

        session.getFramePacer().setMode(settings.getFpsMode());
        session.getRuntimeConfig().setAutoSwapDisplayMetricsOnOrientation(
                this.displayMode == PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO);

        this.gameCanvas = new ActiveGameCanvas();
        this.pedalTouchBridge = new TwoPointerTouchBridge(session::dispatchMotionEvent);
        this.consoleController = new ConsoleGamepadController(
                session,
                (leftDown, rightDown) -> {
                    synchronized (inputLock) {
                        gpLeftPedal = leftDown;
                        gpRightPedal = rightDown;
                        reconcilePedalsLocked();
                    }
                },
                this::showToast);
        this.gamepadManager = new GamepadManager();

        setTitle(WINDOW_TITLE);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        loadApkWindowIcon();
        setJMenuBar(buildMenuBar());
        add(gameCanvas, BorderLayout.CENTER);

        Dimension initialSize = computeIdealWindowedPanelSize(this.displayMode, 1);
        gameCanvas.setPreferredSize(initialSize);
        pack();
        setLocationRelativeTo(null);
        this.windowedBounds = getBounds();

        updateMonitorRefreshRate();
        session.setPresentationHost(gameCanvas);

        wireRuntimeCallbacks();
        wireInputHandlers();
        wireGamepadManager();
        startMouseIdleAutoHide();
        startKeyboardTickTimer();
        startCheatToggleTimer();
        startAchievementPollTimer();

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                updateMonitorRefreshRate();
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdownAndExit();
            }

            @Override
            public void windowIconified(WindowEvent e) {
                // Save Pou's state + wall clock when minimized so offline time tracks cleanly
                session.requestBackgroundSave();
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
                // Apply real-time wall-clock progression if minimized for a while
                session.catchUpRealtimeClockNow(120L);
            }

            @Override
            public void windowDeactivated(WindowEvent e) {
                releaseAllKeyboardState();
            }
        });

        session.setOnOfflineTimeApplied(elapsedSec ->
                showToast(pou.pc.input.ConsoleUiLocale.formatOfflineReturnToast(elapsedSec)));
        if (session.getLastOfflineElapsedSeconds() >= 120L) {
            showToast(pou.pc.input.ConsoleUiLocale.formatOfflineReturnToast(session.getLastOfflineElapsedSeconds()));
        }
    }

    private void wireGamepadManager() {
        gamepadManager.addListener(consoleController);
        gamepadManager.addListener(new GamepadListener() {
            @Override
            public void onControllerConnected(String deviceName, String backend) {
                String shortBackend;
                if (backend != null && backend.contains("XInput")) {
                    shortBackend = "XInput";
                } else if (backend != null && backend.contains("Linux")) {
                    shortBackend = "Linux USB/BT";
                } else {
                    shortBackend = "USB/Generic";
                }
                connectedControllerName = deviceName;
                connectedControllerBackend = shortBackend;
                showToast(pou.pc.input.ConsoleUiLocale.ui("menu.connectedPrefix") + ": " + deviceName + " (" + shortBackend + ")");
                SwingUtilities.invokeLater(PouGameWindow.this::updateControllerStatusLabel);
            }

            @Override
            public void onControllerDisconnected(String deviceName) {
                connectedControllerName = null;
                connectedControllerBackend = null;
                showToast("Gamepad: " + deviceName);
                SwingUtilities.invokeLater(PouGameWindow.this::updateControllerStatusLabel);
            }

            @Override
            public void onStatePolled(GamepadState prev, GamepadState curr, float dtSec) {
                if (curr != null && curr.hasAnyInput()) {
                    hideMouseCursor();
                }
            }
        });
        gamepadManager.start();
    }

    private void updateControllerStatusLabel() {
        if (controllerStatusItem == null) {
            return;
        }
        if (connectedControllerName != null) {
            controllerStatusItem.setText(pou.pc.input.ConsoleUiLocale.ui("menu.connectedPrefix")
                    + ": " + connectedControllerName + " [" + connectedControllerBackend + "]");
        } else {
            controllerStatusItem.setText(pou.pc.input.ConsoleUiLocale.ui("menu.noController"));
        }
    }

    private JMenuBar buildMenuBar() {
        displayModeItems.clear();
        fpsModeItems.clear();
        JMenuBar bar = new JMenuBar();

        // --- GAME ---
        JMenu gameMenu = new JMenu(pou.pc.input.ConsoleUiLocale.ui("menu.game"));
        JMenuItem backItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.back"));
        backItem.addActionListener(e -> session.dispatchBackKey());

        JMenuItem achievementsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.achievements"));
        achievementsItem.addActionListener(e -> {
            AchievementsDialog dlg = new AchievementsDialog(this, achievementManager);
            dlg.setVisible(true);
            gameCanvas.requestFocusInWindow();
        });

        JMenuItem openSavesItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.openSaves"));
        openSavesItem.addActionListener(e -> openPathCrossPlatform(session.getRuntimeConfig().getSaveRoot().toString()));

        JMenuItem switchApkItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.switchApk"));
        switchApkItem.addActionListener(e -> {
            if (onSwitchApkRequested != null) {
                stopMouseIdleAutoHide();
                stopCheatToggleTimer();
                stopAchievementPollTimer();
                dispose();
                new Thread(() -> {
                    achievementManager.close();
                    gamepadManager.close();
                    consoleController.close();
                    session.close();
                    SwingUtilities.invokeLater(onSwitchApkRequested);
                }, "pou-switch-apk").start();
            }
        });

        JMenuItem exitItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.exit"));
        exitItem.addActionListener(e -> shutdownAndExit());

        gameMenu.add(backItem);
        gameMenu.add(achievementsItem);
        gameMenu.addSeparator();
        gameMenu.add(openSavesItem);
        if (onSwitchApkRequested != null) {
            gameMenu.add(switchApkItem);
        }
        gameMenu.addSeparator();
        gameMenu.add(exitItem);

        // --- SCREEN / WIDESCREEN ---
        JMenu viewMenu = new JMenu(pou.pc.input.ConsoleUiLocale.ui("menu.view"));
        ButtonGroup displayGroup = new ButtonGroup();
        for (PouSettings.DisplayMode dm : PouSettings.DisplayMode.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(dm.getLabel(), dm == this.displayMode);
            item.addActionListener(e -> applyDisplayMode(dm));
            displayGroup.add(item);
            displayModeItems.put(dm, item);
            viewMenu.add(item);
        }
        viewMenu.addSeparator();

        JMenuItem fsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.fullscreen"));
        fsItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0));
        fsItem.addActionListener(e -> toggleFullscreen());
        viewMenu.add(fsItem);

        JMenuItem cycleModeItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.cycleMode"));
        cycleModeItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F10, 0));
        cycleModeItem.addActionListener(e -> applyDisplayMode(this.displayMode.next()));
        viewMenu.add(cycleModeItem);

        // --- FPS ---
        JMenu fpsMenu = new JMenu("FPS");
        ButtonGroup fpsGroup = new ButtonGroup();
        FramePacer.FpsMode currentFpsMode = settings.getFpsMode();
        for (FramePacer.FpsMode fm : FramePacer.FpsMode.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(fm.getLabel(), fm == currentFpsMode);
            item.addActionListener(e -> applyFpsMode(fm));
            fpsGroup.add(item);
            fpsModeItems.put(fm, item);
            fpsMenu.add(item);
        }
        fpsMenu.addSeparator();

        fpsOsdCheckItem = new JCheckBoxMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.fpsOsd"), this.showFpsOsd);
        fpsOsdCheckItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0));
        fpsOsdCheckItem.addActionListener(e -> toggleFpsOsd());
        fpsMenu.add(fpsOsdCheckItem);

        // --- CONTROLS / GAMEPAD ---
        JMenu controlsMenu = new JMenu(pou.pc.input.ConsoleUiLocale.ui("menu.controls"));
        controllerStatusItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.noController"));
        controllerStatusItem.setEnabled(false);
        updateControllerStatusLabel();
        controlsMenu.add(controllerStatusItem);
        controlsMenu.addSeparator();

        JMenuItem controlsHelpItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("menu.controlsHelp"));
        controlsHelpItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        controlsHelpItem.addActionListener(e -> showControlsDialog());
        controlsMenu.add(controlsHelpItem);

        // --- LANGUAGE ---
        JMenu langMenu = new JMenu(pou.pc.input.ConsoleUiLocale.ui("menu.language"));
        String activeLang = pou.pc.input.ConsoleUiLocale.activeLang();
        String[][] langs = {
                { pou.pc.input.ConsoleUiLocale.ui("menu.langSystem"), "", "" },
                { "Português (Brasil)", "pt", "BR" },
                { "English", "en", "" },
                { "Español", "es", "" },
                { "Français", "fr", "" },
                { "Deutsch", "de", "" },
                { "Italiano", "it", "" },
                { "Čeština", "cs", "" },
                { "Polski", "pl", "" },
                { "Русский", "ru", "" },
                { "Türkçe", "tr", "" },
                { "Nederlands", "nl", "" },
                { "日本語", "ja", "" },
                { "한국어", "ko", "" },
                { "中文", "zh", "CN" }
        };
        ButtonGroup langGroup = new ButtonGroup();
        for (String[] entry : langs) {
            boolean selected = !entry[1].isEmpty() && entry[1].equals(activeLang);
            JRadioButtonMenuItem langItem = new JRadioButtonMenuItem(entry[0], selected);
            final String code = entry[1];
            final String country = entry[2];
            langItem.addActionListener(e -> switchLanguageSeamlessly(code, country));
            langGroup.add(langItem);
            langMenu.add(langItem);
        }

        // --- CHEATS ---
        JMenu cheatsMenu = buildCheatsMenu();

        // --- GITHUB ---
        JButton githubBtn = new JButton("GitHub");
        githubBtn.setToolTipText(GITHUB_URL);
        githubBtn.setFocusable(false);
        githubBtn.setOpaque(false);
        githubBtn.setContentAreaFilled(false);
        githubBtn.setBorderPainted(false);
        githubBtn.setMargin(new Insets(2, 6, 2, 6));
        githubBtn.setFont(gameMenu.getFont());
        githubBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        githubBtn.addActionListener(e -> openGithubLink());

        bar.add(gameMenu);
        bar.add(viewMenu);
        bar.add(fpsMenu);
        bar.add(controlsMenu);
        bar.add(langMenu);
        bar.add(cheatsMenu);
        bar.add(githubBtn);
        return bar;
    }

    private void openGithubLink() {
        openUriOrPathCrossPlatform(GITHUB_URL, true);
        gameCanvas.requestFocusInWindow();
    }

    private static void openPathCrossPlatform(String path) {
        openUriOrPathCrossPlatform(path, false);
    }

    private static void openUriOrPathCrossPlatform(String target, boolean isUri) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop dt = Desktop.getDesktop();
                if (isUri && dt.isSupported(Desktop.Action.BROWSE)) {
                    dt.browse(URI.create(target));
                    return;
                }
                if (!isUri && dt.isSupported(Desktop.Action.OPEN)) {
                    dt.open(new java.io.File(target));
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                if (isUri) {
                    new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", target).start();
                } else {
                    new ProcessBuilder("explorer.exe", target).start();
                }
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", target).start();
            } else {
                new ProcessBuilder("xdg-open", target).start();
            }
        } catch (Exception ignored) {
        }
    }

    private JMenu buildCheatsMenu() {
        JMenu cheatsMenu = new JMenu(pou.pc.input.ConsoleUiLocale.ui("menu.cheats"));

        // 1. Coins
        JMenuItem add1k = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.addCoins1k"));
        add1k.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.addCoins(1_000)) {
                showToast("+1.000  (Total: " + cheatManager.getCoins() + ")");
            }
        }));
        JMenuItem add10k = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.addCoins10k"));
        add10k.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.addCoins(10_000)) {
                showToast("+10.000  (Total: " + cheatManager.getCoins() + ")");
            }
        }));
        JMenuItem add100k = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.addCoins100k"));
        add100k.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.addCoins(100_000)) {
                showToast("+100.000  (Total: " + cheatManager.getCoins() + ")");
            }
        }));
        JMenuItem setCoinsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.setCoins"));
        setCoinsItem.addActionListener(e -> {
            String cur = Integer.toString(cheatManager.getCoins());
            String input = JOptionPane.showInputDialog(
                    this,
                    pou.pc.input.ConsoleUiLocale.ui("cheat.setCoinsPrompt"),
                    cur);
            if (input != null && !input.isBlank()) {
                try {
                    int val = Integer.parseInt(input.trim().replace(".", "").replace(",", ""));
                    runCheatAsync(() -> {
                        if (cheatManager.setCoins(val)) {
                            showToast("Coins: " + cheatManager.getCoins());
                        }
                    });
                } catch (NumberFormatException ignored) {
                }
            }
            gameCanvas.requestFocusInWindow();
        });
        JCheckBoxMenuItem infCoinsItem = new JCheckBoxMenuItem(
                pou.pc.input.ConsoleUiLocale.ui("cheat.infiniteCoins"),
                settings.isCheatInfiniteCoins());
        infCoinsItem.addActionListener(e -> {
            boolean on = infCoinsItem.isSelected();
            settings.setCheatInfiniteCoins(on);
            if (on) {
                runCheatAsync(() -> cheatManager.tickActiveToggles(true, settings.isCheatInfiniteStats()));
            }
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.infiniteCoins") + ": " + (on ? "ON" : "OFF"));
        });

        cheatsMenu.add(add1k);
        cheatsMenu.add(add10k);
        cheatsMenu.add(add100k);
        cheatsMenu.add(setCoinsItem);
        cheatsMenu.add(infCoinsItem);
        cheatsMenu.addSeparator();

        // 2. Status & Care
        JMenuItem maxStatsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.maxAllStats"));
        maxStatsItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.maxAllStatsAndCare(true)) {
                showToast("Pou 100%!");
            }
        }));
        JCheckBoxMenuItem infStatsItem = new JCheckBoxMenuItem(
                pou.pc.input.ConsoleUiLocale.ui("cheat.infiniteStats"),
                settings.isCheatInfiniteStats());
        infStatsItem.addActionListener(e -> {
            boolean on = infStatsItem.isSelected();
            settings.setCheatInfiniteStats(on);
            if (on) {
                runCheatAsync(() -> cheatManager.maxAllStatsAndCare(true));
            }
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.infiniteStats") + ": " + (on ? "ON" : "OFF"));
        });
        JMenuItem cleanPoopsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.cleanPoops"));
        cleanPoopsItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.cleanPoopsAndDirt()) {
                showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.cleanPoops"));
            }
        }));
        JMenuItem waterGardenItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.waterGarden"));
        waterGardenItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.waterGardenFlowers()) {
                showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.waterGarden"));
            }
        }));

        cheatsMenu.add(maxStatsItem);
        cheatsMenu.add(infStatsItem);
        cheatsMenu.add(cleanPoopsItem);
        cheatsMenu.add(waterGardenItem);
        cheatsMenu.addSeparator();

        // 3. Level & Size
        JMenuItem lvl1Item = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.levelUp1"));
        lvl1Item.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.levelUpBy(1)) {
                showToast("Level " + cheatManager.getLevel());
            }
        }));
        JMenuItem lvl10Item = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.levelUp10"));
        lvl10Item.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.levelUpBy(10)) {
                showToast("Level " + cheatManager.getLevel());
            }
        }));
        JMenuItem maxLvlItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.maxLevel"));
        maxLvlItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.setLevel(cheatManager.getMaxLevel())) {
                showToast("Level " + cheatManager.getLevel());
            }
        }));
        JMenuItem babyItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.makeBaby"));
        babyItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.setPouAgeSize(0.5f)) {
                showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.makeBaby"));
            }
        }));
        JMenuItem adultItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.makeAdult"));
        adultItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.setPouAgeSize(1.0f)) {
                showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.makeAdult"));
            }
        }));
        JMenuItem burnFatItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.burnFat"));
        burnFatItem.addActionListener(e -> runCheatAsync(() -> {
            if (cheatManager.burnFat()) {
                showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.burnFat"));
            }
        }));

        cheatsMenu.add(lvl1Item);
        cheatsMenu.add(lvl10Item);
        cheatsMenu.add(maxLvlItem);
        cheatsMenu.add(babyItem);
        cheatsMenu.add(adultItem);
        cheatsMenu.add(burnFatItem);
        cheatsMenu.addSeparator();

        // 4. Shop, Inventory & Achievements
        JMenuItem unlockShopItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.unlockAllShop"));
        unlockShopItem.addActionListener(e -> runCheatAsync(() -> {
            int n = cheatManager.unlockAllShopItems();
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.unlockAllShop") + " (" + n + ")");
        }));
        JMenuItem addPotionsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.addAllPotions"));
        addPotionsItem.addActionListener(e -> runCheatAsync(() -> {
            int n = cheatManager.addAllPotions(99);
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.addAllPotions") + " (" + n + ")");
        }));
        JMenuItem addFoodsItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.addAllFoods"));
        addFoodsItem.addActionListener(e -> runCheatAsync(() -> {
            int n = cheatManager.addAllFoods(99);
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.addAllFoods") + " (" + n + ")");
        }));
        JMenuItem unlockAchItem = new JMenuItem(pou.pc.input.ConsoleUiLocale.ui("cheat.unlockAchievements"));
        unlockAchItem.addActionListener(e -> runCheatAsync(() -> {
            int n = cheatManager.unlockAllAchievements();
            showToast(pou.pc.input.ConsoleUiLocale.ui("cheat.unlockAchievements") + " (+" + n + ")");
        }));

        cheatsMenu.add(unlockShopItem);
        cheatsMenu.add(addPotionsItem);
        cheatsMenu.add(addFoodsItem);
        cheatsMenu.add(unlockAchItem);
        return cheatsMenu;
    }

    private void runCheatAsync(Runnable action) {
        achievementManager.notifyCasual("cheat_menu");
        Thread t = new Thread(() -> {
            try {
                action.run();
            } catch (Throwable ignored) {
            }
        }, "pou-cheat-action");
        t.setDaemon(true);
        t.start();
        gameCanvas.requestFocusInWindow();
    }

    private void startAchievementPollTimer() {
        achievementPollTimer = new javax.swing.Timer(1000, e -> {
            Thread t = new Thread(() -> {
                try {
                    achievementManager.pollAndEvaluate();
                } catch (Throwable ignored) {
                }
            }, "pou-ach-poll");
            t.setDaemon(true);
            t.start();
        });
        achievementPollTimer.setRepeats(true);
        achievementPollTimer.start();
    }

    private void stopAchievementPollTimer() {
        if (achievementPollTimer != null) {
            achievementPollTimer.stop();
        }
    }

    private void startCheatToggleTimer() {
        cheatToggleTimer = new javax.swing.Timer(1500, e -> {
            boolean infCoins = settings.isCheatInfiniteCoins();
            boolean infStats = settings.isCheatInfiniteStats();
            if (infCoins || infStats) {
                runCheatAsync(() -> cheatManager.tickActiveToggles(infCoins, infStats));
            }
        });
        cheatToggleTimer.setRepeats(true);
        cheatToggleTimer.start();
    }

    private void stopCheatToggleTimer() {
        if (cheatToggleTimer != null) {
            cheatToggleTimer.stop();
        }
    }

    private void switchLanguageSeamlessly(String langCode, String countryCode) {
        triggerSeamlessRestart(langCode != null ? langCode : "", countryCode != null ? countryCode : "");
    }

    private void rebuildUiForActiveLocale() {
        setTitle(WINDOW_TITLE);
        setJMenuBar(buildMenuBar());
        updateMonitorRefreshRate();
        revalidate();
        repaint();
    }

    private void applyDisplayMode(PouSettings.DisplayMode mode) {
        if (mode == null) {
            return;
        }
        this.displayMode = mode;
        settings.setDisplayMode(mode);
        session.getRuntimeConfig().setAutoSwapDisplayMetricsOnOrientation(
                mode == PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO);

        JRadioButtonMenuItem radio = displayModeItems.get(mode);
        if (radio != null) {
            radio.setSelected(true);
        }
        showToast("Tela: " + mode.getLabel());

        if (!fullscreen && (getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0) {
            Dimension ideal = computeIdealWindowedPanelSize(mode, currentRequestedOrientation);
            gameCanvas.setPreferredSize(ideal);
            pack();
            keepWindowOnScreen();
        }
        gameCanvas.updateSurfaceDimensions(true);
        gameCanvas.requestFocusInWindow();
    }

    private void applyFpsMode(FramePacer.FpsMode mode) {
        if (mode == null) {
            return;
        }
        settings.setFpsMode(mode);
        session.getFramePacer().setMode(mode);
        JRadioButtonMenuItem radio = fpsModeItems.get(mode);
        if (radio != null) {
            radio.setSelected(true);
        }
        String label = mode == FramePacer.FpsMode.AUTO_MONITOR
                ? "FPS: Auto (" + session.getFramePacer().getMonitorRefreshHz() + " Hz)"
                : "FPS: " + mode.getLabel();
        showToast(label);
    }

    private void toggleFpsOsd() {
        this.showFpsOsd = !this.showFpsOsd;
        settings.setShowFpsOsd(this.showFpsOsd);
        if (fpsOsdCheckItem != null) {
            fpsOsdCheckItem.setSelected(this.showFpsOsd);
        }
    }

    private void updateMonitorRefreshRate() {
        try {
            GraphicsConfiguration gc = getGraphicsConfiguration();
            if (gc == null) {
                gc = GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getDefaultScreenDevice().getDefaultConfiguration();
            }
            int hz = gc.getDevice().getDisplayMode().getRefreshRate();
            if (hz <= 0) {
                hz = 60;
            }
            session.getFramePacer().setMonitorRefreshHz(hz);
            JRadioButtonMenuItem autoItem = fpsModeItems.get(FramePacer.FpsMode.AUTO_MONITOR);
            if (autoItem != null) {
                autoItem.setText("Auto (Monitor " + hz + " Hz)");
            }
        } catch (Exception ignored) {
        }
    }

    private void loadApkWindowIcon() {
        try {
            PouRuntimeConfig cfg = session.getRuntimeConfig();
            BufferedImage baseIcon = null;
            for (String candidate : new String[] { "res/2c.png", "assets/images/pou/icon150.png" }) {
                try (InputStream in = cfg.openApkEntry(candidate)) {
                    if (in != null) {
                        baseIcon = ImageIO.read(in);
                        if (baseIcon != null) {
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (baseIcon != null) {
                int[] sizes = { 16, 24, 32, 48, 64, 128, 256 };
                List<Image> icons = new ArrayList<>(sizes.length);
                for (int sz : sizes) {
                    BufferedImage scaled = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = scaled.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.drawImage(baseIcon, 0, 0, sz, sz, null);
                    g.dispose();
                    icons.add(scaled);
                }
                setIconImages(icons);
            }
        } catch (Exception ignored) {
        }
    }

    private void wireRuntimeCallbacks() {
        PouRuntimeConfig cfg = session.getRuntimeConfig();
        cfg.addOrientationListener(requestedOrientation -> SwingUtilities.invokeLater(() -> {
            int normalized = (requestedOrientation == 0) ? 0 : 1;
            if (normalized != currentRequestedOrientation) {
                currentRequestedOrientation = normalized;
                if (displayMode == PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO) {
                    if (!fullscreen && (getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0) {
                        Dimension ideal = computeIdealWindowedPanelSize(displayMode, normalized);
                        gameCanvas.setPreferredSize(ideal);
                        pack();
                        keepWindowOnScreen();
                    }
                    gameCanvas.updateSurfaceDimensions(true);
                } else {
                    // Keep widescreen desktop surface untouched and ensure DisplayMetrics stays synced
                    session.syncDisplayMetricsToSurface();
                }
            }
        }));

        cfg.addToastListener((text, duration) -> {
            if (text != null) {
                showToast(text.toString());
            }
        });

        cfg.addIntentListener(intent -> {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            String compClass = intent.getComponentClass() != null ? intent.getComponentClass().getName() : null;
            boolean isSelfRestart = "android.intent.action.MAIN".equals(action)
                    || "me.pou.app.App".equals(compClass);
            if (isSelfRestart) {
                triggerSeamlessRestart();
            }
        });

        cfg.setFinishCallback(() -> {
            // Pou's language switcher (App.W0) calls finish() immediately followed by startActivity(MAIN).
            // Defer actual app exit briefly so a self-restart Intent cancels exit and hot-reloads in place!
            synchronized (lifecycleLock) {
                if (pendingRestartInPlace) {
                    return;
                }
                if (deferredFinishTimer != null) {
                    deferredFinishTimer.stop();
                }
                deferredFinishTimer = new javax.swing.Timer(140, e -> {
                    synchronized (lifecycleLock) {
                        if (pendingRestartInPlace) {
                            return;
                        }
                    }
                    shutdownAndExit();
                });
                deferredFinishTimer.setRepeats(false);
                deferredFinishTimer.start();
            }
        });
    }

    private void triggerSeamlessRestart() {
        triggerSeamlessRestart(null, null);
    }

    private void triggerSeamlessRestart(String overrideLang, String overrideCountry) {
        synchronized (lifecycleLock) {
            if (pendingRestartInPlace) {
                return;
            }
            pendingRestartInPlace = true;
            if (deferredFinishTimer != null) {
                deferredFinishTimer.stop();
                deferredFinishTimer = null;
            }
        }
        new Thread(() -> {
            try {
                // Allow App.W0() to exit synchronized(AppView.c) cleanly before swapping Activity
                Thread.sleep(60L);
                session.restartInPlace(overrideLang, overrideCountry);
                SwingUtilities.invokeLater(() -> {
                    rebuildUiForActiveLocale();
                    gameCanvas.updateSurfaceDimensions(true);
                    gameCanvas.requestFocusInWindow();
                });
            } catch (Throwable t) {
                System.err.println("[PouPC] Seamless restart failed: " + t.getMessage());
                t.printStackTrace(System.err);
            } finally {
                synchronized (lifecycleLock) {
                    pendingRestartInPlace = false;
                }
            }
        }, "pou-seamless-restart").start();
    }

    private void showToast(String msg) {
        this.activeToastText = msg;
        this.toastExpireTimeMs = System.currentTimeMillis() + 2800L;
    }

    private Dimension computeIdealWindowedPanelSize(PouSettings.DisplayMode mode, int orientation) {
        Rectangle usable = getUsableScreenBounds();
        if (mode == PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO && orientation == 1) {
            int maxH = (int) (usable.height * 0.84);
            int h = Math.min(maxH, 860);
            int w = (int) Math.round(h * PORTRAIT_RATIO);
            return new Dimension(Math.max(360, w), Math.max(540, h));
        }
        // Widescreen 16:9 / Ultrawide default desktop window
        int maxH = (int) (usable.height * 0.82);
        int maxW = (int) (usable.width * 0.85);
        int h = Math.min(maxH, 720);
        int w = (int) Math.round(h * WIDESCREEN_RATIO);
        if (w > maxW) {
            w = maxW;
            h = (int) Math.round(w / WIDESCREEN_RATIO);
        }
        return new Dimension(Math.max(640, w), Math.max(360, h));
    }

    private Rectangle getUsableScreenBounds() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            gc = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
        }
        Rectangle bounds = gc.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        return new Rectangle(
                bounds.x + insets.left,
                bounds.y + insets.top,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom);
    }

    private void keepWindowOnScreen() {
        Rectangle usable = getUsableScreenBounds();
        int x = Math.max(usable.x, Math.min(getX(), usable.x + usable.width - getWidth()));
        int y = Math.max(usable.y, Math.min(getY(), usable.y + usable.height - getHeight()));
        setLocation(x, y);
    }

    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        GraphicsDevice device = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
        dispose();
        if (fullscreen) {
            windowedBounds = getBounds();
            setUndecorated(true);
            getJMenuBar().setVisible(false);
            if (device.isFullScreenSupported()) {
                device.setFullScreenWindow(this);
            } else {
                setExtendedState(JFrame.MAXIMIZED_BOTH);
                setVisible(true);
            }
        } else {
            if (device.getFullScreenWindow() == this) {
                device.setFullScreenWindow(null);
            }
            setUndecorated(false);
            getJMenuBar().setVisible(true);
            setExtendedState(JFrame.NORMAL);
            if (windowedBounds != null) {
                setBounds(windowedBounds);
            }
            setVisible(true);
        }
        gameCanvas.invalidateGraphics();
        if (cursorHidden) {
            gameCanvas.setCursor(blankCursor);
        }
        gameCanvas.requestFocusInWindow();
        gameCanvas.updateSurfaceDimensions(true);
    }

    private void showControlsDialog() {
        String help = """
                Controles do Pou PC (Mouse, Teclado e Controles/Gamepads):

                [Mouse & Teclado]
                • Mouse (Clique, Arraste e Scroll): Alimentar, dar banho, jogar bolas e rolar menus
                • WASD / Setas (← → ↑ ↓) / Espaço — Controle inteligente automático por minigame:
                  - Beach Volley: A/D ou ←/→ movem, W/↑/Espaço pula (funciona andando e pulando juntos!)
                  - Cliff Jump (Skate) & Cloud Pass: W / ↑ / Espaço pula (segure para pular mais alto, aperte de novo no ar para pulo duplo)
                  - Cliff Dash (Skate): W/↑ sobe faixa, S/↓ desce faixa
                  - Hill Drive (Carro): A/S/←/↓/Z freia/ré, D/W/→/↑/Espaço/X acelera
                  - Jet Pou: W / ↑ / Espaço ativa o jetpack
                  - Sky Hop & Water Hop: A/S/←/↓ pulo curto, D/W/→/↑/Espaço pulo longo
                  - Pet Walk: W/↑ nuvem, D/→ árvore, S/↓ formigueiro
                  - Food Drop: A/D ou ←/→ move o Pou na horizontal
                  - Sky Jump / Free Fall / Tumble: A/D ou ←/→ inclina (Acelerômetro)
                • Teclas Z e X: Pedais / Toque duplo esquerdo (Z) e direito (X)
                • ESC / Backspace / Botão Direito: Botão Voltar
                • F11: Tela Cheia  |  F10: Alternar Widescreen / Retrato  |  F3: Mostrar FPS

                [Controles — Modo Console Nativo (DualShock / DualSense / Xbox / Switch / Genéricos)]
                • Detecção automática Plug & Play (sem cursor flutuante!)
                • D-Pad ou Analógico Esquerdo: Move a seleção (foco) entre botões, loja, menus e jogos de tabuleiro
                • A / Cruz (×): Confirmar seleção — nos cômodos já alimenta, dá banho, dá poção, faz carinho ou joga a bola automaticamente!
                • B / Círculo (○): Voltar / Fechar menu
                • LB / L1 e RB / R1: Trocar de cômodo instantaneamente
                • X / Quadrado (□) e Y / Triângulo (△): Trocar comida / poção na bandeja
                • Analógico Direito: Rolar listas (Loja, Conquistas, Jogos)
                • Start / Options: Abrir Info do Pou ou Pausar minigame
                • Nos Minigames: controle se adapta automaticamente (Inclinar em Sky Jump/Food Drop, Gatilhos LT/RT em Hill Drive/Cliff Jump, Segurar ×/A em Jet Pou, Foco célula a célula em Memory/Color Tap)
                """;
        JOptionPane.showMessageDialog(this, help, "Controles — Pou PC", JOptionPane.INFORMATION_MESSAGE);
        gameCanvas.requestFocusInWindow();
    }

    private void wireInputHandlers() {
        gameCanvas.setFocusable(true);

        gameCanvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                lastMouseMoveX = e.getX();
                lastMouseMoveY = e.getY();
                showMouseCursor();
                gameCanvas.requestFocusInWindow();
                consoleController.notifyMouseUsed();
                if (SwingUtilities.isLeftMouseButton(e)) {
                    float[] pt = panelToSurfaceCoords(e.getX(), e.getY());
                    if (pt != null) {
                        synchronized (inputLock) {
                            mouseDown = true;
                            mouseTouchX = pt[0];
                            mouseTouchY = pt[1];
                        }
                        session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, pt[0], pt[1]));
                    }
                } else if (SwingUtilities.isRightMouseButton(e)) {
                    session.dispatchBackKey();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    float x;
                    float y;
                    synchronized (inputLock) {
                        if (!mouseDown) {
                            return;
                        }
                        float[] pt = panelToSurfaceCoords(e.getX(), e.getY());
                        if (pt != null) {
                            mouseTouchX = pt[0];
                            mouseTouchY = pt[1];
                        }
                        x = mouseTouchX;
                        y = mouseTouchY;
                        mouseDown = false;
                    }
                    session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, x, y));
                }
            }
        });

        gameCanvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int x = e.getX();
                int y = e.getY();
                if (cursorHidden) {
                    if (lastMouseMoveX == Integer.MIN_VALUE
                            && (System.currentTimeMillis() - cursorHiddenAtMs) < 120L) {
                        lastMouseMoveX = x;
                        lastMouseMoveY = y;
                        return;
                    }
                    if (lastMouseMoveX != Integer.MIN_VALUE
                            && Math.abs(x - lastMouseMoveX) < MOUSE_WAKE_DISTANCE_PX
                            && Math.abs(y - lastMouseMoveY) < MOUSE_WAKE_DISTANCE_PX) {
                        return;
                    }
                }
                lastMouseMoveX = x;
                lastMouseMoveY = y;
                showMouseCursor();
                consoleController.notifyMouseUsed();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                lastMouseMoveX = e.getX();
                lastMouseMoveY = e.getY();
                showMouseCursor();
                consoleController.notifyMouseUsed();
                synchronized (inputLock) {
                    if (!mouseDown) {
                        return;
                    }
                    float[] pt = panelToSurfaceCoords(e.getX(), e.getY());
                    if (pt != null) {
                        mouseTouchX = pt[0];
                        mouseTouchY = pt[1];
                        session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_MOVE, pt[0], pt[1]));
                    }
                }
            }
        });

        gameCanvas.addMouseWheelListener(e -> {
            lastMouseMoveX = e.getX();
            lastMouseMoveY = e.getY();
            showMouseCursor();
            consoleController.notifyMouseUsed();
            if (mouseDown) {
                return;
            }
            float[] pt = panelToSurfaceCoords(e.getX(), e.getY());
            if (pt == null) {
                return;
            }
            double rot = e.getPreciseWheelRotation();
            if (Math.abs(rot) < 0.01) {
                return;
            }
            float stepTotal = (float) (-rot * session.getSurfaceHeight() * 0.14);
            float startX = pt[0];
            float startY = Math.max(40f, Math.min(session.getSurfaceHeight() - 40f, pt[1]));
            session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_DOWN, startX, startY));
            int steps = 4;
            for (int i = 1; i <= steps; i++) {
                float curY = startY + (stepTotal * i / steps);
                session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_MOVE, startX, curY));
            }
            session.dispatchMotionEvent(MotionEvent.obtain(MotionEvent.ACTION_UP, startX, startY + stepTotal));
        });

        gameCanvas.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                releaseAllKeyboardState();
            }
        });

        gameCanvas.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_ESCAPE, KeyEvent.VK_BACK_SPACE -> session.dispatchBackKey();
                    case KeyEvent.VK_F11 -> toggleFullscreen();
                    case KeyEvent.VK_F10 -> applyDisplayMode(displayMode.next());
                    case KeyEvent.VK_F3 -> toggleFpsOsd();
                    case KeyEvent.VK_F1 -> showControlsDialog();
                    case KeyEvent.VK_A -> {
                        if (!keyA) {
                            keyA = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_LEFT -> {
                        if (!keyLeft) {
                            keyLeft = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_D -> {
                        if (!keyD) {
                            keyD = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_RIGHT -> {
                        if (!keyRight) {
                            keyRight = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_W -> {
                        if (!keyW) {
                            keyW = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_UP -> {
                        if (!keyUp) {
                            keyUp = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_S -> {
                        if (!keyS) {
                            keyS = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_DOWN -> {
                        if (!keyDown) {
                            keyDown = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_SPACE -> {
                        if (!keySpace) {
                            keySpace = true;
                            updateKeyboardState();
                        }
                    }
                    case KeyEvent.VK_Z -> {
                        synchronized (inputLock) {
                            if (!kbLeftPedal) {
                                kbLeftPedal = true;
                                reconcilePedalsLocked();
                            }
                        }
                    }
                    case KeyEvent.VK_X -> {
                        synchronized (inputLock) {
                            if (!kbRightPedal) {
                                kbRightPedal = true;
                                reconcilePedalsLocked();
                            }
                        }
                    }
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_A -> {
                        keyA = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_LEFT -> {
                        keyLeft = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_D -> {
                        keyD = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_RIGHT -> {
                        keyRight = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_W -> {
                        keyW = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_UP -> {
                        keyUp = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_S -> {
                        keyS = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_DOWN -> {
                        keyDown = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_SPACE -> {
                        keySpace = false;
                        updateKeyboardState();
                    }
                    case KeyEvent.VK_Z -> {
                        synchronized (inputLock) {
                            if (kbLeftPedal) {
                                kbLeftPedal = false;
                                reconcilePedalsLocked();
                            }
                        }
                    }
                    case KeyEvent.VK_X -> {
                        synchronized (inputLock) {
                            if (kbRightPedal) {
                                kbRightPedal = false;
                                reconcilePedalsLocked();
                            }
                        }
                    }
                }
            }
        });
    }

    private void updateKeyboardState() {
        consoleController.setKeyboardInputState(
                keyA || keyLeft,
                keyD || keyRight,
                keyW || keyUp,
                keyS || keyDown,
                keySpace);
    }

    private void releaseAllKeyboardState() {
        boolean hadAnyKey = keyA || keyLeft || keyD || keyRight || keyW || keyUp || keyS || keyDown || keySpace;
        keyA = false;
        keyLeft = false;
        keyD = false;
        keyRight = false;
        keyW = false;
        keyUp = false;
        keyS = false;
        keyDown = false;
        keySpace = false;
        if (hadAnyKey) {
            consoleController.clearKeyboardInputState();
        }
        synchronized (inputLock) {
            if (kbLeftPedal || kbRightPedal) {
                kbLeftPedal = false;
                kbRightPedal = false;
                reconcilePedalsLocked();
            }
        }
    }

    private void startKeyboardTickTimer() {
        lastKeyboardTickNs = System.nanoTime();
        keyboardTickTimer = new javax.swing.Timer(16, e -> {
            long now = System.nanoTime();
            float dt = (now - lastKeyboardTickNs) / 1_000_000_000f;
            lastKeyboardTickNs = now;
            consoleController.tickKeyboard(dt);
        });
        keyboardTickTimer.setRepeats(true);
        keyboardTickTimer.start();
    }

    private void stopKeyboardTickTimer() {
        if (keyboardTickTimer != null) {
            keyboardTickTimer.stop();
        }
    }

    private void reconcilePedalsLocked() {
        boolean nextLeft = kbLeftPedal || gpLeftPedal;
        boolean nextRight = kbRightPedal || gpRightPedal;
        if (nextLeft == effectiveLeftPedal && nextRight == effectiveRightPedal) {
            return;
        }
        effectiveLeftPedal = nextLeft;
        effectiveRightPedal = nextRight;

        int w = Math.max(120, session.getSurfaceWidth());
        int h = Math.max(120, session.getSurfaceHeight());
        pedalTouchBridge.update(
                nextLeft, w * 0.12f, h * 0.85f,
                nextRight, w * 0.88f, h * 0.85f);
    }

    private float[] panelToSurfaceCoords(int mouseX, int mouseY) {
        int curVpW = vpW;
        int curVpH = vpH;
        if (curVpW <= 0 || curVpH <= 0) {
            return null;
        }
        float relX = (float) (mouseX - vpX) / (float) curVpW;
        float relY = (float) (mouseY - vpY) / (float) curVpH;
        relX = Math.max(0.0f, Math.min(1.0f, relX));
        relY = Math.max(0.0f, Math.min(1.0f, relY));
        return new float[] {
                relX * session.getSurfaceWidth(),
                relY * session.getSurfaceHeight()
        };
    }

    private static Cursor createBlankCursor() {
        try {
            BufferedImage blankImg = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            return Toolkit.getDefaultToolkit().createCustomCursor(blankImg, new Point(0, 0), "pou-blank-cursor");
        } catch (Throwable ignored) {
            return Cursor.getDefaultCursor();
        }
    }

    private void startMouseIdleAutoHide() {
        lastMouseActivityMs = System.currentTimeMillis();
        mouseIdleTimer = new javax.swing.Timer(400, e -> {
            if (!cursorHidden && !mouseDown && isActive()
                    && (System.currentTimeMillis() - lastMouseActivityMs) >= MOUSE_IDLE_HIDE_MS) {
                hideMouseCursor();
            }
        });
        mouseIdleTimer.setRepeats(true);
        mouseIdleTimer.start();
    }

    private void stopMouseIdleAutoHide() {
        if (mouseIdleTimer != null) {
            mouseIdleTimer.stop();
        }
    }

    private void showMouseCursor() {
        lastMouseActivityMs = System.currentTimeMillis();
        if (!cursorHidden) {
            return;
        }
        cursorHidden = false;
        Runnable restore = () -> gameCanvas.setCursor(Cursor.getDefaultCursor());
        if (SwingUtilities.isEventDispatchThread()) {
            restore.run();
        } else {
            SwingUtilities.invokeLater(restore);
        }
    }

    private void hideMouseCursor() {
        if (cursorHidden) {
            return;
        }
        cursorHiddenAtMs = System.currentTimeMillis();
        cursorHidden = true;
        Runnable hide = () -> {
            if (cursorHidden) {
                gameCanvas.setCursor(blankCursor);
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            hide.run();
        } else {
            SwingUtilities.invokeLater(hide);
        }
    }

    private void shutdownAndExit() {
        stopMouseIdleAutoHide();
        stopKeyboardTickTimer();
        stopCheatToggleTimer();
        stopAchievementPollTimer();
        setVisible(false);
        dispose();
        Thread saver = new Thread(() -> {
            try {
                achievementManager.close();
                gamepadManager.close();
                consoleController.close();
            } catch (Throwable ignored) {
            }
            try {
                session.close();
            } finally {
                System.exit(0);
            }
        }, "pou-shutdown-save");
        saver.start();
    }

    /**
     * Heavyweight {@link java.awt.Canvas} using GPU-backed {@link VolatileImage} + {@link BufferStrategy}
     * driven directly by Pou's render thread for zero Swing repaint coalescing at high frame rates.
     */
    private final class ActiveGameCanvas extends java.awt.Canvas implements PouGameSession.PresentationHost {

        private final Object renderLock = new Object();
        private VolatileImage gpuBackBuffer;
        private Graphics2D activeG2d;
        private int backW;
        private int backH;
        private volatile boolean graphicsInvalidated = false;

        ActiveGameCanvas() {
            setIgnoreRepaint(true);
            setBackground(new Color(14, 14, 18));
            addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    updateSurfaceDimensions(false);
                }
            });
        }

        void invalidateGraphics() {
            graphicsInvalidated = true;
        }

        void updateSurfaceDimensions(boolean forceNotify) {
            int panelW = Math.max(120, getWidth());
            int panelH = Math.max(120, getHeight());

            GraphicsConfiguration gc = getGraphicsConfiguration();
            if (gc != null) {
                AffineTransform tx = gc.getDefaultTransform();
                dpiScaleX = tx.getScaleX() > 0 ? tx.getScaleX() : 1.0;
                dpiScaleY = tx.getScaleY() > 0 ? tx.getScaleY() : 1.0;
            }

            PouSettings.DisplayMode mode = displayMode;
            boolean constrainAspect = (mode == PouSettings.DisplayMode.WIDESCREEN_16_9)
                    || (mode == PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO
                        && (fullscreen || (getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0));

            if (constrainAspect) {
                double targetRatio;
                if (mode == PouSettings.DisplayMode.WIDESCREEN_16_9) {
                    targetRatio = WIDESCREEN_RATIO;
                } else {
                    targetRatio = (currentRequestedOrientation == 0)
                            ? ((double) panelW / panelH)
                            : PORTRAIT_RATIO;
                }
                double panelRatio = (double) panelW / panelH;
                if (panelRatio > targetRatio + 0.005) {
                    vpH = panelH;
                    vpW = (int) Math.round(panelH * targetRatio);
                    vpX = (panelW - vpW) / 2;
                    vpY = 0;
                } else if (panelRatio < targetRatio - 0.005) {
                    vpW = panelW;
                    vpH = (int) Math.round(panelW / targetRatio);
                    vpX = 0;
                    vpY = (panelH - vpH) / 2;
                } else {
                    vpX = 0;
                    vpY = 0;
                    vpW = panelW;
                    vpH = panelH;
                }
            } else {
                vpX = 0;
                vpY = 0;
                vpW = panelW;
                vpH = panelH;
            }

            int physW = Math.max(120, (int) Math.round(vpW * dpiScaleX));
            int physH = Math.max(120, (int) Math.round(vpH * dpiScaleY));
            session.resizeSurface(physW, physH, forceNotify);
        }

        @Override
        public Canvas acquireCanvas(int width, int height) {
            synchronized (renderLock) {
                GraphicsConfiguration gc = getGraphicsConfiguration();
                if (gc == null || !isDisplayable()) {
                    return null;
                }
                int w = Math.max(1, width);
                int h = Math.max(1, height);
                if (graphicsInvalidated || gpuBackBuffer == null || backW != w || backH != h
                        || gpuBackBuffer.validate(gc) == VolatileImage.IMAGE_INCOMPATIBLE) {
                    if (gpuBackBuffer != null) {
                        gpuBackBuffer.flush();
                    }
                    gpuBackBuffer = gc.createCompatibleVolatileImage(w, h, Transparency.OPAQUE);
                    backW = w;
                    backH = h;
                    graphicsInvalidated = false;
                }
                if (activeG2d != null) {
                    activeG2d.dispose();
                }
                Graphics2D g = gpuBackBuffer.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
                g.setComposite(AlphaComposite.SrcOver);
                g.setColor(Color.BLACK);
                g.fillRect(0, 0, w, h);
                activeG2d = g;
                return new Canvas(g, w, h);
            }
        }

        @Override
        public void presentFrame(Canvas canvas) {
            synchronized (renderLock) {
                if (activeG2d != null) {
                    activeG2d.dispose();
                    activeG2d = null;
                }
                if (gpuBackBuffer == null || !isDisplayable() || !isVisible()) {
                    return;
                }
                BufferStrategy strategy = getBufferStrategy();
                if (strategy == null) {
                    try {
                        createBufferStrategy(2);
                        strategy = getBufferStrategy();
                    } catch (IllegalStateException e) {
                        return;
                    }
                }
                if (strategy == null) {
                    return;
                }

                int canvasW = getWidth();
                int canvasH = getHeight();
                if (canvasW <= 0 || canvasH <= 0) {
                    return;
                }

                int drawX = vpX;
                int drawY = vpY;
                int drawW = vpW;
                int drawH = vpH;

                try {
                    Graphics2D g2 = (Graphics2D) strategy.getDrawGraphics();
                    try {
                        if (drawX > 0 || drawY > 0 || drawW < canvasW || drawH < canvasH) {
                            g2.setColor(getBackground());
                            g2.fillRect(0, 0, canvasW, canvasH);
                        }
                        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        g2.drawImage(gpuBackBuffer, drawX, drawY, drawW, drawH, null);

                        // Console snap-focus selection highlight (or aim reticle in shooter minigames)
                        ConsoleFocusRenderer.render(
                                g2, consoleController, drawX, drawY, drawW, drawH,
                                session.getSurfaceWidth(), session.getSurfaceHeight());

                        // Standalone RecompAchievements golden trophy banner (suppressed when launcher sends quiet)
                        AchievementToastRenderer.render(
                                g2, achievementManager, drawX, drawY, drawW, drawH);

                        // Optional FPS / TPS / Frametime OSD
                        if (showFpsOsd) {
                            paintFpsOsd(g2, drawX, drawY);
                        }

                        // Toast notification overlay
                        String toast = activeToastText;
                        if (toast != null) {
                            if (System.currentTimeMillis() > toastExpireTimeMs) {
                                activeToastText = null;
                            } else if (!toast.isEmpty()) {
                                paintToast(g2, toast, drawX, drawY, drawW, drawH);
                            }
                        }
                    } finally {
                        g2.dispose();
                    }
                    if (!strategy.contentsLost()) {
                        strategy.show();
                    }
                } catch (IllegalStateException ignored) {
                    // Window may be mid-dispose or switching fullscreen
                }
            }
        }

        private void paintFpsOsd(Graphics2D g2, int drawX, int drawY) {
            FramePacer pacer = session.getFramePacer();
            String text = String.format(
                    Locale.ROOT,
                    "%.0f FPS  |  %.1f TPS  |  %.1f ms",
                    pacer.getCurrentFps(),
                    HighFpsClockHook.getCurrentTps(),
                    pacer.getCurrentFrameTimeMs());

            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            int padX = 10;
            int padY = 5;
            int bw = fm.stringWidth(text) + padX * 2;
            int bh = fm.getHeight() + padY * 2;
            int bx = drawX + 10;
            int by = drawY + 10;

            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRoundRect(bx, by, bw, bh, 12, 12);
            g2.setColor(new Color(120, 255, 140));
            g2.drawString(text, bx + padX, by + padY + fm.getAscent());
        }

        private void paintToast(Graphics2D g2, String toast, int drawX, int drawY, int drawW, int drawH) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            FontMetrics fm = g2.getFontMetrics();
            int padX = 16;
            int padY = 8;
            int bw = fm.stringWidth(toast) + padX * 2;
            int bh = fm.getHeight() + padY * 2;
            int bx = drawX + (drawW - bw) / 2;
            int by = drawY + drawH - bh - 26;
            g2.setColor(new Color(0, 0, 0, 195));
            g2.fillRoundRect(bx, by, bw, bh, 20, 20);
            g2.setColor(Color.WHITE);
            g2.drawString(toast, bx + padX, by + padY + fm.getAscent());
        }

        @Override
        public BufferedImage captureSnapshot() {
            synchronized (renderLock) {
                return gpuBackBuffer != null ? gpuBackBuffer.getSnapshot() : null;
            }
        }
    }
}
