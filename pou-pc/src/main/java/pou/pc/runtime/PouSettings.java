package pou.pc.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Lightweight persisted PC user preferences (Display Mode, FPS Cap, FPS OSD, Gamepad options)
 * stored under {@code <saveRoot>/pc_settings.properties}.
 */
public final class PouSettings {

    public enum DisplayMode {
        WIDESCREEN_16_9("Widescreen 16:9 (Padrão PC)"),
        FREE_ULTRAWIDE("Ultrawide / Janela Livre"),
        CLASSIC_MOBILE_AUTO("Clássico Retrato (Celular 3:5)");

        private final String label;

        DisplayMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public DisplayMode next() {
            DisplayMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    private final Path filePath;
    private DisplayMode displayMode = DisplayMode.WIDESCREEN_16_9;
    private FramePacer.FpsMode fpsMode = FramePacer.FpsMode.AUTO_MONITOR;
    private boolean showFpsOsd = false;
    private boolean cheatInfiniteCoins = false;
    private boolean cheatInfiniteStats = false;

    private PouSettings(Path filePath) {
        this.filePath = filePath;
    }

    public static PouSettings load(Path saveRoot) {
        Path p = saveRoot.resolve("pc_settings.properties");
        PouSettings settings = new PouSettings(p);
        if (Files.isRegularFile(p)) {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(p)) {
                props.load(in);
                String dm = props.getProperty("displayMode");
                if (dm != null) {
                    try {
                        settings.displayMode = DisplayMode.valueOf(dm.trim());
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                String fm = props.getProperty("fpsMode");
                if (fm != null) {
                    try {
                        settings.fpsMode = FramePacer.FpsMode.valueOf(fm.trim());
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                settings.showFpsOsd = Boolean.parseBoolean(props.getProperty("showFpsOsd", "false"));
                settings.cheatInfiniteCoins = Boolean.parseBoolean(props.getProperty("cheatInfiniteCoins", "false"));
                settings.cheatInfiniteStats = Boolean.parseBoolean(props.getProperty("cheatInfiniteStats", "false"));
            } catch (IOException ignored) {
            }
        }
        return settings;
    }

    public synchronized void save() {
        Properties props = new Properties();
        props.setProperty("displayMode", displayMode.name());
        props.setProperty("fpsMode", fpsMode.name());
        props.setProperty("showFpsOsd", Boolean.toString(showFpsOsd));
        props.setProperty("cheatInfiniteCoins", Boolean.toString(cheatInfiniteCoins));
        props.setProperty("cheatInfiniteStats", Boolean.toString(cheatInfiniteStats));
        try {
            Files.createDirectories(filePath.getParent());
            try (OutputStream out = Files.newOutputStream(filePath)) {
                props.store(out, "Pou PC Port Settings");
            }
        } catch (IOException ignored) {
        }
    }

    public synchronized DisplayMode getDisplayMode() {
        return displayMode;
    }

    public synchronized void setDisplayMode(DisplayMode displayMode) {
        if (displayMode != null) {
            this.displayMode = displayMode;
            save();
        }
    }

    public synchronized FramePacer.FpsMode getFpsMode() {
        return fpsMode;
    }

    public synchronized void setFpsMode(FramePacer.FpsMode fpsMode) {
        if (fpsMode != null) {
            this.fpsMode = fpsMode;
            save();
        }
    }

    public synchronized boolean isShowFpsOsd() {
        return showFpsOsd;
    }

    public synchronized void setShowFpsOsd(boolean showFpsOsd) {
        this.showFpsOsd = showFpsOsd;
        save();
    }

    public synchronized boolean isCheatInfiniteCoins() {
        return cheatInfiniteCoins;
    }

    public synchronized void setCheatInfiniteCoins(boolean cheatInfiniteCoins) {
        this.cheatInfiniteCoins = cheatInfiniteCoins;
        save();
    }

    public synchronized boolean isCheatInfiniteStats() {
        return cheatInfiniteStats;
    }

    public synchronized void setCheatInfiniteStats(boolean cheatInfiniteStats) {
        this.cheatInfiniteStats = cheatInfiniteStats;
        save();
    }
}
