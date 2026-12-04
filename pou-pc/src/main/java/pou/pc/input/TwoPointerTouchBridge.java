package pou.pc.input;

import android.view.MotionEvent;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Exact 2-channel multi-touch bridge matching {@code me.pou.app.view.AppView.onTouchEvent}'s
 * internal 2-slot state machine ({@code C/I/J} = slot 0, {@code O/U/V} = slot 1, {@code f0 == slot1Active}).
 *
 * <p>Guarantees that pressing/releasing/moving two independent touch channels in any order
 * (e.g., Jump before Move or Gas before Brake, or releasing one while pressing the other on the
 * exact same frame) always preserves {@code AppView.f0 == slot1Active} and never drops an
 * {@code ACTION_UP}/{@code ACTION_POINTER_UP} event before Pou's logic loop consumes it.</p>
 */
public final class TwoPointerTouchBridge {

    private final Consumer<MotionEvent> dispatcher;

    // Logical slot assignment for channel A and channel B: -1 = inactive, 0 = AppView slot 1, 1 = AppView slot 2
    private int slotA = -1;
    private int slotB = -1;

    // Physical AppView slot state (invariant: AppView.f0 == slot1Active)
    private boolean slot0Active = false;
    private float slot0X = 0f;
    private float slot0Y = 0f;

    private boolean slot1Active = false;
    private float slot1X = 0f;
    private float slot1Y = 0f;

    public TwoPointerTouchBridge(Consumer<MotionEvent> dispatcher) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    public boolean isAnyActive() {
        return slot0Active || slot1Active;
    }

    /**
     * Synchronizes both logical touch channels to the requested pressed/position state.
     */
    public void update(
            boolean aDown, float ax, float ay,
            boolean bDown, float bx, float by) {

        boolean aWasDown = slotA >= 0;
        boolean bWasDown = slotB >= 0;

        // If one channel is pressing while the other is releasing (and only 1 slot was occupied),
        // press the new channel into the free slot FIRST, then release the old slot via ACTION_POINTER_UP.
        // This guarantees AppView never overwrites H/T before Pou's 62.5 TPS loop consumes the UP event!
        boolean aReleasing = aWasDown && !aDown;
        boolean bReleasing = bWasDown && !bDown;
        boolean aPressing = !aWasDown && aDown;
        boolean bPressing = !bWasDown && bDown;

        if ((aReleasing && bPressing) || (bReleasing && aPressing)) {
            if (aPressing) {
                slotA = pressIntoFreeSlot(ax, ay);
            }
            if (bPressing) {
                slotB = pressIntoFreeSlot(bx, by);
            }
            if (aReleasing) {
                releaseSlot(slotA);
                slotA = -1;
            }
            if (bReleasing) {
                releaseSlot(slotB);
                slotB = -1;
            }
            return;
        }

        // 1. Process releases first
        if (aReleasing) {
            releaseSlot(slotA);
            slotA = -1;
        }
        if (bReleasing) {
            releaseSlot(slotB);
            slotB = -1;
        }

        // 2. Process presses
        if (aPressing) {
            slotA = pressIntoFreeSlot(ax, ay);
        }
        if (bPressing) {
            slotB = pressIntoFreeSlot(bx, by);
        }

        // 3. Process coordinate moves for channels that stayed active
        boolean moved = false;
        if (aWasDown && aDown && slotA >= 0) {
            moved |= updateSlotCoords(slotA, ax, ay);
        }
        if (bWasDown && bDown && slotB >= 0) {
            moved |= updateSlotCoords(slotB, bx, by);
        }
        if (moved) {
            emitMove();
        }
    }

    /** Cleanly releases all active touch slots. */
    public void releaseAll() {
        if (slotA >= 0) {
            releaseSlot(slotA);
            slotA = -1;
        }
        if (slotB >= 0) {
            releaseSlot(slotB);
            slotB = -1;
        }
        if (slot0Active) {
            releaseSlot(0);
        }
        if (slot1Active) {
            releaseSlot(1);
        }
    }

    private int pressIntoFreeSlot(float x, float y) {
        if (!slot0Active && !slot1Active) {
            // Both free -> ACTION_DOWN fills slot 0 (sets AppView.f0 = false)
            slot0Active = true;
            slot0X = x;
            slot0Y = y;
            dispatcher.accept(MotionEvent.obtain(
                    MotionEvent.ACTION_DOWN,
                    new int[] { 0 },
                    new float[] { x },
                    new float[] { y }));
            return 0;
        }
        if (slot0Active && !slot1Active) {
            // Slot 0 active (f0 == false) -> ACTION_POINTER_DOWN (idx=1) fills slot 1 (sets AppView.f0 = true)
            slot1Active = true;
            slot1X = x;
            slot1Y = y;
            int action = MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
            dispatcher.accept(MotionEvent.obtain(
                    action,
                    new int[] { 0, 1 },
                    new float[] { slot0X, slot1X },
                    new float[] { slot0Y, slot1Y }));
            return 1;
        }
        if (!slot0Active && slot1Active) {
            // Slot 1 active (f0 == true) -> ACTION_POINTER_DOWN (idx=0) calls AppView.i(e) -> fills slot 0 (keeps f0 = true)
            slot0Active = true;
            slot0X = x;
            slot0Y = y;
            int action = MotionEvent.ACTION_POINTER_DOWN | (0 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
            dispatcher.accept(MotionEvent.obtain(
                    action,
                    new int[] { 0, 1 },
                    new float[] { slot0X, slot1X },
                    new float[] { slot0Y, slot1Y }));
            return 0;
        }
        // Fallback (should never happen with 2 channels)
        slot0X = x;
        slot0Y = y;
        emitMove();
        return 0;
    }

    private void releaseSlot(int slot) {
        if (slot == 0 && slot0Active) {
            if (slot1Active) {
                // Both active -> ACTION_POINTER_UP (idx=0, pid=0) calls AppView.j() and keeps f0 = true
                int action = MotionEvent.ACTION_POINTER_UP | (0 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                dispatcher.accept(MotionEvent.obtain(
                        action,
                        new int[] { 0, 1 },
                        new float[] { slot0X, slot1X },
                        new float[] { slot0Y, slot1Y }));
            } else {
                // Only slot 0 active (f0 == false) -> ACTION_UP calls AppView.j()
                dispatcher.accept(MotionEvent.obtain(
                        MotionEvent.ACTION_UP,
                        new int[] { 0 },
                        new float[] { slot0X },
                        new float[] { slot0Y }));
            }
            slot0Active = false;
        } else if (slot == 1 && slot1Active) {
            if (slot0Active) {
                // Both active -> ACTION_POINTER_UP (idx=1, pid=1) calls AppView.k() and sets f0 = false
                int action = MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                dispatcher.accept(MotionEvent.obtain(
                        action,
                        new int[] { 0, 1 },
                        new float[] { slot0X, slot1X },
                        new float[] { slot0Y, slot1Y }));
            } else {
                // Only slot 1 active (f0 == true) -> ACTION_UP sees f0 == true, calls AppView.k() and sets f0 = false
                dispatcher.accept(MotionEvent.obtain(
                        MotionEvent.ACTION_UP,
                        new int[] { 1 },
                        new float[] { slot1X },
                        new float[] { slot1Y }));
            }
            slot1Active = false;
        }
    }

    private boolean updateSlotCoords(int slot, float x, float y) {
        if (slot == 0) {
            if (Math.abs(x - slot0X) > 0.5f || Math.abs(y - slot0Y) > 0.5f) {
                slot0X = x;
                slot0Y = y;
                return true;
            }
        } else if (slot == 1) {
            if (Math.abs(x - slot1X) > 0.5f || Math.abs(y - slot1Y) > 0.5f) {
                slot1X = x;
                slot1Y = y;
                return true;
            }
        }
        return false;
    }

    private void emitMove() {
        if (slot0Active && slot1Active) {
            dispatcher.accept(MotionEvent.obtain(
                    MotionEvent.ACTION_MOVE,
                    new int[] { 0, 1 },
                    new float[] { slot0X, slot1X },
                    new float[] { slot0Y, slot1Y }));
        } else if (slot0Active) {
            dispatcher.accept(MotionEvent.obtain(
                    MotionEvent.ACTION_MOVE,
                    new int[] { 0 },
                    new float[] { slot0X },
                    new float[] { slot0Y }));
        } else if (slot1Active) {
            dispatcher.accept(MotionEvent.obtain(
                    MotionEvent.ACTION_MOVE,
                    new int[] { 1 },
                    new float[] { slot1X },
                    new float[] { slot1Y }));
        }
    }
}
