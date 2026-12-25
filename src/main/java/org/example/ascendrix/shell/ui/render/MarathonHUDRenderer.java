package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.MarathonRuleset;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class MarathonHUDRenderer extends BaseHUDRenderer {

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Single Combined Bottom-Left Card: MARATHON + LEVEL + Centered Hero SCORE + TIME
        float cardH = 296f;
        float cardY = drawUnifiedCard(ui, cardH, Sdl3UiRenderer.ACCENT_GREEN);

        // Header
        ui.drawText("MARATHON", LEFT_CENTER_X, cardY + 12f, 14f, Sdl3UiRenderer.ACCENT_GREEN, Align.CENTER);
        drawCardDivider(ui, cardY + 34f);

        // TGM-Style Stacked LEVEL Block (10-line increments per level)
        int level = Math.max(1, hud.getLevel());
        int targetLines = Math.max(10, hud.getNextLevel());
        int linesCleared = hud.getLinesCleared();
        int levelStart = (level - 1) * 10;
        int levelTarget = Math.min(targetLines, level * 10);
        float levelProgress = Math.clamp(
                (float) (linesCleared - levelStart) / Math.max(1, levelTarget - levelStart), 0f, 1f);

        float levelHeaderY = cardY + 42f;
        ui.drawText("LEVEL", LEFT_INNER_X, levelHeaderY, 11f, Sdl3UiRenderer.ACCENT_GOLD, Align.LEFT);
        ui.drawText("LV." + level, LEFT_INNER_RIGHT, levelHeaderY, 11f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.RIGHT);

        float numY = levelHeaderY + 18f;
        ui.drawText(String.valueOf(linesCleared), LEFT_CENTER_X, numY, 15f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // Divider Bar: Single-color 10-line section progress bar
        float barW = 96f;
        float barH = 6f;
        float barX = LEFT_CENTER_X - barW * 0.5f;
        float barY = numY + 19f;

        ui.fillRect(barX, barY, barW, barH, 0x111827FF);
        if (levelProgress > 0f) {
            ui.fillRect(barX, barY, barW * levelProgress, barH, Sdl3UiRenderer.ACCENT_GREEN);
        }
        ui.strokeRect(barX, barY, barW, barH, 1.0f, 0x334155FF);

        float denY = barY + 10f;
        ui.drawText(String.valueOf(levelTarget), LEFT_CENTER_X, denY, 15f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // Vertically Centered Hero SCORE Section (uses full 156px inner width)
        float scoreTop = denY + 21f;
        float scoreBottom = BOARD_BOTTOM - TIMER_SECTION_H;
        drawCardDivider(ui, scoreTop);

        String scoreText = String.format(Locale.US, "%,d", hud.getScore());
        float scoreFont = fitFontSize(ui, scoreText, 22f, 12f, LEFT_INNER_W);
        float blockH = 11f + 8f + scoreFont;
        float scoreStartY = scoreTop + (scoreBottom - scoreTop - blockH) * 0.5f;

        ui.drawText("SCORE", LEFT_CENTER_X, scoreStartY, 11f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(scoreText, LEFT_CENTER_X, scoreStartY + 19f, scoreFont,
                Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);

        // Shared Bottom Timer Section
        drawElapsedCardTimer(ui, hud, timer, now);

        // 2. Left-Column Clear / Spin Callout (12px below HOLD bottom at BOARD_TOP + 124f)
        float clearY = BOARD_TOP + 136f;
        float clearH = 50f;
        if (hud.hasActiveClearCallout(now)) {
            String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
            if (!clearText.isEmpty()) {
                float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
                if (alpha > 0.01f) {
                    int gold = withAlpha(Sdl3UiRenderer.ACCENT_GOLD, alpha);
                    int bg = withAlpha(0x090C14FF, 0.85f * alpha);

                    ui.fillRect(LEFT_PANEL_LEFT, clearY, SIDE_PANEL_W, clearH, bg);
                    ui.strokeRect(LEFT_PANEL_LEFT, clearY, SIDE_PANEL_W, clearH, 1.5f, gold);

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

        // 3. Left-Column Combo Counter (12px below Clear Callout slot, 76px above B2B slot)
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
            float comboY = clearY + clearH + 12f;
            String comboText = combo + " COMBO";
            ui.fillRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 0x0F131CE6);
            ui.strokeRect(LEFT_PANEL_LEFT, comboY, SIDE_PANEL_W, comboH, 1.5f, comboColor);
            ui.drawText(comboText, LEFT_CENTER_X, comboY + 8f, 14f, comboColor, Align.CENTER);
        }

        // 4. Tier-Colored Back-to-Back Streak Badge (Anchored above Combined Marathon Card)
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

            float b2bH = 30f;
            float b2bY = cardY - b2bH - 10f;
            ui.fillRect(LEFT_PANEL_LEFT, b2bY, SIDE_PANEL_W, b2bH, 0x0F131CE6);
            ui.strokeRect(LEFT_PANEL_LEFT, b2bY, SIDE_PANEL_W, b2bH, 1.5f, b2bColor);
            ui.drawText("B2B x" + b2bStreak, LEFT_CENTER_X, b2bY + 8f, 14f, b2bColor, Align.CENTER);
        }
    }
}