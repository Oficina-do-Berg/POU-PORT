package pou.pc.ui;

import pou.pc.importer.ApkImporter;
import pou.pc.runtime.PouGameSession;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * Friendly, lightweight desktop launcher allowing the user to drag-and-drop or browse
 * for their own original {@code Pou.apk} copy, import it (stripping ad SDKs), and play.
 */
public final class LauncherWindow extends JFrame {

    private final Path saveRootDir;
    private final JLabel statusLabel;
    private final JProgressBar progressBar;
    private final JButton selectBtn;
    private JButton quickDetectedBtn;

    public LauncherWindow(Path saveRootDir) {
        super("Pou PC — Ported by Berg");
        this.saveRootDir = saveRootDir;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(new Color(246, 243, 236));
        root.setBorder(BorderFactory.createEmptyBorder(26, 30, 24, 30));

        JPanel centerBox = new JPanel();
        centerBox.setOpaque(false);
        centerBox.setLayout(new BoxLayout(centerBox, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Pou para PC", SwingConstants.CENTER);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        title.setForeground(new Color(92, 64, 40));

        JLabel subtitle = new JLabel(
                "<html><div style='text-align:center; width:360px;'>"
                        + "Arraste o seu arquivo <b>Pou.apk</b> original para esta janela ou clique abaixo.<br>"
                        + "O jogo completo será convertido para rodar nativamente no PC, <b>leve e sem anúncios</b>."
                        + "</div></html>",
                SwingConstants.CENTER);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        subtitle.setForeground(new Color(95, 90, 85));

        selectBtn = new JButton("Selecionar arquivo Pou.apk...");
        selectBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        selectBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        selectBtn.setFocusPainted(false);
        selectBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        selectBtn.setMaximumSize(new Dimension(320, 42));
        selectBtn.setPreferredSize(new Dimension(320, 42));
        selectBtn.addActionListener(e -> chooseApkFile());

        centerBox.add(title);
        centerBox.add(Box.createVerticalStrut(10));
        centerBox.add(subtitle);
        centerBox.add(Box.createVerticalStrut(20));
        centerBox.add(selectBtn);

        Path nearbyApk = detectNearbyPouApk();
        if (nearbyApk != null) {
            centerBox.add(Box.createVerticalStrut(10));
            quickDetectedBtn = new JButton("Usar APK encontrado: " + nearbyApk.getFileName());
            quickDetectedBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
            quickDetectedBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            quickDetectedBtn.setFocusPainted(false);
            quickDetectedBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            quickDetectedBtn.setMaximumSize(new Dimension(360, 34));
            quickDetectedBtn.addActionListener(e -> importAndLaunch(nearbyApk));
            centerBox.add(quickDetectedBtn);
        }

        JPanel bottomBox = new JPanel();
        bottomBox.setOpaque(false);
        bottomBox.setLayout(new BoxLayout(bottomBox, BoxLayout.Y_AXIS));

        statusLabel = new JLabel("Aguardando seleção do arquivo .apk...", SwingConstants.CENTER);
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusLabel.setForeground(new Color(110, 105, 100));

        progressBar = new JProgressBar();
        progressBar.setIndeterminate(false);
        progressBar.setVisible(false);
        progressBar.setMaximumSize(new Dimension(380, 14));

        bottomBox.add(statusLabel);
        bottomBox.add(Box.createVerticalStrut(8));
        bottomBox.add(progressBar);

        root.add(centerBox, BorderLayout.CENTER);
        root.add(bottomBox, BorderLayout.SOUTH);
        setContentPane(root);

        installDragAndDrop(root);

        pack();
        setLocationRelativeTo(null);
    }

    private void installDragAndDrop(JPanel target) {
        new DropTarget(target, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            @SuppressWarnings("unchecked")
            public void drop(DropTargetDropEvent dtde) {
                try {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY);
                    if (dtde.getTransferable().isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        List<File> files = (List<File>) dtde.getTransferable()
                                .getTransferData(DataFlavor.javaFileListFlavor);
                        if (files != null && !files.isEmpty()) {
                            File f = files.get(0);
                            if (f.getName().toLowerCase().endsWith(".apk")) {
                                importAndLaunch(f.toPath());
                                dtde.dropComplete(true);
                                return;
                            }
                        }
                    }
                    dtde.dropComplete(false);
                    JOptionPane.showMessageDialog(
                            LauncherWindow.this,
                            "Por favor, arraste um arquivo com extensão .apk.",
                            "Arquivo inválido",
                            JOptionPane.WARNING_MESSAGE);
                } catch (Exception ex) {
                    dtde.dropComplete(false);
                }
            }
        }, true);
    }

    private void chooseApkFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Selecione a sua cópia original do Pou (.apk)");
        chooser.setFileFilter(new FileNameExtensionFilter("Pacote Android (*.apk)", "apk"));
        Path cwd = Path.of("").toAbsolutePath();
        chooser.setCurrentDirectory(cwd.toFile());
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            importAndLaunch(chooser.getSelectedFile().toPath());
        }
    }

    public void importAndLaunch(Path selectedApk) {
        selectBtn.setEnabled(false);
        if (quickDetectedBtn != null) {
            quickDetectedBtn.setEnabled(false);
        }
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        pack();

        Thread worker = new Thread(() -> {
            try {
                updateStatus("Copiando APK para a pasta local do jogo...");
                Path storedApkDir = saveRootDir.resolve("apk");
                Files.createDirectories(storedApkDir);
                Path storedApk = storedApkDir.resolve("pou.apk");
                if (!selectedApk.toAbsolutePath().normalize().equals(storedApk.toAbsolutePath().normalize())) {
                    Files.copy(selectedApk, storedApk, StandardCopyOption.REPLACE_EXISTING);
                }

                Path cacheDir = saveRootDir.resolve("importer");
                ApkImporter.ImportedApk imported = ApkImporter.importApk(
                        storedApk,
                        cacheDir,
                        LauncherWindow.class.getClassLoader(),
                        this::updateStatus);

                updateStatus("Abrindo Pou...");
                pou.pc.runtime.PouSettings settings = pou.pc.runtime.PouSettings.load(saveRootDir);
                int initW = settings.getDisplayMode() == pou.pc.runtime.PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO ? 540 : 1280;
                int initH = settings.getDisplayMode() == pou.pc.runtime.PouSettings.DisplayMode.CLASSIC_MOBILE_AUTO ? 900 : 720;
                PouGameSession session = new PouGameSession(imported, saveRootDir, initW, initH, false);

                SwingUtilities.invokeLater(() -> {
                    try {
                        PouGameWindow gameWin = new PouGameWindow(
                                session,
                                settings,
                                () -> new LauncherWindow(saveRootDir).setVisible(true));
                        dispose();
                        gameWin.setVisible(true);
                        new Thread(() -> {
                            try {
                                session.start();
                            } catch (Throwable t) {
                                t.printStackTrace();
                                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                                        gameWin,
                                        "Erro ao iniciar o Pou:\n" + t,
                                        "Erro de Execução",
                                        JOptionPane.ERROR_MESSAGE));
                            }
                        }, "pou-boot-thread").start();
                    } catch (Throwable t) {
                        showError(t);
                    }
                });
            } catch (Throwable t) {
                t.printStackTrace();
                SwingUtilities.invokeLater(() -> showError(t));
            }
        }, "pou-apk-importer");
        worker.setDaemon(false);
        worker.start();
    }

    private void updateStatus(String msg) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(msg));
    }

    private void showError(Throwable t) {
        selectBtn.setEnabled(true);
        if (quickDetectedBtn != null) {
            quickDetectedBtn.setEnabled(true);
        }
        progressBar.setIndeterminate(false);
        progressBar.setVisible(false);
        statusLabel.setText("Falha na importação.");
        pack();
        JOptionPane.showMessageDialog(
                this,
                "Não foi possível importar o APK:\n" + t.getMessage(),
                "Erro ao importar APK",
                JOptionPane.ERROR_MESSAGE);
    }

    public static Path detectNearbyPouApk() {
        Path cwd = Path.of("").toAbsolutePath();
        Path[] dirs = new Path[] { cwd, cwd.getParent() };
        for (Path dir : dirs) {
            if (dir == null || !Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> s = Files.list(dir)) {
                Path match = s.filter(Files::isRegularFile)
                        .filter(p -> {
                            String name = p.getFileName().toString().toLowerCase();
                            return name.endsWith(".apk") && name.contains("pou");
                        })
                        .findFirst()
                        .orElse(null);
                if (match != null) {
                    return match;
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }
}
