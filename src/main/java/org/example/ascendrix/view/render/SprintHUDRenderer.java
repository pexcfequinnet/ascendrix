package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.mode.SprintRuleset;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class SprintHUDRenderer extends BaseHUDRenderer {

    private static final int SPRINT_GREEN = 0x4ADE80FF;
    private static final int PPS_CYAN     = 0x06B6D4FF;

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Shared Upper-Left Callouts (Clear Notification & B2B Streak)
        renderClearNotification(ui, hud, now);
        renderB2BStreak(ui, hud);

        // 2. Bottom-Left Panel: Lines + Progress Bar anchored to BOARD_BOTTOM & LEFT_PANEL_LEFT
        int cleared = hud.getLevel();
        int target = Math.max(1, hud.getNextLevel());
        float progress = Math.max(0f, Math.min(1f, (float) cleared / target));

        float cardW = SIDE_PANEL_W;
        float leftCardH = 148f;
        float leftCardX = LEFT_PANEL_LEFT;
        float leftCardY = BOARD_BOTTOM - leftCardH;

        ui.fillRect(leftCardX, leftCardY, cardW, leftCardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(leftCardX, leftCardY, cardW, leftCardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(leftCardX, leftCardY, cardW, 4f, SPRINT_GREEN);

        ui.drawText("SPRINT", LEFT_CENTER_X, leftCardY + 14f, 18f, SPRINT_GREEN, Align.CENTER);

        float pad = 14f;
        float labelX = leftCardX + pad;
        float valueX = leftCardX + cardW - pad;
        float linesY = leftCardY + 54f;

        ui.drawText("LINES", labelX, linesY, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(cleared + " / " + target, valueX, linesY - 2f, 17f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        float barW = cardW - pad * 2f;
        float barH = 10f;
        float barY = linesY + 34f;
        ui.fillRect(labelX, barY, barW, barH, 0x1E293BFF);
        if (progress > 0f) {
            ui.fillRect(labelX, barY, barW * progress, barH, SPRINT_GREEN);
        }

        // 3. Bottom-Right Panel: Elapsed Clock + PPS anchored to BOARD_BOTTOM & RIGHT_PANEL_LEFT
        long elapsedMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        int piecesPlaced = (ruleset instanceof SprintRuleset sprint) ? sprint.getPiecesPlaced() : 0;
        double pps = (elapsedMs > 0L) ? (piecesPlaced * 1000.0) / elapsedMs : 0.0;

        float rightCardH = 156f;
        float rightCardX = RIGHT_PANEL_LEFT;
        float rightCardY = BOARD_BOTTOM - rightCardH;

        ui.fillRect(rightCardX, rightCardY, cardW, rightCardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(rightCardX, rightCardY, cardW, rightCardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        ui.drawText("TIME", RIGHT_CENTER_X, rightCardY + 14f, 13f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(formatTime(elapsedMs), RIGHT_CENTER_X, rightCardY + 36f, 22f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        ui.fillRect(rightCardX + pad, rightCardY + 74f, cardW - pad * 2f, 1f, Sdl3UiRenderer.BORDER_SUBTLE);

        ui.drawText("PPS", RIGHT_CENTER_X, rightCardY + 86f, 13f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(String.format(Locale.US, "%.2f", pps), RIGHT_CENTER_X, rightCardY + 110f, 22f,
                PPS_CYAN, Align.CENTER);
    }
}