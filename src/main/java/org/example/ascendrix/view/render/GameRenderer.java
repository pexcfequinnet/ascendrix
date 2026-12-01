package org.example.ascendrix.view.render;

import org.example.ascendrix.model.board.Board;
import org.example.ascendrix.model.board.FadeMap;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.piece.ActivePiece;
import org.example.ascendrix.model.piece.TetrominoType;
import org.example.ascendrix.model.state.GamePhase;
import org.example.ascendrix.model.state.GameSession;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;
import org.example.ascendrix.view.scene.GameScreen;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class GameRenderer implements GameScreen.BoardRenderer {

    // Virtual 1280x720 layout:
    // Left Panel: 480 | Playfield: 10 * 32 = 320 | Right Panel: 480  => 1280
    // Top Margin: 40  | Playfield: 20 * 32 = 640 | Bottom Margin: 40 => 720
    public static final float TILE         = 32f;
    public static final int   VISIBLE_ROWS = 20;
    public static final int   HIDDEN_ROWS  = Board.ROWS - VISIBLE_ROWS;

    public static final float OFFSET_X     = 480f;
    public static final float RIGHT_X      = OFFSET_X + Board.COLS * TILE; // 800f
    public static final float TOP_PANEL    = 40f;
    public static final float BOARD_W      = Board.COLS * TILE;            // 320f
    public static final float BOARD_H      = VISIBLE_ROWS * TILE;          // 640f

    private static final int BONE_COLOR    = 0x9333EAFF;
    private static final int GARBAGE_COLOR = 0x64748BFF;
    private static final int GRID_STROKE   = 0x1E293BFF;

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

    private final HUDRenderDispatcher hudRenderer = new HUDRenderDispatcher();

    /* ========================== MAIN FRAME RENDER ========================== */

    @Override
    public void render(Sdl3UiRenderer ui, GameSession session, long now) {
        if (session == null) return;

        Board board = session.getBoard();
        ModeRuleset ruleset = session.getRuleset();
        boolean decolor = ruleset != null && ruleset.isDecolorActive();

        BoardRenderContext ctx = buildBoardContext(board, ruleset);
        renderBoard(ui, board, ctx);

        ActivePiece current = session.getCurrentPiece();
        if (!session.isSpawning() && !session.isWaitingForClearAnim() && current != null) {
            renderGhostPiece(ui, current, session.getGhostY(), decolor);
            renderCurrentPiece(ui, current, decolor);
        }

        if (session.isPerfectClearVisible(now)) {
            renderPerfectClear(ui);
        }

        if (session.getPhase() == GamePhase.GAME_OVER) {
            renderGameOver(ui);
        } else if (session.getPhase() == GamePhase.CLEARED) {
            renderGameComplete(ui);
        }

        renderNext(ui, session.getQueue().getPreview(), decolor);
        renderHold(ui, session.getHoldPiece(), decolor);
        renderHUD(ui, ruleset, session.getTimer(), now);
        renderCountdown(ui, session.getPhase(), session.getCountdown());
    }

    private BoardRenderContext buildBoardContext(Board board, ModeRuleset ruleset) {
        FadeMap fadeMap = (ruleset != null) ? ruleset.getFadeMap() : null;
        BoardRenderContext.CellAlphaProvider alphaProvider =
                (fadeMap != null) ? fadeMap::getAlpha : null;
        boolean invisible = (ruleset != null) && ruleset.isInvisible();
        return new BoardRenderContext(board.getRawGrid(), alphaProvider, invisible);
    }

    private int getPieceColor(TetrominoType type) {
        return PIECE_COLORS.getOrDefault(type, 0xFFFFFFFF);
    }

    /* ========================== BOARD & PIECES ========================== */

    public void renderBoard(Sdl3UiRenderer ui, Board board, BoardRenderContext ctx) {
        // Playfield background
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x090C12FF);

        boolean hidden = (ctx != null && ctx.invisible);
        boolean hasFadeMap = (board.getFadeMap() != null);

        for (int y = HIDDEN_ROWS; y < Board.ROWS; y++) {
            float screenY = TOP_PANEL + (y - HIDDEN_ROWS) * TILE;

            for (int x = 0; x < Board.COLS; x++) {
                float screenX = OFFSET_X + x * TILE;

                if (board.isGarbageCell(y, x)) {
                    drawBlock(ui, screenX, screenY, TILE, GARBAGE_COLOR, 1.0f);
                } else if ((!hidden || hasFadeMap) && board.getCell(y, x) != null) {
                    float alpha = (ctx != null) ? (float) ctx.getAlpha(x, y) : 1.0f;
                    if (alpha > 0.01f) {
                        int fill = board.isBoneCell(y, x)
                                ? BONE_COLOR
                                : getPieceColor(board.getCell(y, x));
                        drawBlock(ui, screenX, screenY, TILE, fill, alpha);
                    }
                }

                ui.strokeRect(screenX, screenY, TILE, TILE, 1.0f, GRID_STROKE);
            }
        }

        // Crisp outer playfield frame
        ui.strokeRect(OFFSET_X - 2f, TOP_PANEL - 2f, BOARD_W + 4f, BOARD_H + 4f, 2.0f, 0x334155FF);
    }

    public void renderCurrentPiece(Sdl3UiRenderer ui, ActivePiece current, boolean decolor) {
        if (current == null) return;
        int fill = decolor ? BONE_COLOR : getPieceColor(current.getType());

        for (int[] p : current.getBlocks()) {
            int row = current.getY() + p[1] - HIDDEN_ROWS;
            if (row < 0) continue;
            float x = OFFSET_X + (current.getX() + p[0]) * TILE;
            float y = TOP_PANEL + row * TILE;
            drawBlock(ui, x, y, TILE, fill, 1.0f);
        }
    }

    public void renderGhostPiece(Sdl3UiRenderer ui, ActivePiece current, int ghostY, boolean decolor) {
        if (current == null) return;
        int baseColor = decolor ? BONE_COLOR : getPieceColor(current.getType());
        int fill = withAlpha(baseColor, 0.24f);
        int border = withAlpha(baseColor, 0.65f);

        for (int[] p : current.getBlocks()) {
            int row = ghostY + p[1] - HIDDEN_ROWS;
            if (row < 0) continue;
            float x = OFFSET_X + (current.getX() + p[0]) * TILE;
            float y = TOP_PANEL + row * TILE;
            ui.fillRect(x + 1f, y + 1f, TILE - 2f, TILE - 2f, fill);
            ui.strokeRect(x + 1f, y + 1f, TILE - 2f, TILE - 2f, 1.5f, border);
        }
    }

    private static void drawBlock(Sdl3UiRenderer ui, float x, float y, float size, int rgba, float alpha) {
        int fill = withAlpha(rgba, alpha);
        int highlight = withAlpha(0xFFFFFF40, alpha);
        int shadow = withAlpha(0x00000048, alpha);

        ui.fillRect(x, y, size, size, fill);
        // Subtle top/left inner highlight + bottom/right bevel
        ui.fillRect(x + 1f, y + 1f, size - 2f, 3f, highlight);
        ui.fillRect(x + 1f, y + size - 4f, size - 2f, 3f, shadow);
    }

    /* ========================== SIDE PANELS & HUD ========================== */

    public void renderNext(Sdl3UiRenderer ui, List<TetrominoType> preview, boolean decolor) {
        float panelX = RIGHT_X + 36f;
        float panelY = TOP_PANEL;
        float panelW = 148f;
        float slotH = 88f;
        float headerH = 34f;
        float totalH = headerH + preview.size() * slotH + 12f;

        ui.fillRect(panelX, panelY, panelW, totalH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, panelY, panelW, totalH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText("NEXT", panelX + panelW * 0.5f, panelY + 9f, 18f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        float miniTile = 22f;
        for (int i = 0; i < preview.size(); i++) {
            TetrominoType type = preview.get(i);
            int color = decolor ? BONE_COLOR : getPieceColor(type);
            float slotTop = panelY + headerH + i * slotH;

            drawCenteredMiniPiece(ui, type, color, panelX + panelW * 0.5f, slotTop + slotH * 0.5f, miniTile);
        }
    }

    public void renderHold(Sdl3UiRenderer ui, TetrominoType hold, boolean decolor) {
        float panelW = 148f;
        float panelH = 124f;
        float panelX = BaseHUDRenderer.LEFT_CENTER_X - panelW * 0.5f;
        float panelY = TOP_PANEL;

        ui.fillRect(panelX, panelY, panelW, panelH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, panelY, panelW, panelH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText("HOLD", BaseHUDRenderer.LEFT_CENTER_X, panelY + 9f, 18f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        if (hold == null) return;

        int color = decolor ? BONE_COLOR : getPieceColor(hold);
        drawCenteredMiniPiece(ui, hold, color, BaseHUDRenderer.LEFT_CENTER_X, panelY + 76f, 22f);
    }

    private void drawCenteredMiniPiece(Sdl3UiRenderer ui,
                                       TetrominoType type,
                                       int rgba,
                                       float centerX,
                                       float centerY,
                                       float miniTile) {
        int[][] shape = type.blocks;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int[] p : shape) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }

        float pieceW = (maxX - minX + 1) * miniTile;
        float pieceH = (maxY - minY + 1) * miniTile;
        float originX = centerX - pieceW * 0.5f;
        float originY = centerY - pieceH * 0.5f;

        for (int[] p : shape) {
            float x = originX + (p[0] - minX) * miniTile;
            float y = originY + (p[1] - minY) * miniTile;
            drawBlock(ui, x, y, miniTile, rgba, 1.0f);
            ui.strokeRect(x, y, miniTile, miniTile, 1.0f, 0x090C1280);
        }
    }

    public void renderHUD(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        if (ruleset != null) {
            hudRenderer.render(ui, ruleset, timer, now);
        }
    }

    /* ========================== OVERLAYS ========================== */

    public void renderCountdown(Sdl3UiRenderer ui, GamePhase phase, int countdown) {
        if (phase != GamePhase.COUNTDOWN) return;

        String text;
        int textColor;

        if (countdown > 1) {
            text = String.valueOf(countdown);
            textColor = 0xFFFFFFFF;
        } else if (countdown == 1) {
            text = "READY";
            textColor = Sdl3UiRenderer.ACCENT_GOLD;
        } else {
            text = "GO!";
            textColor = Sdl3UiRenderer.ACCENT_GREEN;
        }

        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f - 28f;

        ui.drawText(text, centerX + 3f, centerY + 3f, 54f, 0x000000B0, Align.CENTER);
        ui.drawText(text, centerX, centerY, 54f, textColor, Align.CENTER);
    }

    public void renderGameOver(Sdl3UiRenderer ui) {
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x000000C4);

        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("GAME OVER", centerX + 2f, centerY - 38f, 38f, 0x450A0AFF, Align.CENTER);
        ui.drawText("GAME OVER", centerX, centerY - 40f, 38f, 0xEF4444FF, Align.CENTER);
        ui.drawText("PRESS ENTER", centerX, centerY + 18f, 17f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
        ui.drawText("TO CONTINUE", centerX, centerY + 42f, 17f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
    }

    public void renderGameComplete(Sdl3UiRenderer ui) {
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x000000A8);

        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("GAME CLEARED", centerX + 2f, centerY - 38f, 34f, 0x78350FFF, Align.CENTER);
        ui.drawText("GAME CLEARED", centerX, centerY - 40f, 34f, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
        ui.drawText("EXCELLENT!", centerX, centerY + 16f, 20f, Sdl3UiRenderer.ACCENT_CYAN, Align.CENTER);
        ui.drawText("PRESS ENTER", centerX, centerY + 50f, 15f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
    }

    public void renderPerfectClear(Sdl3UiRenderer ui) {
        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("ALL CLEAR!", centerX + 3f, centerY - 25f, 40f, 0x000000C0, Align.CENTER);
        ui.drawText("ALL CLEAR!", centerX, centerY - 28f, 40f, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);

        ui.drawText("- PERFECT -", centerX + 2f, centerY + 24f, 22f, 0x000000C0, Align.CENTER);
        ui.drawText("- PERFECT -", centerX, centerY + 22f, 22f, 0xFFFFFFFF, Align.CENTER);
    }

    private static int withAlpha(int rgba, float alphaFactor) {
        float clamped = Math.max(0f, Math.min(1f, alphaFactor));
        int baseAlpha = rgba & 0xFF;
        int scaledAlpha = Math.round(baseAlpha * clamped);
        return (rgba & 0xFFFFFF00) | (scaledAlpha & 0xFF);
    }
}