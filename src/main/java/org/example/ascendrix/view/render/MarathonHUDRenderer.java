package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.MarathonRuleset;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public class MarathonHUDRenderer extends BaseHUDRenderer {

    private static final double MIN_GRAVITY_G = 1.0 / 60.0; // Level 1 (0% gravity bar -> pure green)
    private static final double MAX_GRAVITY_G = 20.0;       // Level 20 (100% gravity bar -> full red)

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Single Combined Bottom-Left Card: MARATHON + LEVEL + Centered Hero SCORE + TIME
        float cardH = 296f;
        float cardY = drawUnifiedCard(ui, cardH, Sdl3UiRenderer.ACCENT_CYAN);

        // Header
        ui.drawText("MARATHON", LEFT_CENTER_X, cardY + 12f, 14f, Sdl3UiRenderer.ACCENT_CYAN, Align.CENTER);
        drawCardDivider(ui, cardY + 34f);

        // TGM-Style Stacked LEVEL Block (10-line increments per level)
        int level = Math.max(1, hud.getLevel());
        int targetLines = Math.max(10, hud.getNextLevel());
        int linesCleared = hud.getLinesCleared();
        int levelStart = (level - 1) * 10;
        int levelTarget = Math.min(targetLines, level * 10);
        float levelProgress = Math.max(0f, Math.min(1f,
                (float) (linesCleared - levelStart) / Math.max(1, levelTarget - levelStart)));

        // Normalized logarithmic gravity indicator: 0.0 at Level 1 (1/60G) -> 1.0 at Level 20 (20G)
        double currentG = (ruleset.getGravity() != null) ? ruleset.getGravity().getG() : MIN_GRAVITY_G;
        float gravityFill = (float) Math.clamp(
                Math.log(Math.max(currentG, MIN_GRAVITY_G) / MIN_GRAVITY_G)
                        / Math.log(MAX_GRAVITY_G / MIN_GRAVITY_G),
                0.0, 1.0
        );

        float levelHeaderY = cardY + 42f;
        ui.drawText("LEVEL", LEFT_INNER_X, levelHeaderY, 11f, Sdl3UiRenderer.ACCENT_GOLD, Align.LEFT);
        ui.drawText("LV." + level, LEFT_INNER_RIGHT, levelHeaderY, 11f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.RIGHT);

        float numY = levelHeaderY + 18f;
        ui.drawText(String.valueOf(linesCleared), LEFT_CENTER_X, numY, 15f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // Divider Bar: Full-height Green section progress with full-height Red gravity overlay on top
        float barW = 96f;
        float barH = 6f;
        float barX = LEFT_CENTER_X - barW * 0.5f;
        float barY = numY + 19f;

        ui.fillRect(barX, barY, barW, barH, 0x111827FF);

        // Base Layer: 10-line section progress (pure green when gravityFill == 0)
        if (levelProgress > 0f) {
            ui.fillRect(barX, barY, barW * levelProgress, barH, Sdl3UiRenderer.ACCENT_GREEN);
        }

        // Top Overlay: Full-height red gravity indicator directly on top of green
        if (gravityFill > 0f) {
            float gravW = barW * gravityFill;
            ui.fillRect(barX, barY, gravW, barH, 0xEF4444FF);
            float tipX = Math.min(barX + barW - 1.5f, barX + gravW - 1.5f);
            ui.fillRect(tipX, barY, 1.5f, barH, 0xFCA5A5FF);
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

        // 2. Board-Centered Clear / Spin Callout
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
                        ui.drawText(parts[0], BOARD_CENTER_X, noticeY + 7f, 11f, gold, Align.CENTER);
                        ui.drawText(parts[1], BOARD_CENTER_X, noticeY + 24f, 15f, gold, Align.CENTER);
                    } else {
                        ui.drawText(parts[parts.length - 1], BOARD_CENTER_X, noticeY + 16f, 16f, gold, Align.CENTER);
                    }
                }
            }
        }

        // 3. Tier-Colored Back-to-Back Streak Badge (Anchored above Combined Marathon Card)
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

        // 4. Combo Counter (Anchored near bottom of board)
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
            ui.drawText(comboText, BOARD_CENTER_X + 2f, comboY + 2f, 20f, 0x000000D0, Align.CENTER);
            ui.drawText(comboText, BOARD_CENTER_X, comboY, 20f, comboColor, Align.CENTER);
        }
    }
}