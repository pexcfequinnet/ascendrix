package org.example.ascendrix.core.state;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.piece.TetrominoType;

public final class LineClearSnapshot {

    private final long eventId;
    private final long startNs;
    private final long clearAnimNs;
    private final boolean decolorActive;
    private final int clearedCount;
    private final boolean[] clearedRows;
    private final TetrominoType[][] preGrid;
    private final boolean[][] preGarbage;
    private final boolean[][] preBone;

    public LineClearSnapshot(long eventId,
                             long startNs,
                             long clearAnimNs,
                             boolean decolorActive,
                             int clearedCount,
                             boolean[] clearedRows,
                             TetrominoType[][] preGrid,
                             boolean[][] preGarbage,
                             boolean[][] preBone) {
        this.eventId = eventId;
        this.startNs = startNs;
        this.clearAnimNs = clearAnimNs;
        this.decolorActive = decolorActive;
        this.clearedCount = clearedCount;
        this.clearedRows = clearedRows;
        this.preGrid = preGrid;
        this.preGarbage = preGarbage;
        this.preBone = preBone;
    }

    public long getEventId()         { return eventId; }
    public long getStartNs()         { return startNs; }
    public long getClearAnimNs()     { return clearAnimNs; }
    public boolean isDecolorActive() { return decolorActive; }
    public int getClearedCount()     { return clearedCount; }

    public boolean isRowCleared(int row) {
        return row >= 0 && row < Board.ROWS && clearedRows[row];
    }

    public TetrominoType getPreCell(int row, int col) {
        return preGrid[row][col];
    }

    public boolean isPreGarbage(int row, int col) {
        return preGarbage[row][col];
    }

    public boolean isPreBone(int row, int col) {
        return preBone[row][col];
    }

    /**
     * Colored blocks animate; monochrome (bone) blocks do not.
     * Garbage cells animate only while not in a decolor/monochrome phase.
     */
    public boolean shouldAnimateCell(int row, int col) {
        if (!isRowCleared(row)) return false;
        if (preBone[row][col]) return false;
        if (preGarbage[row][col]) return !decolorActive;
        return preGrid[row][col] != null;
    }
}