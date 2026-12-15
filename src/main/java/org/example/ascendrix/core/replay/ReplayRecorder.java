package org.example.ascendrix.core.replay;

import org.example.ascendrix.shell.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.piece.TetrominoType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class ReplayRecorder {
    private final GameMode mode;
    private final long rngSeed;
    private final HandlingConfig handling;
    private final List<ReplayEvent> events = new ArrayList<>();
    private final List<PiecePlacement> placements = new ArrayList<>();
    private final Set<InputAction> pressedActions = EnumSet.noneOf(InputAction.class);

    private long startSimNs = -1L;

    public ReplayRecorder(GameMode mode, long rngSeed, HandlingConfig handling) {
        this.mode = Objects.requireNonNull(mode, "mode");
        this.rngSeed = rngSeed;
        this.handling = (handling != null) ? handling.copy() : HandlingConfig.defaultConfig();
    }

    public void begin(long startSimNs) {
        this.startSimNs = startSimNs;
        this.events.clear();
        this.placements.clear();
        this.pressedActions.clear();
    }

    public void recordActionDown(long simNowNs, InputAction action) {
        if (startSimNs < 0L || action == null) return;
        if (pressedActions.add(action)) {
            events.add(ReplayEvent.down(simNowNs - startSimNs, action));
        }
    }

    public void recordActionUp(long simNowNs, InputAction action) {
        if (startSimNs < 0L || action == null) return;
        if (pressedActions.remove(action)) {
            events.add(ReplayEvent.up(simNowNs - startSimNs, action));
        }
    }

    public void releaseAll(long simNowNs) {
        if (startSimNs < 0L || pressedActions.isEmpty()) return;
        for (InputAction action : List.copyOf(pressedActions)) {
            events.add(ReplayEvent.up(simNowNs - startSimNs, action));
        }
        pressedActions.clear();
    }

    public void recordPieceLock(int pieceIndex,
                                long simNowNs,
                                TetrominoType type,
                                int x,
                                int y,
                                int rotation,
                                int[][] localBlocks,
                                int linesCleared) {
        if (startSimNs < 0L || type == null) return;
        long offsetMs = Math.max(0L, (simNowNs - startSimNs) / 1_000_000L);
        placements.add(PiecePlacement.fromLocalBlocks(
                pieceIndex, offsetMs, type, x, y, rotation, localBlocks, linesCleared
        ));
    }

    public ReplayData buildReplay(String playerName,
                                  long recordedAtEpochMs,
                                  String finalResultText,
                                  long durationMs) {
        String id = "rep_" + recordedAtEpochMs + "_" + UUID.randomUUID().toString().substring(0, 6);
        return new ReplayData(
                id, playerName, recordedAtEpochMs, mode,
                rngSeed, handling, finalResultText, durationMs, events, placements
        );
    }
}