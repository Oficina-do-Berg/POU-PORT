package pou.pc.core;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/**
 * Bridges Android {@link AlertDialog} instances to native Swing {@link JDialog} windows
 * (rendering title, message, inflated XML view trees with live {@link EditText}, clickable
 * {@link Button}/{@link TextView}, and {@link ImageView} bitmaps), while maintaining an active
 * registry for headless testing.
 */
public final class DialogSwingBridge {
    private static final CopyOnWriteArrayList<AlertDialog> ACTIVE_DIALOGS = new CopyOnWriteArrayList<>();
    private static volatile boolean gamepadHighlightActive = false;

    private DialogSwingBridge() {}

    public static void setGamepadHighlightActive(boolean active) {
        gamepadHighlightActive = active;
    }

    public static List<AlertDialog> getActiveDialogs() {
        return Collections.unmodifiableList(ACTIVE_DIALOGS);
    }

    /** Returns the topmost currently showing {@link AlertDialog}, or {@code null} if none. */
    public static AlertDialog getTopActiveDialog() {
        for (int i = ACTIVE_DIALOGS.size() - 1; i >= 0; i--) {
            AlertDialog d = ACTIVE_DIALOGS.get(i);
            if (d != null && d.isShowing()) {
                return d;
            }
        }
        return null;
    }

    /** Ensures a default button is visibly highlighted for gamepad navigation on {@code dialog}. */
    public static void ensureGamepadSelection(AlertDialog dialog) {
        gamepadHighlightActive = true;
        if (dialog == null || !dialog.isShowing()) {
            return;
        }
        JDialog peer = dialog.getSwingPeer();
        if (peer == null) {
            return;
        }
        runOnEdt(() -> applyGamepadButtonHighlight(dialog, peer, 0));
    }

    /** Moves the gamepad highlight across buttons in {@code dialog} by {@code delta} (-1 or +1). */
    public static void moveGamepadSelection(AlertDialog dialog, int delta) {
        gamepadHighlightActive = true;
        if (dialog == null || !dialog.isShowing()) {
            return;
        }
        JDialog peer = dialog.getSwingPeer();
        if (peer == null) {
            return;
        }
        runOnEdt(() -> applyGamepadButtonHighlight(dialog, peer, delta));
    }

    /** Activates the currently selected button on {@code dialog} (or dismisses simple message popups). */
    public static void confirmGamepadSelection(AlertDialog dialog) {
        if (dialog == null || !dialog.isShowing()) {
            return;
        }
        JDialog peer = dialog.getSwingPeer();
        if (peer != null) {
            runOnEdt(() -> {
                if (!dialog.isShowing()) {
                    return;
                }
                List<JButton> buttons = collectVisibleButtons(peer.getContentPane());
                if (!buttons.isEmpty()) {
                    int idx = resolveButtonIndex(dialog, buttons.size());
                    buttons.get(idx).doClick();
                    return;
                }
                confirmDialogHeadless(dialog);
            });
            return;
        }
        confirmDialogHeadless(dialog);
    }

    /** Cancels or dismisses {@code dialog} via the gamepad Back ({@code B}/{@code ○}) button. */
    public static void cancelOrDismissFromGamepad(AlertDialog dialog) {
        if (dialog == null || !dialog.isShowing()) {
            return;
        }
        boolean hasNegative = dialog.getNegativeText() != null || dialog.getNegativeListener() != null;
        boolean hasPositive = dialog.getPositiveText() != null || dialog.getPositiveListener() != null;
        Runnable action = () -> {
            if (!dialog.isShowing()) {
                return;
            }
            if (hasNegative) {
                dialog.clickButton(DialogInterface.BUTTON_NEGATIVE);
            } else if (dialog.isCancelable()) {
                dialog.cancel();
            } else if (hasPositive) {
                dialog.clickButton(DialogInterface.BUTTON_POSITIVE);
            } else {
                dialog.dismiss();
            }
        };
        if (dialog.getSwingPeer() != null) {
            runOnEdt(action);
        } else {
            action.run();
        }
    }

    private static void confirmDialogHeadless(AlertDialog dialog) {
        if (!dialog.isShowing()) {
            return;
        }
        if (dialog.getPositiveText() != null || dialog.getPositiveListener() != null) {
            dialog.clickButton(DialogInterface.BUTTON_POSITIVE);
        } else if (dialog.getNeutralText() != null || dialog.getNeutralListener() != null) {
            dialog.clickButton(DialogInterface.BUTTON_NEUTRAL);
        } else if (dialog.getNegativeText() != null || dialog.getNegativeListener() != null) {
            dialog.clickButton(DialogInterface.BUTTON_NEGATIVE);
        } else {
            dialog.dismiss();
        }
    }

    private static void applyGamepadButtonHighlight(AlertDialog dialog, JDialog peer, int delta) {
        if (!dialog.isShowing() || !peer.isDisplayable()) {
            return;
        }
        List<JButton> buttons = collectVisibleButtons(peer.getContentPane());
        if (buttons.isEmpty()) {
            return;
        }
        int idx = resolveButtonIndex(dialog, buttons.size());
        if (delta != 0) {
            idx = Math.floorMod(idx + delta, buttons.size());
        }
        dialog.setGamepadSelectedButtonIndex(idx);

        Border selectedBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xFF, 0xB8, 0x00), 3, true),
                BorderFactory.createEmptyBorder(3, 10, 3, 10));
        for (int i = 0; i < buttons.size(); i++) {
            JButton b = buttons.get(i);
            Object orig = b.getClientProperty("pou.origBorder");
            if (orig == null) {
                b.putClientProperty("pou.origBorder", b.getBorder() != null ? b.getBorder() : BorderFactory.createEmptyBorder());
                orig = b.getClientProperty("pou.origBorder");
            }
            if (i == idx) {
                b.setBorder(selectedBorder);
                if (peer.getRootPane() != null) {
                    peer.getRootPane().setDefaultButton(b);
                }
                b.requestFocusInWindow();
            } else if (orig instanceof Border origBorder) {
                b.setBorder(origBorder);
            }
        }
        peer.repaint();
    }

    private static int resolveButtonIndex(AlertDialog dialog, int count) {
        int cur = dialog.getGamepadSelectedButtonIndex();
        if (cur < 0 || cur >= count) {
            // Default to rightmost button (Positive / OK / Confirm in FlowLayout.RIGHT button bar)
            return count - 1;
        }
        return cur;
    }

    private static List<JButton> collectVisibleButtons(Container root) {
        List<JButton> out = new ArrayList<>();
        if (root == null) {
            return out;
        }
        collectVisibleButtonsRecursive(root, out);
        return out;
    }

    private static void collectVisibleButtonsRecursive(Container c, List<JButton> out) {
        for (Component comp : c.getComponents()) {
            if (!comp.isVisible()) {
                continue;
            }
            if (comp instanceof JButton jb && jb.isEnabled()) {
                out.add(jb);
            } else if (comp instanceof Container child) {
                collectVisibleButtonsRecursive(child, out);
            }
        }
    }

    public static void showDialog(AlertDialog dialog) {
        if (dialog == null) {
            return;
        }
        ACTIVE_DIALOGS.addIfAbsent(dialog);
        PouRuntimeConfig cfg = dialog.getRuntimeConfig();
        cfg.notifyDialogShown(dialog);
        if (!cfg.isUseSwingUi()) {
            return;
        }
        runOnEdt(() -> openOrRefreshSwingDialog(dialog));
    }

    public static void dismissDialog(AlertDialog dialog) {
        if (dialog == null) {
            return;
        }
        ACTIVE_DIALOGS.remove(dialog);
        JDialog peer = dialog.getSwingPeer();
        dialog.setSwingPeer(null);
        if (peer != null) {
            runOnEdt(() -> {
                Window owner = peer.getOwner();
                peer.setVisible(false);
                peer.dispose();
                if (owner != null && owner.isVisible()) {
                    owner.toFront();
                    owner.requestFocus();
                }
            });
        }
        dialog.getRuntimeConfig().notifyDialogDismissed(dialog);
    }

    /** Builds a populated Swing content panel representing {@code dialog}'s title, message, views, and buttons. */
    public static JPanel buildContentPanel(AlertDialog dialog) {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel center = new JPanel();
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));

        CharSequence msg = dialog.getMessage();
        if (msg != null && !msg.isEmpty()) {
            JLabel msgLabel = new JLabel("<html><body style='width:300px'>" + escapeHtml(msg.toString()) + "</body></html>");
            msgLabel.setAlignmentX(0.0f);
            center.add(msgLabel);
            center.add(Box.createVerticalStrut(8));
        }

        View contentView = dialog.getContentView();
        if (contentView != null) {
            JComponent swingView = toSwingComponent(contentView);
            swingView.setAlignmentX(0.0f);
            center.add(swingView);
        }
        root.add(center, BorderLayout.CENTER);

        if (dialog.hasDialogButtons()) {
            JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            addDialogButton(btnBar, dialog, dialog.getNegativeText(), DialogInterface.BUTTON_NEGATIVE, dialog.getNegativeListener());
            addDialogButton(btnBar, dialog, dialog.getNeutralText(), DialogInterface.BUTTON_NEUTRAL, dialog.getNeutralListener());
            addDialogButton(btnBar, dialog, dialog.getPositiveText(), DialogInterface.BUTTON_POSITIVE, dialog.getPositiveListener());
            root.add(btnBar, BorderLayout.SOUTH);
        } else if (contentView == null && dialog.isCancelable()) {
            JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            JButton okBtn = new JButton("OK");
            okBtn.addActionListener(e -> dialog.dismiss());
            btnBar.add(okBtn);
            root.add(btnBar, BorderLayout.SOUTH);
        }
        return root;
    }

    /** Converts an Android {@link View} hierarchy into interactive Swing {@link JComponent}s. */
    public static JComponent toSwingComponent(View view) {
        JComponent result;
        if (view instanceof LinearLayout ll) {
            JPanel panel = new JPanel();
            int axis = ll.getOrientation() == LinearLayout.VERTICAL ? BoxLayout.Y_AXIS : BoxLayout.X_AXIS;
            panel.setLayout(new BoxLayout(panel, axis));
            for (View child : ll.getChildren()) {
                JComponent childComp = toSwingComponent(child);
                childComp.setAlignmentX(0.0f);
                panel.add(childComp);
                if (axis == BoxLayout.Y_AXIS) {
                    panel.add(Box.createVerticalStrut(6));
                } else {
                    panel.add(Box.createHorizontalStrut(6));
                }
            }
            result = panel;
        } else if (view instanceof ViewGroup vg) {
            JPanel panel = new JPanel();
            panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
            for (View child : vg.getChildren()) {
                panel.add(toSwingComponent(child));
            }
            result = panel;
        } else if (view instanceof EditText et) {
            boolean password = (et.getInputType() & 0xF0) == 0x80;
            JTextComponent field = password ? new JPasswordField(22) : new JTextField(22);
            field.setText(et.getText().toString());
            field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
            AtomicBoolean updating = new AtomicBoolean(false);
            et.setExternalTextSync(newText -> {
                if (!updating.get() && !field.getText().equals(newText)) {
                    runOnEdt(() -> {
                        updating.set(true);
                        try {
                            field.setText(newText);
                        } finally {
                            updating.set(false);
                        }
                    });
                }
            });
            field.getDocument().addDocumentListener(new DocumentListener() {
                private void sync() {
                    if (updating.get()) {
                        return;
                    }
                    updating.set(true);
                    try {
                        et.setTextFromExternal(field.getText());
                    } finally {
                        updating.set(false);
                    }
                }

                @Override public void insertUpdate(DocumentEvent e) { sync(); }
                @Override public void removeUpdate(DocumentEvent e) { sync(); }
                @Override public void changedUpdate(DocumentEvent e) { sync(); }
            });
            result = field;
        } else if (view instanceof Button btn) {
            String label = btn.getText() != null ? btn.getText().toString() : "";
            JButton jb = new JButton(label);
            jb.addActionListener(e -> btn.performClick());
            result = jb;
        } else if (view instanceof TextView tv) {
            String label = tv.getText() != null ? tv.getText().toString() : "";
            boolean isClickableLink = tv.isClickable() || tv.getOnClickListener() != null || tv.getLinksClickable();
            if (isClickableLink) {
                JLabel link = new JLabel("<html><a href=''>" + escapeHtml(label) + "</a></html>");
                link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                link.setForeground(new Color(0x1E6BD6));
                link.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        tv.performClick();
                    }
                });
                result = link;
            } else {
                result = new JLabel(label);
            }
        } else if (view instanceof ImageView iv) {
            JLabel imgLabel = new JLabel();
            Runnable syncImage = () -> {
                BufferedImage img = bitmapToBufferedImage(iv.getImageBitmap());
                imgLabel.setIcon(img != null ? new ImageIcon(img) : null);
            };
            syncImage.run();
            iv.setBitmapChangeListener(() -> runOnEdt(syncImage));
            result = imgLabel;
        } else {
            result = new JPanel();
        }

        int pL = view.getPaddingLeft();
        int pT = view.getPaddingTop();
        int pR = view.getPaddingRight();
        int pB = view.getPaddingBottom();
        if (pL != 0 || pT != 0 || pR != 0 || pB != 0) {
            result.setBorder(BorderFactory.createEmptyBorder(pT, pL, pB, pR));
        }
        return result;
    }

    private static void addDialogButton(
            JPanel bar,
            AlertDialog dialog,
            CharSequence text,
            int which,
            DialogInterface.OnClickListener listener) {
        if (text == null && listener == null) {
            return;
        }
        String label = text != null ? text.toString() : "OK";
        JButton btn = new JButton(label);
        btn.addActionListener(e -> {
            dialog.clickButton(which);
        });
        bar.add(btn);
    }

    private static void openOrRefreshSwingDialog(AlertDialog dialog) {
        JDialog peer = dialog.getSwingPeer();
        if (peer == null) {
            Window owner = findActiveWindow();
            peer = new JDialog(owner, dialog.getTitle() != null ? dialog.getTitle().toString() : "Pou");
            peer.setModal(false);
            peer.setDefaultCloseOperation(dialog.isCancelable()
                    ? WindowConstants.DISPOSE_ON_CLOSE
                    : WindowConstants.DO_NOTHING_ON_CLOSE);
            peer.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    if (dialog.isCancelable()) {
                        dialog.cancel();
                    }
                }
            });
            dialog.setSwingPeer(peer);
        } else {
            peer.setTitle(dialog.getTitle() != null ? dialog.getTitle().toString() : "Pou");
        }
        peer.setContentPane(buildContentPanel(dialog));
        peer.pack();
        peer.setLocationRelativeTo(peer.getOwner());
        if (!peer.isVisible()) {
            peer.setVisible(true);
        }
        peer.toFront();
        peer.requestFocus();
        if (gamepadHighlightActive) {
            applyGamepadButtonHighlight(dialog, peer, 0);
        }
    }

    private static Window findActiveWindow() {
        for (Frame f : Frame.getFrames()) {
            if (f.isVisible()) {
                return f;
            }
        }
        return null;
    }

    private static BufferedImage bitmapToBufferedImage(Bitmap bmp) {
        if (bmp == null || bmp.getWidth() <= 0 || bmp.getHeight() <= 0) {
            return null;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] pixels = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, h, pixels, 0, w);
        return img;
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\n", "<br/>");
    }

    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }
}
