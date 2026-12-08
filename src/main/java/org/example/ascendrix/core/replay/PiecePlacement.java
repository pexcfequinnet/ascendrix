package org.example.ascendrix.core.replay;

import org.example.ascendrix.core.piece.TetrominoType;

import java.util.Objects;

public final class PiecePlacement {
    private final int pieceIndex;
    private final long offsetMs;
    private final TetrominoType type;
    private final int x;
    private final int y;
    private final int rotation;
    private final int[][] cells; // 4 [col, row] board coordinates
    private final int linesCleared;

    public PiecePlacement(int pieceIndex,
                          long offsetMs,
                          TetrominoType type,
                          int x,
                          int y,
                          int rotation,
                          int[][] cells,
                          int linesCleared) {
        this.pieceIndex = pieceIndex;
        this.offsetMs = Math.max(0L, offsetMs);
        this.type = Objects.requireNonNull(type, "type");
        this.x = x;
        this.y = y;
        this.rotation = rotation;
        this.cells = copyCells(cells);
        this.linesCleared = linesCleared;
    }

    public static PiecePlacement fromLocalBlocks(int pieceIndex,
                                                 long offsetMs,
                                                 TetrominoType type,
                                                 int anchorX,
                                                 int anchorY,
                                                 int rotation,
                                                 int[][] localBlocks,
                                                 int linesCleared) {
        int[][] boardCells = new int[localBlocks.length][2];
        for (int i = 0; i < localBlocks.length; i++) {
            boardCells[i][0] = anchorX + localBlocks[i][0];
            boardCells[i][1] = anchorY + localBlocks[i][1];
        }
        return new PiecePlacement(pieceIndex, offsetMs, type, anchorX, anchorY, rotation, boardCells, linesCleared);
    }

    private static int[][] copyCells(int[][] src) {
        if (src == null) return new int[0][2];
        int[][] copy = new int[src.length][2];
        for (int i = 0; i < src.length; i++) {
            copy[i][0] = src[i][0];
            copy[i][1] = src[i][1];
        }
        return copy;
    }

    public int getPieceIndex()      { return pieceIndex; }
    public long getOffsetMs()       { return offsetMs; }
    public TetrominoType getType()  { return type; }
    public int getX()               { return x; }
    public int getY()               { return y; }
    public int getRotation()        { return rotation; }
    public int[][] getCells()       { return copyCells(cells); }
    public int getLinesCleared()    { return linesCleared; }
}