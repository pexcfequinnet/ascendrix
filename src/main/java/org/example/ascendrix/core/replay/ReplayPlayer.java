package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.input.KeyBindingConfig.InputAction;

import java.util.List;
import java.util.Objects;

public final class ReplayPlayer {
    private static final long COUNTDOWN_OFFSET_NS = 2_000_000_000L;

    private final ReplayData replay;
    private int cursor = 0;
    private long startSimNs = -1L;

    private boolean lastWasLeft = true;
    private RotationDirection lastRotationHeld = RotationDirection.NONE;
    private boolean left;
    private boolean right;
    private boolean softDrop;
    private boolean rotateCW;
    private boolean rotateCCW;
    private boolean rotate180;
    private boolean hardDrop;
    private boolean hold;

    public ReplayPlayer(ReplayData replay) {
        this.replay = Objects.requireNonNull(replay, "replay");
    }

    public void begin(long startSimNs) {
        this.startSimNs = startSimNs;
        this.cursor = 0;
        this.lastWasLeft = true;
        this.lastRotationHeld = RotationDirection.NONE;
        this.left = false;
        this.right = false;
        this.softDrop = false;
        this.rotateCW = false;
        this.rotateCCW = false;
        this.rotate180 = false;
        this.hardDrop = false;
        this.hold = false;
    }

    /** Executes all recorded input edges up to simNowNs directly on GameSession. */
    public void feedUpTo(long simNowNs, GameSession session) {
        if (startSimNs < 0L || session == null) return;

        long elapsedNs = Math.max(0L, simNowNs - startSimNs);
        List<ReplayEvent> events = replay.getEvents();

        while (cursor < events.size()) {
            ReplayEvent ev = events.get(cursor);
            if (ev.offsetNs() > elapsedNs) break;

            long exactTs = startSimNs + ev.offsetNs();
            if (ev.kind() == EventKind.ACTION_DOWN) {
                applyDown(ev.action(), exactTs, session);
            } else {
                applyUp(ev.action(), session);
            }
            cursor++;
        }
    }

    public long getTotalDurationNs() {
        List<ReplayEvent> events = replay.getEvents();
        long lastEventNs = events.isEmpty() ? 0L : events.getLast().offsetNs();
        long gameplayNs = replay.getDurationMs() * 1_000_000L;
        long total = (gameplayNs > 0L) ? (gameplayNs + COUNTDOWN_OFFSET_NS) : lastEventNs;
        return Math.max(total, lastEventNs);
    }

    private void applyDown(InputAction action, long ts, GameSession session) {
        if (action == null) return;
        boolean playable = session.getPhase().isPlayable();
        boolean canAct = session.canControlPiece();

        switch (action) {
            case LEFT -> {
                if (!left) {
                    left = true;
                    lastWasLeft = true;
                    if (playable && canAct) session.move(-1, ts);
                }
            }
            case RIGHT -> {
                if (!right) {
                    right = true;
                    lastWasLeft = false;
                    if (playable && canAct) session.move(1, ts);
                }
            }
            case SOFT_DROP -> softDrop = true;
            case ROTATE_CCW -> {
                if (!rotateCCW) {
                    rotateCCW = true;
                    lastRotationHeld = RotationDirection.CCW;
                    session.setHeldIRS(getHeldIRS());
                    if (playable && canAct) session.rotate(RotationDirection.CCW, ts);
                }
            }
            case ROTATE_CW -> {
                if (!rotateCW) {
                    rotateCW = true;
                    lastRotationHeld = RotationDirection.CW;
                    session.setHeldIRS(getHeldIRS());
                    if (playable && canAct) session.rotate(RotationDirection.CW, ts);
                }
            }
            case ROTATE_180 -> {
                if (!rotate180) {
                    rotate180 = true;
                    lastRotationHeld = RotationDirection.FLIP;
                    session.setHeldIRS(getHeldIRS());
                    if (playable && canAct) session.rotate(RotationDirection.FLIP, ts);
                }
            }
            case HOLD -> {
                if (!hold) {
                    hold = true;
                    session.setHoldHeld(true);
                    if (playable && canAct) session.hold(ts);
                }
            }
            case HARD_DROP -> {
                if (!hardDrop) {
                    hardDrop = true;
                    if (playable && canAct) session.hardDrop(ts);
                }
            }
        }
    }

    private void applyUp(InputAction action, GameSession session) {
        if (action == null) return;
        switch (action) {
            case LEFT -> left = false;
            case RIGHT -> right = false;
            case SOFT_DROP -> softDrop = false;
            case ROTATE_CCW -> {
                rotateCCW = false;
                session.setHeldIRS(getHeldIRS());
            }
            case ROTATE_CW -> {
                rotateCW = false;
                session.setHeldIRS(getHeldIRS());
            }
            case ROTATE_180 -> {
                rotate180 = false;
                session.setHeldIRS(getHeldIRS());
            }
            case HOLD -> {
                hold = false;
                session.setHoldHeld(false);
            }
            case HARD_DROP -> hardDrop = false;
        }
    }

    private RotationDirection getHeldIRS() {
        int heldCount = (rotateCW ? 1 : 0) + (rotateCCW ? 1 : 0) + (rotate180 ? 1 : 0);
        if (heldCount == 0) return RotationDirection.NONE;
        if (heldCount > 1 && isRotationHeld(lastRotationHeld)) {
            return lastRotationHeld;
        }
        if (rotate180) return RotationDirection.FLIP;
        if (rotateCW) return RotationDirection.CW;
        if (rotateCCW) return RotationDirection.CCW;
        return RotationDirection.NONE;
    }

    private boolean isRotationHeld(RotationDirection dir) {
        return switch (dir) {
            case CW -> rotateCW;
            case CCW -> rotateCCW;
            case FLIP -> rotate180;
            case NONE -> false;
        };
    }

    private static boolean isSessionActive(GameSession session) {
        return session != null && (session.getPhase().isPlayable() || session.isSpawning());
    }

    public int getHorizontalDir(GameSession session) {
        if (!isSessionActive(session)) return 0;
        if (left && right) return lastWasLeft ? -1 : 1;
        if (left) return -1;
        if (right) return 1;
        return 0;
    }

    public boolean isSoftDropHeld(GameSession session) {
        return isSessionActive(session) && softDrop;
    }

    public boolean verifyPlacement(int pieceIndex, TetrominoType type, int x, int y, int rotation) {
        List<PiecePlacement> placements = replay.getPlacements();
        if (pieceIndex < 0 || pieceIndex >= placements.size()) return true;
        PiecePlacement expected = placements.get(pieceIndex);
        return expected.type() == type
                && expected.x() == x
                && expected.y() == y
                && expected.rotation() == rotation;
    }

    public ReplayData getReplay() { return replay; }
    public boolean isFinished()   { return cursor >= replay.getEvents().size(); }

    public float getProgressRatio(long simNowNs) {
        if (startSimNs < 0L) return 0f;
        long totalNs = getTotalDurationNs();
        if (totalNs <= 0L) return isFinished() ? 1f : 0f;
        return Math.clamp((float) Math.max(0L, simNowNs - startSimNs) / (float) totalNs, 0f, 1f);
    }
}