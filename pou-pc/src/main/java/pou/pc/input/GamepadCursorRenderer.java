package pou.pc.input;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Lightweight AWT {@link Graphics2D} overlay helper that draws the gamepad's virtual touch
 * cursor when {@link GamepadPouMapper#isCursorVisible()} is active.
 */
public final class GamepadCursorRenderer {

    private static final Color RING_IDLE = new Color(255, 255, 255, 230);
    private static final Color RING_PRESSED = new Color(90, 220, 120, 245);
    private static final Color FILL_IDLE = new Color(30, 144, 255, 110);
    private static final Color FILL_PRESSED = new Color(70, 210, 110, 160);
    private static final Color OUTLINE_SHADOW = new Color(0, 0, 0, 170);

    private GamepadCursorRenderer() {
    }

    public static void render(
            Graphics2D g2,
            GamepadPouMapper mapper,
            int vpX, int vpY, int vpW, int vpH,
            int surfaceW, int surfaceH) {

        if (g2 == null || mapper == null || !mapper.isCursorVisible() || surfaceW <= 0 || surfaceH <= 0) {
            return;
        }
        float px = vpX + (mapper.getCursorX() / surfaceW) * vpW;
        float py = vpY + (mapper.getCursorY() / surfaceH) * vpH;
        boolean pressed = mapper.isCursorTouchDown();

        int radius = pressed ? 11 : 14;
        int x = Math.round(px - radius);
        int y = Math.round(py - radius);
        int d = radius * 2;

        Graphics2D g = (Graphics2D) g2.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g.setColor(pressed ? FILL_PRESSED : FILL_IDLE);
            g.fillOval(x, y, d, d);

            g.setStroke(new BasicStroke(3.2f));
            g.setColor(OUTLINE_SHADOW);
            g.drawOval(x, y, d, d);

            g.setStroke(new BasicStroke(2.0f));
            g.setColor(pressed ? RING_PRESSED : RING_IDLE);
            g.drawOval(x, y, d, d);

            int dotR = 3;
            g.fillOval(Math.round(px - dotR), Math.round(py - dotR), dotR * 2, dotR * 2);
        } finally {
            g.dispose();
        }
    }
}
