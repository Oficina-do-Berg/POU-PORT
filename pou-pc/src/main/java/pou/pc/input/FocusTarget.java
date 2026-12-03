package pou.pc.input;

/**
 * Represents a single focusable interactive element discovered live inside Pou's active scene
 * or overlay dialog, stored in Pou virtual coordinates ({@code 0..AppView.j}, {@code 0..AppView.k}).
 */
public record FocusTarget(
        String id,
        float left,
        float top,
        float width,
        float height,
        ActionKind actionKind,
        int priorityGroup,
        Object scrollContainer,
        int scrollItemIndex,
        float rawItemTop,
        float rawItemHeight
) {

    public enum ActionKind {
        TAP,
        CLEAN_POOP,
        DRAG_TO_POU,
        RUB_POU,
        TOSS_BALL,
        PET_POU,
        WATER_FLOWERS,
        SLIDE_GRID,
        SWAP_GRID,
        DRAW_PATH
    }

    public float centerX() {
        return left + width * 0.5f;
    }

    public float centerY() {
        return top + height * 0.5f;
    }

    public float right() {
        return left + width;
    }

    public float bottom() {
        return top + height;
    }

    public boolean isScrollItem() {
        return scrollContainer != null && scrollItemIndex >= 0;
    }

    public String actionHint(boolean playstation) {
        return ConsoleUiLocale.actionHint(actionKind, playstation);
    }
}
