package org.example.ascendrix.core;

import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.LineClearSnapshot;

import java.util.Arrays;

public class Board {
    public static final int COLS = 10;
    public static final int ROWS = 25;

    private final TetrominoType[][] grid = new TetrominoType[ROWS][COLS];
    private final boolean[][] garbageMap = new boolean[ROWS][COLS];
    private final boolean[][] boneMap = new boolean[ROWS][COLS];
    private final int[] highestOccupiedRow = new int[COLS];
    private FadeMap fadeMap;
    public void clear() {
        for (int y = 0; y < ROWS; y++) {
            Arrays.fill(grid[y], null);
            Arrays.fill(garbageMap[y], false);
            Arrays.fill(boneMap[y], false);
        }
        if (fadeMap != null) {
            fadeMap.clearTopRows(ROWS);
        }
    }
    public Board() {
        Arrays.fill(highestOccupiedRow, ROWS);
    }
    // record each wipe before erasing
    public record WipedRow(
            long eventId,
            int row,
            TetrominoType[] cells,
            boolean[] garbage,
            boolean[] bone
    ) {}

    private long wipeEventSeq = 0L;
    private final WipedRow[] recentWipedRows = new WipedRow[ROWS];

    private boolean rowHasOccupiedCell(int row) {
        for (int x = 0; x < COLS; x++) {
            if (grid[row][x] != null || garbageMap[row][x]) return true;
        }
        return false;
    }

    public long getWipeEventSeq() {
        return wipeEventSeq;
    }

    public WipedRow getWipedRow(int row) {
        return (row >= 0 && row < ROWS) ? recentWipedRows[row] : null;
    }

    public void setFadeMap(FadeMap fadeMap) {
        this.fadeMap = fadeMap;
    }

    public FadeMap getFadeMap() {
        return fadeMap;
    }

    public boolean isFading() {
        return fadeMap != null && fadeMap.isFadingBoard();
    }

    public void updateFade(long now) {
        if (fadeMap == null) return;

        if (fadeMap.willWipeRow(now)) {
            int row = fadeMap.getFadeRow();
            if (row >= 0 && row < ROWS) {
                if (rowHasOccupiedCell(row)) {
                    wipeEventSeq++;
                    recentWipedRows[row] = new WipedRow(
                            wipeEventSeq,
                            row,
                            grid[row].clone(),
                            garbageMap[row].clone(),
                            boneMap[row].clone()
                    );
                }
                Arrays.fill(garbageMap[row], false);
                Arrays.fill(boneMap[row], false);
            }
        }

        fadeMap.updateBoardFade(now, grid);
    }

    private void recomputeColumnHeights() {
        for (int col = 0; col < COLS; col++) {
            int top = ROWS;
            for (int row = 0; row < ROWS; row++) {
                if (isOccupied(row, col)) {
                    top = row;
                    break;
                }
            }
            highestOccupiedRow[col] = top;
        }
    }

    public boolean canPlace(int[][] shape, int targetX, int targetY) {
        for (int[] p : shape) {
            int x = targetX + p[0];
            int y = targetY + p[1];
            if (x < 0 || x >= COLS || y >= ROWS) return false;
            if (y >= 0 && isOccupied(y, x)) return false;
        }
        return true;
    }

    public void lockBlocks(int[][] shape, int originX, int originY, TetrominoType type, boolean bone) {
        for (int[] p : shape) {
            int x = originX + p[0];
            int y = originY + p[1];
            if (y >= 0 && y < ROWS && x >= 0 && x < COLS) {
                grid[y][x] = type;
                garbageMap[y][x] = false;
                boneMap[y][x] = bone;
                if (y < highestOccupiedRow[x]) {
                    highestOccupiedRow[x] = y;
                }
            }
        }
    }

    public int clearFullLines() {
        int linesCleared = 0;
        int writeY = ROWS - 1;

        for (int readY = ROWS - 1; readY >= 0; readY--) {
            if (isRowFull(readY)) {
                linesCleared++;
            } else {
                System.arraycopy(grid[readY], 0, grid[writeY], 0, COLS);
                System.arraycopy(garbageMap[readY], 0, garbageMap[writeY], 0, COLS);
                System.arraycopy(boneMap[readY], 0, boneMap[writeY], 0, COLS);
                if (fadeMap != null) {
                    fadeMap.copyRow(readY, writeY);
                }
                writeY--;
            }
        }

        for (int y = 0; y <= writeY; y++) {
            Arrays.fill(grid[y], null);
            Arrays.fill(garbageMap[y], false);
            Arrays.fill(boneMap[y], false);
        }

        if (fadeMap != null && linesCleared > 0) {
            fadeMap.clearTopRows(linesCleared);
        }

        if (linesCleared > 0) {
            recomputeColumnHeights();
        }

        return linesCleared;
    }

    public boolean pushUp() {
        for (int col = 0; col < COLS; col++) {
            if (isOccupied(0, col)) {
                return false;
            }
        }

        for (int row = 0; row < ROWS - 1; row++) {
            System.arraycopy(grid[row + 1], 0, grid[row], 0, COLS);
            System.arraycopy(garbageMap[row + 1], 0, garbageMap[row], 0, COLS);
            System.arraycopy(boneMap[row + 1], 0, boneMap[row], 0, COLS);
        }
        if (fadeMap != null) {
            fadeMap.shiftRowsUp();
        }
        Arrays.fill(grid[ROWS - 1], null);
        Arrays.fill(garbageMap[ROWS - 1], false);
        Arrays.fill(boneMap[ROWS - 1], false);
        recomputeColumnHeights();
        return true;
    }

    public void setGarbageCell(int row, int col) {
        grid[row][col] = null;
        garbageMap[row][col] = true;
        boneMap[row][col] = false;
        if (row < highestOccupiedRow[col]) {
            highestOccupiedRow[col] = row;
        }
    }

    public boolean isGarbageCell(int row, int col) {
        return garbageMap[row][col];
    }

    public boolean isBoneCell(int row, int col) {
        return boneMap[row][col];
    }

    public boolean isCellEmpty(int row, int col) {
        return !isOccupied(row, col);
    }

    public boolean isColumnEmpty(int col) {
        return highestOccupiedRow[col] == ROWS;
    }

    public boolean isEmpty() {
        for (int col = 0; col < COLS; col++) {
            if (highestOccupiedRow[col] != ROWS) return false;
        }
        return true;
    }

    public TetrominoType getCell(int row, int col) {
        return grid[row][col];
    }

    public TetrominoType[][] getRawGrid() {
        return grid;
    }

    private boolean isOccupied(int row, int col) {
        return grid[row][col] != null || garbageMap[row][col];
    }

    private boolean isRowFull(int row) {
        for (int x = 0; x < COLS; x++) {
            if (!isOccupied(row, x)) return false;
        }
        return true;
    }

    public LineClearSnapshot captureLineClearSnapshot(long eventId,
                                                      long nowNs,
                                                      long clearAnimNs,
                                                      boolean decolorActive) {
        boolean[] clearedRows = new boolean[ROWS];
        int clearedCount = 0;

        for (int y = 0; y < ROWS; y++) {
            if (isRowFull(y)) {
                clearedRows[y] = true;
                clearedCount++;
            }
        }
        if (clearedCount == 0) {
            return null;
        }

        TetrominoType[][] gridCopy = new TetrominoType[ROWS][COLS];
        boolean[][] garbageCopy = new boolean[ROWS][COLS];
        boolean[][] boneCopy = new boolean[ROWS][COLS];

        for (int y = 0; y < ROWS; y++) {
            System.arraycopy(grid[y], 0, gridCopy[y], 0, COLS);
            System.arraycopy(garbageMap[y], 0, garbageCopy[y], 0, COLS);
            System.arraycopy(boneMap[y], 0, boneCopy[y], 0, COLS);
        }

        return new LineClearSnapshot(
                eventId,
                nowNs,
                clearAnimNs,
                decolorActive,
                clearedCount,
                clearedRows,
                gridCopy,
                garbageCopy,
                boneCopy
        );
    }
}