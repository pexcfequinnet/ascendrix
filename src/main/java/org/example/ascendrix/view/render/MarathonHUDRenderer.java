package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.MarathonRuleset;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public class MarathonHUDRenderer extends BaseHUDRenderer {

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Left Panel: Marathon Stats Card anchored to BOARD_BOTTOM & LEFT_PANEL_LEFT
        float cardW = SIDE_PANEL_W;
        float statsH = 196f;
        float statsX = LEFT_PANEL_LEFT;
        float statsY = BOARD_BOTTOM - statsH;

        ui.fillRect(statsX, statsY, cardW, statsH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(statsX, statsY, cardW, statsH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(statsX, statsY, cardW, 4f, Sdl3UiRenderer.ACCENT_CYAN);

        ui.drawText("MARATHON", LEFT_CENTER_X, statsY + 14f, 18f,
                Sdl3UiRenderer.ACCENT_CYAN, Align.CENTER);

        float pad = 14f;
        float labelX = statsX + pad;
        float valueX = statsX + cardW - pad;
        float rowY = statsY + 52f;
        float rowStep = 44f;

        // Level
        ui.drawText("LEVEL", labelX, rowY, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(String.valueOf(hud.getLevel()), valueX, rowY - 2f, 17f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        // Lines
        rowY += rowStep;
        ui.drawText("LINES", labelX, rowY, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(hud.getLinesCleared() + " / " + hud.getNextLevel(), valueX, rowY - 2f, 16f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        // Score
        rowY += rowStep;
        ui.drawText("SCORE", labelX, rowY, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(String.format("%,d", hud.getScore()), valueX, rowY - 2f, 17f,
                Sdl3UiRenderer.ACCENT_GOLD, Align.RIGHT);

        // 2. Right Panel: Elapsed Clock Card anchored to BOARD_BOTTOM & RIGHT_PANEL_LEFT
        long elapsedMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        float timeH = 84f;
        float timeX = RIGHT_PANEL_LEFT;
        float timeY = BOARD_BOTTOM - timeH;

        ui.fillRect(timeX, timeY, cardW, timeH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(timeX, timeY, cardW, timeH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText("TIME", RIGHT_CENTER_X, timeY + 12f, 14f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(formatTime(elapsedMs), RIGHT_CENTER_X, timeY + 40f, 22f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // 3. Board-Centered Clear / Spin Callout
        if (hud.hasActiveClearCallout(now)) {
            String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
            if (!clearText.isEmpty()) {
                float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
                if (alpha > 0.01f) {
                    float noticeW = 210f;
                    float noticeH = 48f;
                    float noticeX = BOARD_CENTER_X - noticeW * 0.5f;
                    float noticeY = BOARD_TOP + 120f;

                    int gold = withAlpha(Sdl3UiRenderer.ACCENT_GOLD, alpha);
                    int bg = withAlpha(0x090C14FF, 0.85f * alpha);

                    ui.fillRect(noticeX, noticeY, noticeW, noticeH, bg);
                    ui.strokeRect(noticeX, noticeY, noticeW, noticeH, 1.5f, gold);

                    String[] parts = clearText.split("\n");
                    if (parts.length >= 2 && !parts[0].isEmpty()) {
                        ui.drawText(parts[0], BOARD_CENTER_X, noticeY + 7f, 12f, gold, Align.CENTER);
                        ui.drawText(parts[1], BOARD_CENTER_X, noticeY + 24f, 16f, gold, Align.CENTER);
                    } else {
                        ui.drawText(parts[parts.length - 1], BOARD_CENTER_X, noticeY + 15f, 17f, gold, Align.CENTER);
                    }
                }
            }
        }

        // 4. Tier-Colored Back-to-Back Streak Badge (Anchored above Marathon Stats Card)
        int b2bStreak = hud.getB2bStreak();
        if (b2bStreak > 0) {
            int b2bColor = switch (MarathonRuleset.getB2BTier(b2bStreak)) {
                case 0 -> Sdl3UiRenderer.ACCENT_GOLD;   // Yellow
                case 1 -> 0xFB923CFF;                   // Orange
                case 2 -> 0xEF4444FF;                   // Red
                case 3 -> 0xA855F7FF;                   // Purple
                case 4 -> Sdl3UiRenderer.ACCENT_CYAN;   // Cyan
                default -> 0xCBD5E1FF;                  // Silver
            };

            float b2bH = 34f;
            float b2bY = statsY - b2bH - 12f;
            ui.fillRect(statsX, b2bY, cardW, b2bH, 0x0F131CE6);
            ui.strokeRect(statsX, b2bY, cardW, b2bH, 1.5f, b2bColor);
            ui.drawText("B2B x" + b2bStreak, LEFT_CENTER_X, b2bY + 8f, 17f, b2bColor, Align.CENTER);
        }

        // 5. Combo Counter (Anchored near bottom of board)
        int combo = hud.getCombo();
        if (combo > 1) {
            int comboColor = switch (combo) {
                case 1, 2 -> Sdl3UiRenderer.ACCENT_GOLD;
                case 3, 4 -> 0xFB923CFF;
                case 5, 6 -> 0xEF4444FF;
                case 7, 8, 9 -> 0xA855F7FF;
                default -> Sdl3UiRenderer.ACCENT_CYAN;
            };

            float comboY = BOARD_BOTTOM - 54f;
            String comboText = combo + " COMBO";
            ui.drawText(comboText, BOARD_CENTER_X + 2f, comboY + 2f, 22f, 0x000000D0, Align.CENTER);
            ui.drawText(comboText, BOARD_CENTER_X, comboY, 22f, comboColor, Align.CENTER);
        }
    }
}