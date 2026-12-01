package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.MasterRuleset;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GameTimer;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public class MasterHUDRenderer extends BaseHUDRenderer {

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        // 1. Upper-Left Panel: Action Clear / Spin Notification
        if (hud.hasActiveClearCallout(now)) {
            String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
            if (!clearText.isEmpty()) {
                float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
                if (alpha > 0.01f) {
                    float boxW = SIDE_PANEL_W;
                    float boxH = 50f;
                    float boxX = LEFT_PANEL_LEFT;
                    float boxY = BOARD_TOP + 144f;

                    int gold = withAlpha(Sdl3UiRenderer.ACCENT_GOLD, alpha);
                    int bg = withAlpha(0x090C14FF, 0.85f * alpha);

                    ui.fillRect(boxX, boxY, boxW, boxH, bg);
                    ui.strokeRect(boxX, boxY, boxW, boxH, 1.5f, gold);

                    String[] lines = clearText.split("\n");
                    if (lines.length >= 2 && !lines[0].isEmpty()) {
                        ui.drawText(lines[0], LEFT_CENTER_X, boxY + 8f, 12f, gold, Align.CENTER);
                        ui.drawText(lines[1], LEFT_CENTER_X, boxY + 25f, 16f, gold, Align.CENTER);
                    } else {
                        ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, boxY + 16f, 17f, gold, Align.CENTER);
                    }
                }
            }
        }

        // 2. Upper-Left Panel: Combo Counter (combo > 2)
        int combo = hud.getCombo();
        if (combo > 2) {
            int comboColor = switch (combo) {
                case 1, 2 -> Sdl3UiRenderer.ACCENT_GOLD;
                case 3, 4 -> 0xFB923CFF;
                case 5, 6 -> 0xEF4444FF;
                case 7, 8, 9 -> 0xA855F7FF;
                default -> Sdl3UiRenderer.ACCENT_CYAN;
            };

            float comboY = BOARD_TOP + 206f;
            String comboText = combo + " COMBO";
            ui.drawText(comboText, LEFT_CENTER_X + 2f, comboY + 2f, 18f, 0x000000D0, Align.CENTER);
            ui.drawText(comboText, LEFT_CENTER_X, comboY, 18f, comboColor, Align.CENTER);
        }

        // 3. Lower-Left Panel: Time, Level, Grade + Internal Grade Bar
        float cardW = SIDE_PANEL_W;
        float cardH = 304f;
        float cardX = LEFT_PANEL_LEFT;
        float cardY = BOARD_BOTTOM - cardH;

        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(cardX, cardY, cardW, 4f, Sdl3UiRenderer.ACCENT_CYAN);

        float pad = 14f;
        float innerX = cardX + pad;
        float innerW = cardW - pad * 2f;

        // Time
        long timeMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        float timeY = cardY + 16f;
        ui.drawText("TIME", innerX, timeY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(formatTime(timeMs), innerX, timeY + 18f, 20f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

        // Level Progress
        int displayLevel = Math.min(hud.getLevel(), MasterRuleset.MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = Math.max(sectionStart + 1, hud.getNextLevel());
        float sectionPercent = (displayLevel >= MasterRuleset.MAX_LEVEL)
                ? 1.0f
                : Math.max(0f, Math.min(1f, (displayLevel - sectionStart) / 100.0f));

        float levelY = timeY + 62f;
        ui.drawText("LEVEL", innerX, levelY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(String.format("%03d", displayLevel), innerX, levelY + 18f, 20f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
        ui.drawText("/ " + sectionEnd, cardX + cardW - pad, levelY + 21f, 14f,
                Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);

        float levelBarY = levelY + 46f;
        float barH = 8f;
        ui.fillRect(innerX, levelBarY, innerW, barH, 0x1E293BFF);
        if (sectionPercent > 0f) {
            int barColor = hud.isRollActive() ? 0xA855F7FF : Sdl3UiRenderer.ACCENT_CYAN;
            ui.fillRect(innerX, levelBarY, innerW * sectionPercent, barH, barColor);
        }

        // Grade & Internal Progress Bar
        String letterGrade = hud.getGrade();
        float progress = Math.max(0f, Math.min(1f, (float) hud.getGradeProgress()));

        float gradeY = levelBarY + 24f;
        ui.drawText("GRADE", innerX, gradeY, 12f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(letterGrade, innerX, gradeY + 20f, 30f, 0xFB923CFF, Align.LEFT);
        ui.drawText(String.format("(%.1f%%)", progress * 100.0f), cardX + cardW - pad, gradeY + 28f, 13f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.RIGHT);

        float gradeBarY = gradeY + 58f;
        ui.fillRect(innerX, gradeBarY, innerW, barH, 0x1E293BFF);
        if (progress > 0f) {
            ui.fillRect(innerX, gradeBarY, innerW * progress, barH, 0xFB923CFF);
        }

        // 4. Bottom-Board Banners: COOL! / REGRET (Anchored to BOARD_LEFT / BOARD_BOTTOM)
        float bannerMargin = 6f;
        float bannerW = GameRenderer.BOARD_W - bannerMargin * 2f;
        float bannerH = 32f;
        float bannerX = BOARD_LEFT + bannerMargin;
        float bannerY = BOARD_BOTTOM - bannerH - 6f;

        float coolAlpha = (float) hud.getCoolAlpha();
        if (coolAlpha > 0.01f) {
            ui.fillRect(bannerX, bannerY, bannerW, bannerH, withAlpha(0x0284C7D8, coolAlpha));
            ui.strokeRect(bannerX, bannerY, bannerW, bannerH, 1.5f, withAlpha(0xFFFFFFFF, coolAlpha));
            ui.drawText("COOL!", BOARD_CENTER_X, bannerY + 7f, 18f,
                    withAlpha(0xFFFFFFFF, coolAlpha), Align.CENTER);
        }

        float regretAlpha = (float) hud.getRegretAlpha();
        if (regretAlpha > 0.01f) {
            ui.fillRect(bannerX, bannerY, bannerW, bannerH, withAlpha(0xDC2626D8, regretAlpha));
            ui.strokeRect(bannerX, bannerY, bannerW, bannerH, 1.5f, withAlpha(0xFFFFFFFF, regretAlpha));
            ui.drawText("REGRET", BOARD_CENTER_X, bannerY + 7f, 18f,
                    withAlpha(0xFFFFFFFF, regretAlpha), Align.CENTER);
        }
    }
}