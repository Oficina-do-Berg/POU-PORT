package pou.pc.input;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Renders a crisp, animated console-style selection highlight around the currently focused
 * Pou UI button/item/grid cell, plus a contextual PlayStation/Xbox action badge.
 */
public final class ConsoleFocusRenderer {

    private ConsoleFocusRenderer() {
    }

    public static void render(
            Graphics2D g2,
            ConsoleGamepadController controller,
            int vpX, int vpY, int vpW, int vpH,
            int surfaceW, int surfaceH) {
        if (g2 == null || controller == null || surfaceW <= 0 || surfaceH <= 0) {
            return;
        }

        // 1. Optional aiming reticle for aim-based minigames
        if (controller.isAimReticleVisible()) {
            float sx = controller.getAimSurfaceX();
            float sy = controller.getAimSurfaceY();
            float px = vpX + (sx / surfaceW) * vpW;
            float py = vpY + (sy / surfaceH) * vpH;
            renderAimReticle(g2, px, py);
        }

        // 2. Console snap-focus highlight ring
        if (controller.isFocusVisible()) {
            renderFocusRing(g2, controller, vpX, vpY, vpW, vpH, surfaceW, surfaceH);
        }

        // 3. Localized control hint pill when controller is active inside a minigame or Outside activity
        String mgHint = controller.getActiveMinigameHint();
        if (mgHint != null && !mgHint.isEmpty()) {
            renderMinigameHintBar(g2, mgHint, vpX, vpY, vpW, vpH, controller.isHintInOutsideSky());
        }
    }

    private static void renderFocusRing(
            Graphics2D g2,
            ConsoleGamepadController controller,
            int vpX, int vpY, int vpW, int vpH,
            int surfaceW, int surfaceH) {
        FocusTarget target = controller.getFocusedTarget();
        float scale = controller.getCurrentVirtualScale();
        if (target == null || scale <= 0f) {
            return;
        }

        float sx1 = target.left() * scale;
        float sy1 = target.top() * scale;
        float sw = target.width() * scale;
        float sh = target.height() * scale;

        float x = vpX + (sx1 / surfaceW) * vpW;
        float y = vpY + (sy1 / surfaceH) * vpH;
        float w = (sw / surfaceW) * vpW;
        float h = (sh / surfaceH) * vpH;

        if (w < 8f || h < 8f) {
            return;
        }

        double t = (System.nanoTime() / 1_000_000_000.0);
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 7.0));
        float pad = 4.0f + pulse * 2.5f;
        int rx = Math.round(x - pad);
        int ry = Math.round(y - pad);
        int rw = Math.round(w + pad * 2f);
        int rh = Math.round(h + pad * 2f);
        int arc = Math.min(24, Math.max(12, Math.min(rw, rh) / 4));
        boolean grabbing = controller.isActiveTouchGrabHighlight();

        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Subtle inner warm glow (cyan-green when actively sliding/drawing path!)
            int fillAlpha = Math.round((grabbing ? 46 : 28) + pulse * 22);
            g.setColor(grabbing ? new Color(60, 245, 220, fillAlpha) : new Color(255, 224, 90, fillAlpha));
            g.fillRoundRect(rx, ry, rw, rh, arc, arc);

            // Dark outer shadow stroke for high contrast on bright/white menus
            g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0, 0, 0, 175));
            g.drawRoundRect(rx, ry, rw, rh, arc, arc);

            // Crisp golden-yellow (or cyan when grabbing/drawing) console selection border
            int gVal = Math.round(212 + pulse * 36);
            g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(grabbing ? new Color(55, 250, 215, 248) : new Color(255, gVal, 45, 245));
            g.drawRoundRect(rx, ry, rw, rh, arc, arc);

            // Contextual action badge at top-right corner so it never covers item labels below icons
            String badge = target.actionHint(controller.isPlayStationController());
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            FontMetrics fm = g.getFontMetrics();
            int bPadX = 7;
            int bPadY = 3;
            int bw = fm.stringWidth(badge) + bPadX * 2;
            int bh = fm.getHeight() + bPadY * 2;
            int bx = Math.min(vpX + vpW - bw - 4, Math.max(vpX + 4, rx + rw - bw + 6));
            int by = Math.min(vpY + vpH - bh - 4, Math.max(vpY + 4, ry - bh / 2));

            g.setColor(new Color(22, 24, 30, 225));
            g.fillRoundRect(bx, by, bw, bh, bh, bh);
            g.setStroke(new BasicStroke(1.6f));
            g.setColor(grabbing ? new Color(60, 250, 215, 240) : new Color(255, 220, 60, 240));
            g.drawRoundRect(bx, by, bw, bh, bh, bh);
            g.setColor(Color.WHITE);
            g.drawString(badge, bx + bPadX, by + bPadY + fm.getAscent());
        } finally {
            g.dispose();
        }
    }

    private static void renderMinigameHintBar(
            Graphics2D g2, String hint, int vpX, int vpY, int vpW, int vpH, boolean placeInUpperSky) {
        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            FontMetrics fm = g.getFontMetrics();
            int padX = 14;
            int padY = 5;
            int bw = fm.stringWidth(hint) + padX * 2;
            int bh = fm.getHeight() + padY * 2;
            int bx = vpX + (vpW - bw) / 2;
            int by = placeInUpperSky
                    ? vpY + Math.round(vpH * 0.295f)
                    : vpY + vpH - bh - 10;

            g.setColor(new Color(16, 18, 24, 195));
            g.fillRoundRect(bx, by, bw, bh, bh, bh);
            g.setStroke(new BasicStroke(1.4f));
            g.setColor(new Color(255, 220, 75, 200));
            g.drawRoundRect(bx, by, bw, bh, bh, bh);
            g.setColor(new Color(248, 248, 250));
            g.drawString(hint, bx + padX, by + padY + fm.getAscent());
        } finally {
            g.dispose();
        }
    }

    private static void renderAimReticle(Graphics2D g2, float px, float py) {
        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int r = 16;
            int cx = Math.round(px);
            int cy = Math.round(py);
            g.setStroke(new BasicStroke(4.0f));
            g.setColor(new Color(0, 0, 0, 170));
            g.drawOval(cx - r, cy - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(2.2f));
            g.setColor(new Color(255, 225, 65, 245));
            g.drawOval(cx - r, cy - r, r * 2, r * 2);
            g.drawLine(cx - r - 6, cy, cx - 5, cy);
            g.drawLine(cx + 5, cy, cx + r + 6, cy);
            g.drawLine(cx, cy - r - 6, cx, cy - 5);
            g.drawLine(cx, cy + 5, cx, cy + r + 6);
        } finally {
            g.dispose();
        }
    }
}
