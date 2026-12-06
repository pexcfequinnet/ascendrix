package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.SprintRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class SprintHUDRenderer extends BaseHUDRenderer {

    private static final int SPRINT_GREEN = 0x4ADE80FF;
    private static final int PPS_CYAN     = 0x06B6D4FF;

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Upper-Left Action Callouts (Clear Notification & B2B Streak)
        renderClearNotification(ui, hud, now);
        renderB2BStreak(ui, hud);

        // 2. Single Combined Bottom-Left Card: SPRINT + LINES + PPS + TIME (no progress bar)
        int cleared = hud.getLevel();
        int target = Math.max(1, hud.getNextLevel());

        long elapsedMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        int piecesPlaced = (ruleset instanceof SprintRuleset sprint) ? sprint.getPiecesPlaced() : 0;
        double pps = (elapsedMs > 0L) ? (piecesPlaced * 1000.0) / elapsedMs : 0.0;

        float cardH = 186f;
        float cardY = drawUnifiedCard(ui, cardH, SPRINT_GREEN);

        // Header ("SPRINT" = 6 * 14px = 84px)
        ui.drawText("SPRINT", LEFT_CENTER_X, cardY + 14f, 14f, SPRINT_GREEN, Align.CENTER);
        drawCardDivider(ui, cardY + 38f);

        // Lines Row ("LINES" 55px + "40 / 40" 91px = 146px < 156px inner width)
        float linesY = cardY + 50f;
        ui.drawText("LINES", LEFT_INNER_X, linesY + 1f, 11f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(cleared + " / " + target, LEFT_INNER_RIGHT, linesY, 13f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        // PPS Row ("PPS" 33px + "2.45" 56px = 89px < 156px inner width)
        float ppsY = cardY + 78f;
        ui.drawText("PPS", LEFT_INNER_X, ppsY + 1f, 11f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(String.format(Locale.US, "%.2f", pps), LEFT_INNER_RIGHT, ppsY, 14f,
                PPS_CYAN, Align.RIGHT);

        // Shared Bottom Timer Section
        drawCardTimer(ui, "TIME", elapsedMs, Sdl3UiRenderer.TEXT_PRIMARY);
    }
}