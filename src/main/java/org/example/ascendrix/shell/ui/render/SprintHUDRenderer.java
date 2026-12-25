package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.SprintRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class SprintHUDRenderer extends BaseHUDRenderer {

    private static final int SPRINT_CYAN = Sdl3UiRenderer.ACCENT_CYAN;
    private static final int PPS_CYAN    = Sdl3UiRenderer.ACCENT_CYAN;

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Single Combined Bottom-Left Card: SPRINT + LINES + PPS + TIME (no progress bar)
        int cleared = hud.getLevel();
        int target = Math.max(1, hud.getNextLevel());

        long elapsedMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        int piecesPlaced = (ruleset instanceof SprintRuleset sprint) ? sprint.getPiecesPlaced() : 0;
        double pps = (elapsedMs > 0L) ? (piecesPlaced * 1000.0) / elapsedMs : 0.0;

        float cardH = 186f;
        float cardY = drawUnifiedCard(ui, cardH, SPRINT_CYAN);

        // Header ("SPRINT" = 6 * 14px = 84px)
        ui.drawText("SPRINT", LEFT_CENTER_X, cardY + 14f, 14f, SPRINT_CYAN, Align.CENTER);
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
        drawCardTimer(ui, elapsedMs);

        // 2. Left-Column Clear / Spin Callout (12px below HOLD bottom at BOARD_TOP + 124f)
        renderClearNotification(ui, hud, now);

        // 3. Left-Column Combo Counter (12px below Clear slot, 186px above B2B slot)
        int combo = hud.getCombo();
        if (combo > 1) {
            int comboColor = switch (combo) {
                case 2 -> Sdl3UiRenderer.ACCENT_GOLD;
                case 3, 4 -> 0xFB923CFF;
                case 5, 6 -> 0xEF4444FF;
                case 7, 8, 9 -> 0xA855F7FF;
                default -> Sdl3UiRenderer.ACCENT_CYAN;
            };

            float comboH = 30f;
            float comboY = BOARD_TOP + 198f;
            String comboText = combo + " COMBO";
            ui.fillRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 0x0F131CE6);
            ui.strokeRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 1.5f, comboColor);
            ui.drawText(comboText, LEFT_CENTER_X, comboY + 8f, 14f, comboColor, Align.CENTER);
        }

        // 4. Back-to-Back Streak Badge (Anchored above Sprint card to stay clear of Combo)
        int b2bStreak = hud.getB2bStreak();
        if (b2bStreak > 0) {
            float b2bH = 30f;
            float b2bY = cardY - b2bH - 10f;
            ui.fillRect(LEFT_PANEL_LEFT, b2bY, SIDE_PANEL_W, b2bH, 0x0F131CE6);
            ui.strokeRect(LEFT_PANEL_LEFT, b2bY, SIDE_PANEL_W, b2bH, 1.5f, Sdl3UiRenderer.ACCENT_GOLD);
            ui.drawText("B2B x" + b2bStreak, LEFT_CENTER_X, b2bY + 8f, 14f,
                    Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
        }
    }
}