package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.input.InputBuffer;
import org.example.ascendrix.core.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.GameSession;

import java.util.List;
import java.util.Objects;

public final class ReplayPlayer {
    private final ReplayData replay;
    private int cursor = 0;
    private long startSimNs = -1L;
    private static final long COUNTDOWN_OFFSET_NS = 2_000_000_000L;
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

    public void feedUpTo(long simNowNs, GameSession session, InputBuffer buffer) {
        if (startSimNs < 0L || buffer == null || session == null) return;

        long elapsedNs = Math.max(0L, simNowNs - startSimNs);
        List<ReplayEvent> events = replay.getEvents();

        while (cursor < events.size()) {
            ReplayEvent ev = events.get(cursor);
            if (ev.getOffsetNs() > elapsedNs) break;

            long exactTs = startSimNs + ev.getOffsetNs();
            if (ev.getKind() == EventKind.ACTION_DOWN) {
                applyDown(ev.getAction(), exactTs, buffer);
            } else {
                applyUp(ev.getAction(), buffer);
            }
            cursor++;
        }
    }
    public long getTotalDurationNs() {
        List<ReplayEvent> events = replay.getEvents();
        long lastEventNs = events.isEmpty() ? 0L : events.getLast().getOffsetNs();
        long gameplayNs = replay.getDurationMs() * 1_000_000L;
        long total = (gameplayNs > 0L) ? (gameplayNs + COUNTDOWN_OFFSET_NS) : lastEventNs;
        return Math.max(total, lastEventNs);
    }

    private void applyDown(InputAction action, long ts, InputBuffer buffer) {
        if (action == null) return;
        switch (action) {
            case LEFT -> {
                if (!left) {
                    left = true;
                    lastWasLeft = true;
                    buffer.enqueueAction(InputAction.LEFT, ts);
                }
            }
            case RIGHT -> {
                if (!right) {
                    right = true;
                    lastWasLeft = false;
                    buffer.enqueueAction(InputAction.RIGHT, ts);
                }
            }
            case SOFT_DROP -> softDrop = true;
            case ROTATE_CCW -> {
                if (!rotateCCW) {
                    rotateCCW = true;
                    lastRotationHeld = RotationDirection.CCW;
                    buffer.setHeldRotation(getHeldIRS(), ts);
                    buffer.enqueueAction(InputAction.ROTATE_CCW, ts);
                }
            }
            case ROTATE_CW -> {
                if (!rotateCW) {
                    rotateCW = true;
                    lastRotationHeld = RotationDirection.CW;
                    buffer.setHeldRotation(getHeldIRS(), ts);
                    buffer.enqueueAction(InputAction.ROTATE_CW, ts);
                }
            }
            case ROTATE_180 -> {
                if (!rotate180) {
                    rotate180 = true;
                    lastRotationHeld = RotationDirection.FLIP;
                    buffer.setHeldRotation(getHeldIRS(), ts);
                    buffer.enqueueAction(InputAction.ROTATE_180, ts);
                }
            }
            case HOLD -> {
                if (!hold) {
                    hold = true;
                    buffer.bufferHold();
                    buffer.enqueueAction(InputAction.HOLD, ts);
                }
            }
            case HARD_DROP -> {
                if (!hardDrop) {
                    hardDrop = true;
                    buffer.enqueueAction(InputAction.HARD_DROP, ts);
                }
            }
        }
    }

    private void applyUp(InputAction action, InputBuffer buffer) {
        if (action == null) return;
        switch (action) {
            case LEFT -> left = false;
            case RIGHT -> right = false;
            case SOFT_DROP -> softDrop = false;
            case ROTATE_CCW -> {
                rotateCCW = false;
                if (getHeldIRS() == null) buffer.clearRotation();
            }
            case ROTATE_CW -> {
                rotateCW = false;
                if (getHeldIRS() == null) buffer.clearRotation();
            }
            case ROTATE_180 -> {
                rotate180 = false;
                if (getHeldIRS() == null) buffer.clearRotation();
            }
            case HOLD -> {
                hold = false;
                buffer.clearHold();
            }
            case HARD_DROP -> hardDrop = false;
        }
    }

    private RotationDirection getHeldIRS() {
        int heldCount = (rotateCW ? 1 : 0) + (rotateCCW ? 1 : 0) + (rotate180 ? 1 : 0);
        if (heldCount == 0) return null;
        if (heldCount > 1) {
            if (lastRotationHeld == RotationDirection.CW && rotateCW) return RotationDirection.CW;
            if (lastRotationHeld == RotationDirection.CCW && rotateCCW) return RotationDirection.CCW;
            if (lastRotationHeld == RotationDirection.FLIP && rotate180) return RotationDirection.FLIP;
        }
        if (rotate180) return RotationDirection.FLIP;
        if (rotateCW) return RotationDirection.CW;
        if (rotateCCW) return RotationDirection.CCW;
        return null;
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
        return expected.getType() == type
                && expected.getX() == x
                && expected.getY() == y
                && expected.getRotation() == rotation;
    }
    public ReplayData getReplay()   { return replay; }
    public boolean isFinished()     { return cursor >= replay.getEvents().size(); }

    public float getProgressRatio(long simNowNs) {
        if (startSimNs < 0L) return 0f;
        long totalNs = getTotalDurationNs();
        if (totalNs <= 0L) return isFinished() ? 1f : 0f;
        return Math.clamp((float) Math.max(0L, simNowNs - startSimNs) / (float) totalNs, 0f, 1f);
    }
}