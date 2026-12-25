package org.example.ascendrix.shell.input;

import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.shell.input.KeyBindingConfig.InputAction;

import java.util.ArrayDeque;

public class InputBuffer {

    private static final long INPUT_POLL_NS = 1_000_000L; // 1000 Hz (1 ms)

    public record TimedInput(InputAction action, long timestampNs) {}

    // 1000 Hz Discrete Action Queue
    private final ArrayDeque<TimedInput> actionQueue = new ArrayDeque<>();

    // IRS (Initial Rotation)
    private RotationDirection bufferedIRS = RotationDirection.NONE;

    // IHS (Initial Hold)
    private boolean bufferedHold = false;

    /* ========================== 1000 Hz Discrete Action Queue ========================== */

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

    public void clearActionQueue() {
        actionQueue.clear();
    }

    /* ========================== IRS (Initial Rotation) ========================== */

    public void bufferIRS(RotationDirection dir) {
        if (dir != null && dir != RotationDirection.NONE) {
            bufferedIRS = dir;
        }
    }

    public RotationDirection consumeIRS() {
        RotationDirection result = bufferedIRS;
        bufferedIRS = RotationDirection.NONE;
        return (result != RotationDirection.NONE) ? result : null;
    }

    public void clearIRS() {
        bufferedIRS = RotationDirection.NONE;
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
        clearIRS();
        clearHold();
    }
}