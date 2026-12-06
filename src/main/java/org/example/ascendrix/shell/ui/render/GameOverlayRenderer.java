package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.GamePhase;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.List;

import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.BOARD_H;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.BOARD_W;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.BONE_COLOR;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.OFFSET_X;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.RIGHT_X;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.TOP_PANEL;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.drawBlock;
import static org.example.ascendrix.shell.ui.render.PlayfieldRenderer.getPieceColor;

public class GameOverlayRenderer {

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

    public void renderBanner(Sdl3UiRenderer ui, GamePhase phase, int countdown) {
        if (phase == null) return;
        switch (phase) {
            case COUNTDOWN -> renderCountdown(ui, countdown);
            case GAME_OVER -> renderGameOver(ui);
            case CLEARED   -> renderGameComplete(ui);
            default        -> {}
        }
    }

    public void renderPerfectClear(Sdl3UiRenderer ui) {
        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("ALL CLEAR!", centerX + 3f, centerY - 25f, 40f, 0x000000C0, Align.CENTER);
        ui.drawText("ALL CLEAR!", centerX, centerY - 28f, 40f, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);

        ui.drawText("- PERFECT -", centerX + 2f, centerY + 24f, 22f, 0x000000C0, Align.CENTER);
        ui.drawText("- PERFECT -", centerX, centerY + 22f, 22f, 0xFFFFFFFF, Align.CENTER);
    }

    private void renderCountdown(Sdl3UiRenderer ui, int countdown) {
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

    private void renderGameOver(Sdl3UiRenderer ui) {
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x000000C4);

        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("GAME OVER", centerX + 2f, centerY - 38f, 38f, 0x450A0AFF, Align.CENTER);
        ui.drawText("GAME OVER", centerX, centerY - 40f, 38f, 0xEF4444FF, Align.CENTER);
        ui.drawText("PRESS ENTER", centerX, centerY + 18f, 17f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
        ui.drawText("TO CONTINUE", centerX, centerY + 42f, 17f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
    }

    private void renderGameComplete(Sdl3UiRenderer ui) {
        ui.fillRect(OFFSET_X, TOP_PANEL, BOARD_W, BOARD_H, 0x000000A8);

        float centerX = OFFSET_X + BOARD_W * 0.5f;
        float centerY = TOP_PANEL + BOARD_H * 0.5f;

        ui.drawText("GAME CLEARED", centerX + 2f, centerY - 38f, 34f, 0x78350FFF, Align.CENTER);
        ui.drawText("GAME CLEARED", centerX, centerY - 40f, 34f, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
        ui.drawText("EXCELLENT!", centerX, centerY + 16f, 20f, Sdl3UiRenderer.ACCENT_CYAN, Align.CENTER);
        ui.drawText("PRESS ENTER", centerX, centerY + 50f, 15f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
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
}