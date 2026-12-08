// ReplayMetadata.java
package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.ScoreRecord;

import java.util.Objects;

public final class ReplayMetadata {
    private final String replayId;
    private final String playerName;
    private final long recordedAtEpochMs;
    private final GameMode mode;
    private final boolean cleared;
    private final ScoreRecord record;

    public ReplayMetadata(String replayId,
                          String playerName,
                          long recordedAtEpochMs,
                          GameMode mode,
                          boolean cleared,
                          ScoreRecord record) {
        this.replayId = Objects.requireNonNull(replayId, "replayId");
        this.playerName = (playerName == null || playerName.isBlank()) ? "PLAYER" : playerName;
        this.recordedAtEpochMs = recordedAtEpochMs;
        this.mode = Objects.requireNonNull(mode, "mode");
        this.cleared = cleared;
        this.record = Objects.requireNonNull(record, "record");
    }

    public String getReplayId()        { return replayId; }
    public String getPlayerName()      { return playerName; }
    public long getRecordedAtEpochMs() { return recordedAtEpochMs; }
    public GameMode getMode()          { return mode; }
    public boolean isCleared()         { return cleared; }
    public ScoreRecord getRecord()     { return record; }
    public long getDurationMs()        { return record.elapsedMs(); }
}