package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.input.KeyBindingConfig.InputAction;
import java.util.Objects;

public final class ReplayEvent {
    private final long offsetNs;
    private final EventKind kind;
    private final InputAction action;

    public ReplayEvent(long offsetNs, EventKind kind, InputAction action) {
        this.offsetNs = Math.max(0L, offsetNs);
        this.kind = Objects.requireNonNull(kind, "kind");
        this.action = Objects.requireNonNull(action, "action");
    }

    public static ReplayEvent down(long offsetNs, InputAction action) {
        return new ReplayEvent(offsetNs, EventKind.ACTION_DOWN, action);
    }

    public static ReplayEvent up(long offsetNs, InputAction action) {
        return new ReplayEvent(offsetNs, EventKind.ACTION_UP, action);
    }

    public long getOffsetNs()       { return offsetNs; }
    public EventKind getKind()      { return kind; }
    public InputAction getAction()  { return action; }
}