package pou.pc.ui;

import pou.pc.achievements.PouAchievementCatalog;
import pou.pc.achievements.PouAchievementManager;
import pou.pc.input.ConsoleUiLocale;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Renders a crisp, slide-in golden trophy banner on the game canvas whenever a RecompAchievement
 * unlocks while playing standalone (automatically hidden when Recomp Launcher sends {@code quiet}).
 */
public final class AchievementToastRenderer {

    private AchievementToastRenderer() {
    }

    public static void render(
            Graphics2D g2,
            PouAchievementManager manager,
            int vpX, int vpY, int vpW, int vpH) {
        if (g2 == null || manager == null || manager.isQuietToasts()) {
            return;
        }
        PouAchievementManager.ActiveToast toast = manager.getActiveToast();
        if (toast == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float p = toast.progress(now);
        float alpha;
        float slideOffset;
        if (p < 0.12f) {
            float t = p / 0.12f;
            float ease = 1f - (1f - t) * (1f - t);
            alpha = ease;
            slideOffset = (1f - ease) * 32f;
        } else if (p > 0.85f) {
            float t = (p - 0.85f) / 0.15f;
            alpha = 1f - t;
            slideOffset = t * 18f;
        } else {
            alpha = 1f;
            slideOffset = 0f;
        }
        if (alpha <= 0.02f) {
            return;
        }

        PouAchievementCatalog.AchievementDef def = toast.def();
        String header = "pt".equals(ConsoleUiLocale.activeLang())
                ? "CONQUISTA DESBLOQUEADA  •  +" + def.points() + " pts"
                : "ACHIEVEMENT UNLOCKED  •  +" + def.points() + " pts";
        String title = def.localizedTitle();
        String desc = def.localizedDesc();

        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

            Font headerFont = new Font(Font.SANS_SERIF, Font.BOLD, 11);
            Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 14);
            Font descFont = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

            FontMetrics fmH = g.getFontMetrics(headerFont);
            FontMetrics fmT = g.getFontMetrics(titleFont);
            FontMetrics fmD = g.getFontMetrics(descFont);

            int textW = Math.max(fmH.stringWidth(header), Math.max(fmT.stringWidth(title), fmD.stringWidth(desc)));
            int iconSize = 40;
            int padX = 14;
            int boxW = Math.min(vpW - 32, Math.max(290, padX * 2 + iconSize + 12 + textW));
            int boxH = 70;
            int bx = vpX + vpW - boxW - 18;
            int by = vpY + 18 - Math.round(slideOffset);

            // Dark translucent card with warm golden border
            g.setColor(new Color(18, 20, 28, 232));
            g.fillRoundRect(bx, by, boxW, boxH, 16, 16);
            g.setStroke(new BasicStroke(2.0f));
            g.setColor(new Color(255, 204, 52, 235));
            g.drawRoundRect(bx, by, boxW, boxH, 16, 16);

            // Golden trophy badge circle
            int ix = bx + padX;
            int iy = by + (boxH - iconSize) / 2;
            g.setColor(new Color(255, 198, 40, 42));
            g.fillOval(ix, iy, iconSize, iconSize);
            g.setStroke(new BasicStroke(1.8f));
            g.setColor(new Color(255, 208, 60));
            g.drawOval(ix, iy, iconSize, iconSize);

            // Draw crisp geometric star/trophy emblem inside badge
            drawStar(g, ix + iconSize / 2.0, iy + iconSize / 2.0, 12.0, 5.5);

            int tx = ix + iconSize + 12;
            int maxTextW = bx + boxW - padX - tx;

            g.setFont(headerFont);
            g.setColor(new Color(255, 214, 72));
            g.drawString(trimText(header, fmH, maxTextW), tx, by + 20);

            g.setFont(titleFont);
            g.setColor(Color.WHITE);
            g.drawString(trimText(title, fmT, maxTextW), tx, by + 39);

            g.setFont(descFont);
            g.setColor(new Color(210, 214, 224));
            g.drawString(trimText(desc, fmD, maxTextW), tx, by + 57);
        } finally {
            g.dispose();
        }
    }

    private static void drawStar(Graphics2D g, double cx, double cy, double outerR, double innerR) {
        int[] xs = new int[10];
        int[] ys = new int[10];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2.0 + i * (Math.PI / 5.0);
            double r = (i % 2 == 0) ? outerR : innerR;
            xs[i] = (int) Math.round(cx + Math.cos(angle) * r);
            ys[i] = (int) Math.round(cy + Math.sin(angle) * r);
        }
        g.setColor(new Color(255, 215, 64));
        g.fillPolygon(xs, ys, 10);
    }

    private static String trimText(String s, FontMetrics fm, int maxWidth) {
        if (s == null || fm.stringWidth(s) <= maxWidth) {
            return s != null ? s : "";
        }
        String ell = "…";
        int cut = s.length();
        while (cut > 1 && fm.stringWidth(s.substring(0, cut) + ell) > maxWidth) {
            cut--;
        }
        return s.substring(0, cut) + ell;
    }
}
