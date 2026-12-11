package org.example.ascendrix.core.input;

import org.example.ascendrix.core.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.core.mechanics.rotation.RotationDirection;

import java.util.ArrayDeque;

public class InputBuffer {

    private static final long NS_PER_FRAME = 1_000_000_000L / 60L;
    private static final long INPUT_POLL_NS = 1_000_000L; // 1000Hz (1ms)

    public static final double DEFAULT_IRS_BUFFER_FRAMES = 0.25;


    public record TimedInput(InputAction action, long timestampNs) {}

    // 1000Hz Discrete Action Queue
    private final ArrayDeque<TimedInput> actionQueue = new ArrayDeque<>();

    // IRS (Initial Rotation)
    private RotationDirection heldRotation = RotationDirection.NONE;
    private long rotationPressNs = -1L;
    private double irsBufferNs = DEFAULT_IRS_BUFFER_FRAMES * NS_PER_FRAME;
    private boolean irsConsumed = false;

    // IHS (Initial Hold)
    private boolean bufferedHold = false;

    /* ========================== 1000Hz Discrete Action Queue ========================== */

    public void enqueueAction(InputAction action, long nowNs) {
        if (action == null) return;
        long quantizedNs = (nowNs / INPUT_POLL_NS) * INPUT_POLL_NS;
        actionQueue.addLast(new TimedInput(action, quantizedNs));
    }

    public TimedInput pollActionUpTo(long simNowNs) {
        TimedInput next = actionQueue.peekFirst();
        if (next != null && next.timestampNs() <= simNowNs) {
            return actionQueue.pollFirst();
        }
        return null;
    }

    public boolean hasPendingActions() {
        return !actionQueue.isEmpty();
    }

    public void clearActionQueue() {
        actionQueue.clear();
    }




    /* ========================== IRS (Initial Rotation) ========================== */

    public void setIrsBufferFrames(int frames) {
        this.irsBufferNs = Math.max(0, frames) * NS_PER_FRAME;
    }

    public int getIrsBufferFrames() {
        return (int) Math.round((double) irsBufferNs / NS_PER_FRAME);
    }

    /** Updated by InputController when rotation key state changes. */
    public void setHeldRotation(RotationDirection dir, long nowNs) {
        if (dir == null || dir == RotationDirection.NONE) {
            clearRotation();
            return;
        }
        if (dir == heldRotation) {
            return;
        }
        heldRotation = dir;
        rotationPressNs = nowNs;
        irsConsumed = false;
    }

    /** Fires once on spawn only if Rotate is actively held for at least irsBufferFrames. */
    public RotationDirection getHeldIRS(long nowNs) {
        if (heldRotation == RotationDirection.NONE || irsConsumed || rotationPressNs < 0L) {
            return null;
        }
        if (nowNs - rotationPressNs < irsBufferNs) {
            return null;
        }
        irsConsumed = true;
        return heldRotation;
    }

    public void clearRotation() {
        heldRotation = RotationDirection.NONE;
        rotationPressNs = -1L;
        irsConsumed = false;
    }

    /* ========================== IHS (Initial Hold) & Reset ========================== */

    public void bufferHold() {
        bufferedHold = true;
    }

    public void clearHold() {
        bufferedHold = false;
    }

    public boolean isHoldHeld() {
        return bufferedHold;
    }

    public void clearAll() {
        clearActionQueue();
        clearRotation();
        clearHold();
    }
}