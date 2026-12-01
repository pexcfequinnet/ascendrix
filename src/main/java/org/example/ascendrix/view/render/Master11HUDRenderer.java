package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.Master11Ruleset;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public class Master11HUDRenderer extends BaseHUDRenderer {

    private static final int ACCENT_PURPLE = 0xA855F7FF;

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Upper-Left Panel: Action / Spin Clear Callout (between HOLD and Stats Card)
        if (hud.hasActiveClearCallout(now)) {
            String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
            if (!clearText.isEmpty()) {
                float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
                if (alpha > 0.01f) {
                    float boxW = SIDE_PANEL_W;
                    float boxH = 52f;
                    float boxX = LEFT_PANEL_LEFT;
                    float boxY = BOARD_TOP + 150f;

                    int purple = withAlpha(ACCENT_PURPLE, alpha);
                    int bg = withAlpha(0x090C14FF, 0.85f * alpha);

                    ui.fillRect(boxX, boxY, boxW, boxH, bg);
                    ui.strokeRect(boxX, boxY, boxW, boxH, 1.5f, purple);

                    String[] lines = clearText.split("\n");
                    if (lines.length >= 2 && !lines[0].isEmpty()) {
                        ui.drawText(lines[0], LEFT_CENTER_X, boxY + 8f, 12f, purple, Align.CENTER);
                        ui.drawText(lines[1], LEFT_CENTER_X, boxY + 26f, 16f, purple, Align.CENTER);
                    } else {
                        ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, boxY + 17f, 17f, purple, Align.CENTER);
                    }
                }
            }
        }

        // 2. Lower-Left Panel: Telemetry Card anchored to BOARD_BOTTOM & LEFT_PANEL_LEFT
        float cardW = SIDE_PANEL_W;
        float cardH = 266f;
        float cardX = LEFT_PANEL_LEFT;
        float cardY = BOARD_BOTTOM - cardH;

        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(cardX, cardY, cardW, 4f, ACCENT_PURPLE);

        float pad = 14f;
        float innerX = cardX + pad;
        float innerW = cardW - pad * 2f;

        // Time
        long timeMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        float timeY = cardY + 16f;
        ui.drawText("TIME", innerX, timeY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(formatTime(timeMs), innerX, timeY + 18f, 20f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

        // Level Progress (4-digit capable)
        int displayLevel = Math.min(hud.getLevel(), Master11Ruleset.MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = Math.max(sectionStart, hud.getNextLevel());
        float sectionPercent = (displayLevel >= Master11Ruleset.MAX_LEVEL)
                ? 1.0f
                : Math.max(0f, Math.min(1f, (displayLevel - sectionStart) / 100.0f));

        float levelY = timeY + 62f;
        ui.drawText("LEVEL", innerX, levelY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);

        String levelStr = (displayLevel >= 1000)
                ? String.format("%04d", displayLevel)
                : String.format("%03d", displayLevel);
        ui.drawText(levelStr, innerX, levelY + 18f, 20f, Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
        ui.drawText("/ " + sectionEnd, cardX + cardW - pad, levelY + 21f, 14f,
                Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);

        // Section Progress Bar
        float barY = levelY + 46f;
        float barH = 8f;
        ui.fillRect(innerX, barY, innerW, barH, 0x1E293BFF);
        if (sectionPercent > 0f) {
            int barColor = hud.isRollActive() ? Sdl3UiRenderer.ACCENT_GOLD : ACCENT_PURPLE;
            ui.fillRect(innerX, barY, innerW * sectionPercent, barH, barColor);
        }

        // Grade Display
        float gradeY = barY + 24f;
        ui.drawText("GRADE", innerX, gradeY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);

        String displayGrade = "Grand Master".equalsIgnoreCase(hud.getGrade()) ? "GM" : hud.getGrade();
        int gradeColor = hud.isRollCleared() ? 0xFB923CFF : Sdl3UiRenderer.TEXT_PRIMARY;
        ui.drawText(displayGrade, innerX, gradeY + 20f, 30f, gradeColor, Align.LEFT);

        // 3. Bottom-Board REGRET Banner (Anchored to BOARD_LEFT / BOARD_BOTTOM)
        float regretAlpha = (float) hud.getRegretAlpha();
        if (regretAlpha > 0.01f) {
            float bannerMargin = 6f;
            float bannerW = GameRenderer.BOARD_W - bannerMargin * 2f;
            float bannerH = 32f;
            float bannerX = BOARD_LEFT + bannerMargin;
            float bannerY = BOARD_BOTTOM - bannerH - 6f;

            ui.fillRect(bannerX, bannerY, bannerW, bannerH, withAlpha(0xDC2626D8, regretAlpha));
            ui.strokeRect(bannerX, bannerY, bannerW, bannerH, 1.5f, withAlpha(0xFFFFFFFF, regretAlpha));
            ui.drawText("REGRET", BOARD_CENTER_X, bannerY + 7f, 18f,
                    withAlpha(0xFFFFFFFF, regretAlpha), Align.CENTER);
        }
    }
}