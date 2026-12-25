package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.UltraRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class UltraHUDRenderer extends BaseHUDRenderer {

    private static final int ULTRA_ACCENT = 0xFFA726FF;
    private static final int URGENT_RED   = 0xEF5350FF;

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Bottom-Left Panel: Ultra Stats Card anchored to BOARD_BOTTOM & LEFT_PANEL_LEFT
        float cardW = SIDE_PANEL_W;
        float statsH = 148f;
        float statsX = LEFT_PANEL_LEFT;
        float statsY = BOARD_BOTTOM - statsH;

        ui.fillRect(statsX, statsY, cardW, statsH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(statsX, statsY, cardW, statsH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(statsX, statsY, cardW, 4f, ULTRA_ACCENT);

        ui.drawText("ULTRA", LEFT_CENTER_X, statsY + 14f, 15f, ULTRA_ACCENT, Align.CENTER);
        ui.fillRect(statsX + 14f, statsY + 38f, cardW - 28f, 1f, Sdl3UiRenderer.BORDER_SUBTLE);

        float pad = 14f;
        float labelX = statsX + pad;
        float valueX = statsX + cardW - pad;
        float innerW = cardW - pad * 2f;
        float labelFont = 11f;
        float rowGap = 10f;

        // Lines Row
        float rowY = statsY + 54f;
        String linesLabel = "LINES";
        String linesText = String.valueOf(hud.getLinesCleared());
        float linesMaxW = innerW - ui.measureTextWidth(linesLabel, labelFont) - rowGap;
        float linesFont = fitFontSize(ui, linesText, 15f, 10f, linesMaxW);

        ui.drawText(linesLabel, labelX, rowY + 2f, labelFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(linesText, valueX, rowY + (15f - linesFont) * 0.5f, linesFont,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        // Score Row (dynamically shrinks as score reaches 100,000+ / 1,000,000+)
        rowY += 44f;
        String scoreLabel = "SCORE";
        String scoreText = String.format(Locale.US, "%,d", hud.getScore());
        float scoreMaxW = innerW - ui.measureTextWidth(scoreLabel, labelFont) - rowGap;
        float scoreFont = fitFontSize(ui, scoreText, 15f, 9f, scoreMaxW);

        ui.drawText(scoreLabel, labelX, rowY + 2f, labelFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(scoreText, valueX, rowY + (15f - scoreFont) * 0.5f, scoreFont,
                Sdl3UiRenderer.ACCENT_GOLD, Align.RIGHT);

        // 2. Bottom-Right Panel: 2-Minute Countdown Clock anchored to BOARD_BOTTOM & RIGHT_PANEL_LEFT
        long totalDurationMs = (ruleset instanceof UltraRuleset ultra)
                ? ultra.getDurationMs()
                : UltraRuleset.DEFAULT_DURATION_MS;
        long remainingMs = (timer != null)
                ? Math.max(0L, totalDurationMs - timer.getElapsedMs(now))
                : hud.getTimeMs();

        int clockColor = Sdl3UiRenderer.TEXT_PRIMARY;
        if (remainingMs <= 10_000L) {
            clockColor = URGENT_RED;
        } else if (remainingMs <= 30_000L) {
            clockColor = ULTRA_ACCENT;
        }

        float timeH = 76f;
        float timeX = RIGHT_PANEL_LEFT;
        float timeY = BOARD_BOTTOM - timeH;

        ui.fillRect(timeX, timeY, cardW, timeH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(timeX, timeY, cardW, timeH, 1.5f,
                remainingMs <= 10_000L ? URGENT_RED : Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText("TIME LEFT", RIGHT_CENTER_X, timeY + 12f, 11f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(formatTime(remainingMs), RIGHT_CENTER_X, timeY + 36f, 17f,
                clockColor, Align.CENTER);

        // 3. Left-Column Clear / Spin Callout (12px below HOLD bottom at BOARD_TOP + 124f)
        float clearY = BOARD_TOP + 136f;
        float clearH = 50f;
        if (hud.hasActiveClearCallout(now)) {
            String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
            if (!clearText.isEmpty()) {
                float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
                if (alpha > 0.01f) {
                    int gold = withAlpha(Sdl3UiRenderer.ACCENT_GOLD, alpha);
                    int border = withAlpha(ULTRA_ACCENT, alpha);
                    int bg = withAlpha(0x090C14FF, 0.85f * alpha);

                    ui.fillRect(LEFT_PANEL_LEFT, clearY, SIDE_PANEL_W, clearH, bg);
                    ui.strokeRect(LEFT_PANEL_LEFT, clearY, SIDE_PANEL_W, clearH, 1.5f, border);

                    String[] parts = clearText.split("\n");
                    if (parts.length >= 2 && !parts[0].isEmpty()) {
                        ui.drawText(parts[0], LEFT_CENTER_X, clearY + 8f, 11f, gold, Align.CENTER);
                        ui.drawText(parts[1], LEFT_CENTER_X, clearY + 26f, 14f, gold, Align.CENTER);
                    } else {
                        ui.drawText(parts[parts.length - 1], LEFT_CENTER_X, clearY + 17f, 15f, gold, Align.CENTER);
                    }
                }
            }
        }

        // 4. Left-Column Combo Counter (12px below Clear slot, 222px above B2B slot)
        int combo = hud.getCombo();
        if (combo > 1) {
            int comboColor = switch (combo) {
                case 1, 2 -> Sdl3UiRenderer.ACCENT_GOLD;
                case 3, 4 -> 0xFB923CFF;
                case 5, 6 -> 0xEF4444FF;
                case 7, 8, 9 -> 0xA855F7FF;
                default -> Sdl3UiRenderer.ACCENT_CYAN;
            };

            float comboH = 30f;
            float comboY = clearY + clearH + 12f;
            String comboText = combo + " COMBO";
            ui.fillRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 0x0F131CE6);
            ui.strokeRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 1.5f, comboColor);
            ui.drawText(comboText, LEFT_CENTER_X, comboY + 8f, 14f, comboColor, Align.CENTER);
        }

        // 5. Tier-Colored Back-to-Back Streak Badge (Anchored above Ultra Stats Card)
        int b2bStreak = hud.getB2bStreak();
        if (b2bStreak > 0) {
            int b2bColor = switch (UltraRuleset.getB2BTier(b2bStreak)) {
                case 0 -> Sdl3UiRenderer.ACCENT_GOLD;   // Yellow
                case 1 -> 0xFB923CFF;                   // Orange
                case 2 -> 0xEF4444FF;                   // Red
                case 3 -> 0xA855F7FF;                   // Purple
                case 4 -> Sdl3UiRenderer.ACCENT_CYAN;   // Cyan
                default -> 0xCBD5E1FF;                  // Silver
            };

            float b2bH = 30f;
            float b2bY = statsY - b2bH - 12f;
            ui.fillRect(statsX, b2bY, cardW, b2bH, 0x0F131CE6);
            ui.strokeRect(statsX, b2bY, cardW, b2bH, 1.5f, b2bColor);
            ui.drawText("B2B x" + b2bStreak, LEFT_CENTER_X, b2bY + 8f, 14f, b2bColor, Align.CENTER);
        }
    }
}