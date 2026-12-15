package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.ScoreRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class ReplayData {
    private final String replayId;
    private final String playerName;
    private final long recordedAtEpochMs;
    private final GameMode mode;
    private final long rngSeed;
    private final HandlingConfig handling;
    private final boolean cleared;
    private final ScoreRecord record;
    private final List<ReplayEvent> events;
    private final List<PiecePlacement> placements;

    /** Legacy/intermediate constructor used by ReplayRecorder before GameEndOverlay stamps the final outcome. */
    public ReplayData(String replayId,
                      String playerName,
                      long recordedAtEpochMs,
                      GameMode mode,
                      long rngSeed,
                      HandlingConfig handling,
                      String finalResultText,
                      long durationMs,
                      List<ReplayEvent> events,
                      List<PiecePlacement> placements) {
        this(
                replayId,
                playerName,
                recordedAtEpochMs,
                mode,
                rngSeed,
                handling,
                false,
                new ScoreRecord(0L, durationMs, 0.0, finalResultText),
                events,
                placements
        );
    }

    public ReplayData(String replayId,
                      String playerName,
                      long recordedAtEpochMs,
                      GameMode mode,
                      long rngSeed,
                      HandlingConfig handling,
                      boolean cleared,
                      ScoreRecord record,
                      List<ReplayEvent> events,
                      List<PiecePlacement> placements) {
        this.replayId = Objects.requireNonNull(replayId, "replayId");
        this.playerName = (playerName == null || playerName.isBlank()) ? "PLAYER" : playerName;
        this.recordedAtEpochMs = recordedAtEpochMs;
        this.mode = Objects.requireNonNull(mode, "mode");
        this.rngSeed = rngSeed;
        this.handling = (handling != null) ? handling.copy() : HandlingConfig.defaultConfig();
        this.cleared = cleared;
        this.record = Objects.requireNonNull(record, "record");
        this.events = (events != null)
                ? Collections.unmodifiableList(new ArrayList<>(events))
                : Collections.emptyList();
        this.placements = (placements != null)
                ? Collections.unmodifiableList(new ArrayList<>(placements))
                : Collections.emptyList();
    }

    public ReplayData withOutcome(boolean cleared, ScoreRecord record) {
        return new ReplayData(
                replayId, playerName, recordedAtEpochMs, mode,
                rngSeed, handling, cleared, record, events, placements
        );
    }

    public ReplayMetadata toMetadata() {
        return new ReplayMetadata(
                replayId,
                playerName,
                recordedAtEpochMs,
                mode,
                cleared,
                record
        );
    }

    public String getReplayId()                 { return replayId; }
    public String getPlayerName()               { return playerName; }
    public long getRecordedAtEpochMs()          { return recordedAtEpochMs; }
    public GameMode getMode()                   { return mode; }
    public long getRngSeed()                    { return rngSeed; }
    public HandlingConfig getHandling()         { return handling.copy(); }
    public boolean isCleared()                  { return cleared; }
    public ScoreRecord getRecord()              { return record; }
    public long getDurationMs()                 { return record.elapsedMs(); }
    public List<ReplayEvent> getEvents()        { return events; }
    public List<PiecePlacement> getPlacements() { return placements; }
}