package pou.pc;

import pou.pc.importer.ApkImporter;
import pou.pc.runtime.PouGameSession;
import pou.pc.ui.LauncherWindow;
import pou.pc.ui.PouGameWindow;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Entry point for Pou PC Port.
 * Boots directly into Pou if the user already imported their {@code Pou.apk} into {@code userdata/apk/pou.apk},
 * or opens {@link LauncherWindow} so the user can select or drag-and-drop their original {@code Pou.apk}.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) {
            System.setProperty("sun.java2d.d3d", "true");
            System.setProperty("sun.java2d.opengl", "false");
        }

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        Path saveRoot = resolveSaveRoot();
        Path explicitApk = null;
        boolean forceLauncher = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--launcher".equalsIgnoreCase(arg)) {
                forceLauncher = true;
            } else if ("--apk".equalsIgnoreCase(arg) && i + 1 < args.length) {
                explicitApk = Paths.get(args[++i]).toAbsolutePath();
            } else if (("--userdata".equalsIgnoreCase(arg) || "--data".equalsIgnoreCase(arg)) && i + 1 < args.length) {
                saveRoot = Paths.get(args[++i]).toAbsolutePath();
            } else if (arg.toLowerCase().endsWith(".apk")) {
                explicitApk = Paths.get(arg).toAbsolutePath();
            }
        }

        final Path finalSaveRoot = saveRoot;
        final Path storedApk = finalSaveRoot.resolve("apk").resolve("pou.apk");
        final Path targetApk = explicitApk != null
                ? explicitApk
                : (!forceLauncher && Files.isRegularFile(storedApk) ? storedApk : null);

        if (targetApk != null && Files.isRegularFile(targetApk)) {
            bootDirectApk(targetApk, finalSaveRoot);
        } else {
            SwingUtilities.invokeLater(() -> {
                LauncherWindow win = new LauncherWindow(finalSaveRoot);
                win.setVisible(true);
            });
        }
    }

    private static void bootDirectApk(Path apkPath, Path saveRoot) {
        try {
            Path cacheDir = saveRoot.resolve("importer");
            ApkImporter.ImportedApk imported = ApkImporter.importApk(
                    apkPath,
                    cacheDir,
                    Main.class.getClassLoader(),
                    System.out::println);

            pou.pc.runtime.PouSettings settings = pou.pc.runtime.PouSettings.load(saveRoot);
            int initW = settings.getDisplayMode() == pou.pc.runtime.PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO ? 540 : 1280;
            int initH = settings.getDisplayMode() == pou.pc.runtime.PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO ? 900 : 720;
            PouGameSession session = new PouGameSession(imported, saveRoot, initW, initH, false);
            SwingUtilities.invokeLater(() -> {
                PouGameWindow win = new PouGameWindow(
                        session,
                        settings,
                        () -> new LauncherWindow(saveRoot).setVisible(true));
                win.setVisible(true);
                new Thread(() -> {
                    try {
                        session.start();
                    } catch (Throwable t) {
                        t.printStackTrace();
                        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                                win,
                                "Erro ao iniciar o Pou:\n" + t,
                                "Erro de Execução",
                                JOptionPane.ERROR_MESSAGE));
                    }
                }, "pou-boot-thread").start();
            });
        } catch (Throwable t) {
            t.printStackTrace();
            SwingUtilities.invokeLater(() -> {
                JOptionPane.showMessageDialog(
                        null,
                        "Não foi possível carregar o APK salvo (" + t.getMessage() + ").\nSelecione o APK novamente.",
                        "Pou PC",
                        JOptionPane.WARNING_MESSAGE);
                new LauncherWindow(saveRoot).setVisible(true);
            });
        }
    }

    public static Path resolveSaveRoot() {
        String custom = System.getProperty("pou.userdata");
        if (custom != null && !custom.isBlank()) {
            return Paths.get(custom).toAbsolutePath();
        }
        Path baseDir = resolveAppBaseDir();
        if (baseDir != null) {
            try {
                Path candidate = baseDir.resolve("saves").toAbsolutePath();
                Files.createDirectories(candidate);
                if (Files.isWritable(candidate)) {
                    migrateLegacySaveIfNeeded(baseDir, candidate);
                    return candidate;
                }
            } catch (Exception ignored) {
            }
        }
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return Paths.get(appData, "PouPC", "saves").toAbsolutePath();
        }
        String xdgData = System.getenv("XDG_DATA_HOME");
        if (xdgData != null && !xdgData.isBlank()) {
            return Paths.get(xdgData, "PouPC", "saves").toAbsolutePath();
        }
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("linux")) {
            return Paths.get(System.getProperty("user.home"), ".local", "share", "PouPC", "saves").toAbsolutePath();
        }
        return Paths.get(System.getProperty("user.home"), ".pou-pc", "saves").toAbsolutePath();
    }

    private static Path resolveAppBaseDir() {
        // 1. Exact portable folder when packaged via jpackage (Windows: PouPC/PouPC.exe; Linux: PouPC/bin/PouPC)
        String jpackageAppPath = System.getProperty("jpackage.app-path");
        if (jpackageAppPath != null && !jpackageAppPath.isBlank()) {
            try {
                Path parent = Paths.get(jpackageAppPath).toAbsolutePath().getParent();
                if (parent != null) {
                    String fn = parent.getFileName() != null ? parent.getFileName().toString() : "";
                    if ("bin".equalsIgnoreCase(fn) && parent.getParent() != null) {
                        parent = parent.getParent();
                    }
                    return parent;
                }
            } catch (Exception ignored) {
            }
        }
        // 2. Fallback via CodeSource (Windows: app/pou-pc.jar; Linux jpackage: lib/app/pou-pc.jar; Dev: target/pou-pc.jar)
        try {
            Path appLocation = Paths.get(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath();
            Path baseDir = appLocation.getParent();
            if (baseDir != null) {
                String folderName = baseDir.getFileName() != null ? baseDir.getFileName().toString() : "";
                if ("app".equalsIgnoreCase(folderName) || "target".equalsIgnoreCase(folderName)) {
                    Path parent = baseDir.getParent();
                    if (parent != null) {
                        baseDir = parent;
                        String parentName = baseDir.getFileName() != null ? baseDir.getFileName().toString() : "";
                        if ("lib".equalsIgnoreCase(parentName) && baseDir.getParent() != null) {
                            baseDir = baseDir.getParent();
                        }
                    }
                }
                return baseDir;
            }
        } catch (Exception ignored) {
        }
        return Paths.get("").toAbsolutePath();
    }

    /**
     * Automatically migrates an existing legacy {@code userdata/} (or {@code %APPDATA%\PouPC}) save
     * into {@code <recompDir>/saves/} on first launch so players keep their Pou, coins, and APK.
     */
    private static void migrateLegacySaveIfNeeded(Path baseDir, Path savesDir) {
        boolean alreadyInitialized = Files.isRegularFile(savesDir.resolve("prefs").resolve("me.pou.app_preferences.json"))
                || Files.isRegularFile(savesDir.resolve("apk").resolve("pou.apk"));
        if (alreadyInitialized) {
            return;
        }
        Path[] legacyCandidates = new Path[] {
                baseDir.resolve("userdata"),
                System.getenv("APPDATA") != null ? Paths.get(System.getenv("APPDATA"), "PouPC") : null,
                Paths.get(System.getProperty("user.home"), ".pou-pc")
        };
        for (Path legacy : legacyCandidates) {
            if (legacy == null || !Files.isDirectory(legacy) || legacy.toAbsolutePath().equals(savesDir.toAbsolutePath())) {
                continue;
            }
            boolean hasLegacyData = Files.isDirectory(legacy.resolve("prefs"))
                    || Files.isRegularFile(legacy.resolve("apk").resolve("pou.apk"))
                    || Files.isRegularFile(legacy.resolve("pc_settings.properties"));
            if (!hasLegacyData) {
                continue;
            }
            try {
                copyDirectoryMissingFiles(legacy, savesDir);
                System.out.println("[PouPC] Migrated existing save data from " + legacy + " -> " + savesDir);
                return;
            } catch (IOException ignored) {
            }
        }
    }

    private static void copyDirectoryMissingFiles(Path src, Path dst) throws IOException {
        Files.walkFileTree(src, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Path targetDir = dst.resolve(src.relativize(dir));
                Files.createDirectories(targetDir);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path targetFile = dst.resolve(src.relativize(file));
                if (!Files.exists(targetFile)) {
                    Files.copy(file, targetFile, StandardCopyOption.COPY_ATTRIBUTES);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
