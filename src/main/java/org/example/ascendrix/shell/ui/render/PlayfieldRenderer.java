package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.piece.ActivePiece;
import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.LineClearSnapshot;

import java.util.EnumMap;
import java.util.Map;

public class PlayfieldRenderer {

    public static final float TILE         = 32f;
    public static final int   VISIBLE_ROWS = 20;
    public static final int   HIDDEN_ROWS  = Board.ROWS - VISIBLE_ROWS;

    public static final float OFFSET_X     = 480f;
    public static final float RIGHT_X      = OFFSET_X + Board.COLS * TILE; // 800f
    public static final float TOP_PANEL    = 40f;
    public static final float BOARD_W      = Board.COLS * TILE;            // 320f
    public static final float BOARD_H      = VISIBLE_ROWS * TILE;          // 640f

    static final int BONE_COLOR    = 0xFC0075FF;
    static final int GARBAGE_COLOR = 0x64748BFF;
    static final int GRID_STROKE   = 0x1E293BFF;

    private static final Map<TetrominoType, Integer> PIECE_COLORS = new EnumMap<>(TetrominoType.class);

    static {
        PIECE_COLORS.put(TetrominoType.I, 0x06B6D4FF); // Cyan
        PIECE_COLORS.put(TetrominoType.J, 0x2563EBFF); // Royal Blue
        PIECE_COLORS.put(TetrominoType.L, 0xF97316FF); // Orange
        PIECE_COLORS.put(TetrominoType.O, 0xEAB308FF); // Gold
        PIECE_COLORS.put(TetrominoType.S, 0x22C55EFF); // Lime Green
        PIECE_COLORS.put(TetrominoType.T, 0xA855F7FF); // Orchid Purple
        PIECE_COLORS.put(TetrominoType.Z, 0xEF4444FF); // Crimson Red
    }

    public static int getPieceColor(TetrominoType type) {
        return PIECE_COLORS.getOrDefault(type, 0xFFFFFFFF);
    }

    public void renderBoard(Sdl3UiRenderer ui,
                            Board board,
                            BoardRenderContext ctx,
                            LineClearSnapshot activeClearSnap,
                            LineClearAnimator clearAnimator,
                            long nowNs) {
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x090C12FF);

        boolean hidden = (ctx != null && ctx.invisible());
        boolean hasFadeMap = (board.getFadeMap() != null);
        boolean holdPreClearRows = (activeClearSnap != null && activeClearSnap.getClearAnimNs() > 0L);

        for (int y = HIDDEN_ROWS; y < Board.ROWS; y++) {
            float screenY = TOP_PANEL + (y - HIDDEN_ROWS) * TILE;
            boolean rowClearing = holdPreClearRows && activeClearSnap.isRowCleared(y);

            for (int x = 0; x < Board.COLS; x++) {
                float screenX = OFFSET_X + x * TILE;

                if (!rowClearing) {
                    boolean isGarbage = holdPreClearRows
                            ? activeClearSnap.isPreGarbage(y, x)
                            : board.isGarbageCell(y, x);
                    TetrominoType cell = holdPreClearRows
                            ? activeClearSnap.getPreCell(y, x)
                            : board.getCell(y, x);
                    boolean isBone = holdPreClearRows
                            ? activeClearSnap.isPreBone(y, x)
                            : board.isBoneCell(y, x);

                    boolean occupied = isGarbage || cell != null;
                    if (occupied && (!hidden || hasFadeMap)) {
                        float alpha = (ctx != null) ? (float) ctx.getAlpha(x, y) : 1.0f;
                        if (alpha > 0.01f) {
                            int fill = isGarbage
                                    ? GARBAGE_COLOR
                                    : (isBone ? BONE_COLOR : getPieceColor(cell));
                            drawBlock(ui, screenX, screenY, TILE, fill, alpha);
                        }
                    }
                }

                ui.strokeRect(screenX, screenY, TILE, TILE, 1.0f, GRID_STROKE);
            }
        }
    // Draw colored line-clear flash/shrink in cleared rows (monochrome cells are skipped)
        if (holdPreClearRows && clearAnimator != null && !hidden) {
            clearAnimator.renderActiveClearRows(ui, activeClearSnap, nowNs);
        }

        // Draw colored flash/shrink on rows erased by a board wipe (monochrome cells are skipped)
        if (clearAnimator != null && !hidden) {
            clearAnimator.renderActiveWipeRows(ui);
        }

        // Crisp outer playfield frame
        ui.strokeRect(OFFSET_X - 2f, TOP_PANEL - 2f, BOARD_W + 4f, BOARD_H + 4f, 2.0f, 0x334155FF);

        // Draw colored block shatter shards above the board & frame
        if (clearAnimator != null) {
            clearAnimator.renderShards(ui);
        }

        // Crisp outer playfield frame
        ui.strokeRect(OFFSET_X - 2f, TOP_PANEL - 2f, BOARD_W + 4f, BOARD_H + 4f, 2.0f, 0x334155FF);

        // Draw colored block shatter shards above the board & frame
        if (clearAnimator != null) {
            clearAnimator.renderShards(ui);
        }
    }

    public void renderCurrentPiece(Sdl3UiRenderer ui, ActivePiece piece, boolean decolor) {
        if (piece == null) return;
        int fill = decolor ? BONE_COLOR : getPieceColor(piece.getType());

        for (int[] p : piece.getBlocks()) {
            int row = piece.getY() + p[1] - HIDDEN_ROWS;
            if (row < 0) continue;
            float x = OFFSET_X + (piece.getX() + p[0]) * TILE;
            float y = TOP_PANEL + row * TILE;
            drawBlock(ui, x, y, TILE, fill, 1.0f);
        }
    }

    public void renderGhostPiece(Sdl3UiRenderer ui, ActivePiece piece, int ghostY, boolean decolor) {
        if (piece == null) return;
        int baseColor = decolor ? BONE_COLOR : getPieceColor(piece.getType());
        int fill = withAlpha(baseColor, 0.24f);
        int border = withAlpha(baseColor, 0.65f);

        for (int[] p : piece.getBlocks()) {
            int row = ghostY + p[1] - HIDDEN_ROWS;
            if (row < 0) continue;
            float x = OFFSET_X + (piece.getX() + p[0]) * TILE;
            float y = TOP_PANEL + row * TILE;
            ui.fillRect(x + 1f, y + 1f, TILE - 2f, TILE - 2f, fill);
            ui.strokeRect(x + 1f, y + 1f, TILE - 2f, TILE - 2f, 1.5f, border);
        }
    }


    static void drawBlock(Sdl3UiRenderer ui, float x, float y, float size, int rgba, float alpha) {
        int fill = withAlpha(rgba, alpha);
        int highlight = withAlpha(0xFFFFFF40, alpha);
        int shadow = withAlpha(0x00000048, alpha);

        ui.fillRect(x, y, size, size, fill);
        ui.fillRect(x + 1f, y + 1f, size - 2f, 3f, highlight);
        ui.fillRect(x + 1f, y + size - 4f, size - 2f, 3f, shadow);
    }

    static int withAlpha(int rgba, float alphaFactor) {
        float clamped = Math.clamp(alphaFactor, 0f, 1f);
        int baseAlpha = rgba & 0xFF;
        int scaledAlpha = Math.round(baseAlpha * clamped);
        return (rgba & 0xFFFFFF00) | (scaledAlpha & 0xFF);
    }
}