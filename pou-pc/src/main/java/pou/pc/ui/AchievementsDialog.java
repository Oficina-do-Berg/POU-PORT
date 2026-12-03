package pou.pc.ui;

import pou.pc.achievements.PouAchievementCatalog;
import pou.pc.achievements.PouAchievementManager;
import pou.pc.input.ConsoleUiLocale;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Locale;
import java.util.Set;

/**
 * Searchable, category-filtered Achievements Browser dialog displaying all 270 Pou PC
 * achievements, Gamerscore points, unlock state, and Recomp Launcher IPC status.
 */
public final class AchievementsDialog extends JDialog {

    private final PouAchievementManager manager;
    private final DefaultListModel<PouAchievementCatalog.AchievementDef> listModel = new DefaultListModel<>();
    private final JComboBox<Object> categoryCombo = new JComboBox<>();
    private final JTextField searchField = new JTextField(18);
    private Set<String> unlockedSnapshot;

    public AchievementsDialog(JFrame owner, PouAchievementManager manager) {
        super(owner, ConsoleUiLocale.ui("menu.achievementsTitle"), true);
        this.manager = manager;
        this.manager.pollAndEvaluate();
        this.unlockedSnapshot = manager.getUnlockedEventsSnapshot();

        boolean pt = "pt".equals(ConsoleUiLocale.activeLang());
        int total = PouAchievementCatalog.all().size();
        int unlockedCount = unlockedSnapshot.size();
        int pts = manager.getUnlockedPoints();
        int maxPts = PouAchievementCatalog.totalPoints();

        setLayout(new BorderLayout(8, 8));
        setPreferredSize(new Dimension(680, 560));

        // Top summary + filter bar
        JPanel top = new JPanel(new BorderLayout(8, 6));
        top.setBorder(BorderFactory.createEmptyBorder(10, 12, 4, 12));

        String ipcBadge = manager.isLauncherConnected()
                ? (pt ? "Recomp Launcher: Conectado" : "Recomp Launcher: Connected")
                : (pt ? "Modo Local (saves/pou_achievements.json)" : "Standalone Mode (saves/pou_achievements.json)");
        if (manager.isCasualFlagged()) {
            ipcBadge += pt ? "  •  Modo Casual (Cheat usado)" : "  •  Casual Mode (Cheat used)";
        }

        JLabel summaryLabel = new JLabel(String.format(
                "<html><b>%s: %d / %d</b>  &nbsp;|&nbsp;  <b>%d / %d pts</b><br><span style='color:#666666;font-size:10px;'>%s</span></html>",
                pt ? "Conquistas Desbloqueadas" : "Unlocked Achievements",
                unlockedCount, total, pts, maxPts, ipcBadge));
        summaryLabel.setFont(summaryLabel.getFont().deriveFont(13f));
        top.add(summaryLabel, BorderLayout.NORTH);

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        categoryCombo.addItem(pt ? "Todas as Categorias" : "All Categories");
        for (PouAchievementCatalog.Category cat : PouAchievementCatalog.Category.values()) {
            categoryCombo.addItem(cat);
        }
        categoryCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof PouAchievementCatalog.Category cat) {
                    setText(cat.label());
                }
                return this;
            }
        });
        categoryCombo.addActionListener(e -> refreshList());

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshList(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshList(); }
            @Override public void changedUpdate(DocumentEvent e) { refreshList(); }
        });

        filterBar.add(new JLabel(pt ? "Categoria:" : "Category:"));
        filterBar.add(categoryCombo);
        filterBar.add(new JLabel(pt ? "Buscar:" : "Search:"));
        filterBar.add(searchField);
        top.add(filterBar, BorderLayout.SOUTH);

        // List of achievements
        JList<PouAchievementCatalog.AchievementDef> achList = new JList<>(listModel);
        achList.setFixedCellHeight(52);
        achList.setCellRenderer((list, def, index, isSelected, cellHasFocus) -> {
            boolean unlocked = unlockedSnapshot.contains(def.event());
            JPanel row = new JPanel(new BorderLayout(8, 2));
            row.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(230, 232, 238)),
                    BorderFactory.createEmptyBorder(6, 10, 6, 10)));
            row.setBackground(isSelected
                    ? new Color(232, 240, 254)
                    : (unlocked ? new Color(246, 252, 242) : Color.WHITE));

            JLabel icon = new JLabel(unlocked ? "★" : "○");
            icon.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
            icon.setForeground(unlocked ? new Color(218, 160, 10) : new Color(165, 170, 180));
            row.add(icon, BorderLayout.WEST);

            JPanel mid = new JPanel(new BorderLayout());
            mid.setOpaque(false);
            JLabel titleLbl = new JLabel(def.localizedTitle() + "  [" + def.category().label() + "]");
            titleLbl.setFont(titleLbl.getFont().deriveFont(Font.BOLD, 13f));
            titleLbl.setForeground(unlocked ? new Color(22, 85, 35) : new Color(40, 44, 54));
            JLabel descLbl = new JLabel(def.localizedDesc());
            descLbl.setFont(descLbl.getFont().deriveFont(Font.PLAIN, 11.5f));
            descLbl.setForeground(new Color(95, 100, 112));
            mid.add(titleLbl, BorderLayout.NORTH);
            mid.add(descLbl, BorderLayout.SOUTH);
            row.add(mid, BorderLayout.CENTER);

            JLabel ptsLbl = new JLabel("+" + def.points() + " pts");
            ptsLbl.setFont(ptsLbl.getFont().deriveFont(Font.BOLD, 12f));
            ptsLbl.setForeground(unlocked ? new Color(195, 138, 0) : new Color(135, 140, 150));
            row.add(ptsLbl, BorderLayout.EAST);
            return row;
        });

        JScrollPane scroll = new JScrollPane(achList);
        scroll.setBorder(BorderFactory.createEmptyBorder(0, 12, 12, 12));

        add(top, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);

        refreshList();
        pack();
        setLocationRelativeTo(owner);
    }

    private void refreshList() {
        Object sel = categoryCombo.getSelectedItem();
        PouAchievementCatalog.Category filterCat = sel instanceof PouAchievementCatalog.Category c ? c : null;
        String q = searchField.getText().trim().toLowerCase(Locale.ROOT);

        listModel.clear();
        for (PouAchievementCatalog.AchievementDef def : PouAchievementCatalog.all()) {
            if (filterCat != null && def.category() != filterCat) {
                continue;
            }
            if (!q.isEmpty()) {
                String hay = (def.localizedTitle() + " " + def.localizedDesc() + " " + def.event())
                        .toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) {
                    continue;
                }
            }
            listModel.addElement(def);
        }
    }
}
