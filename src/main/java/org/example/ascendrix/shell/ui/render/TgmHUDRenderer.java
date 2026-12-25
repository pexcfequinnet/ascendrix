package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public class TgmHUDRenderer extends BaseHUDRenderer {

    private static final float CLEAR_Y = BOARD_TOP + 136f;
    private static final float CLEAR_H = 50f;
    private static final float COMBO_Y = CLEAR_Y + CLEAR_H + 12f;
    private static final float COMBO_H = 30f;

    private final String modeTitle;
    private final int accentColor;
    private final int maxLevel;

    public TgmHUDRenderer(String modeTitle, int accentColor, int maxLevel) {
        this.modeTitle = modeTitle;
        this.accentColor = accentColor;
        this.maxLevel = maxLevel;
    }

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        render(ui, ruleset, timer, now, false);
    }

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now, boolean isReplay) {
        HUDState hud = ruleset.getHUDState();
        if (hud == null) return;

        renderTgmClearCallout(ui, hud, now);
        renderComboBadge(ui, hud);

        float cardH = isReplay ? 296f : 216f;
        float cardY = drawUnifiedCard(ui, cardH, accentColor);

        ui.drawText(modeTitle, LEFT_CENTER_X, cardY + 12f, 14f, accentColor, Align.CENTER);
        drawCardDivider(ui, cardY + 34f);

        float gradeTop = SectionGradeHUDModule.renderStackedSectionIndicator(
                ui, hud, maxLevel, accentColor, cardY + 42f
        );

        if (isReplay) {
            float gradeBottom = BOARD_BOTTOM - TIMER_SECTION_H;
            drawCardDivider(ui, gradeTop);
            SectionGradeHUDModule.renderCenteredGrade(ui, hud, gradeTop, gradeBottom);
        }

        drawElapsedCardTimer(ui, hud, timer, now);
        SectionGradeHUDModule.renderBoardBorderFlash(ui, hud);
    }

    private void renderTgmClearCallout(Sdl3UiRenderer ui, HUDState hud, long now) {
        if (!hud.hasActiveClearCallout(now)) return;

        String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
        if (clearText.isEmpty()) return;

        float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
        if (alpha <= 0.01f) return;

        int themedAccent = withAlpha(accentColor, alpha);
        int bg = withAlpha(0x090C14FF, 0.85f * alpha);

        ui.fillRect(LEFT_PANEL_LEFT, CLEAR_Y, SIDE_PANEL_W, CLEAR_H, bg);
        ui.strokeRect(LEFT_PANEL_LEFT, CLEAR_Y, SIDE_PANEL_W, CLEAR_H, 1.5f, themedAccent);

        String[] lines = clearText.split("\n");
        if (lines.length >= 2 && !lines[0].isEmpty()) {
            ui.drawText(lines[0], LEFT_CENTER_X, CLEAR_Y + 8f, 11f, themedAccent, Align.CENTER);
            ui.drawText(lines[1], LEFT_CENTER_X, CLEAR_Y + 26f, 14f, themedAccent, Align.CENTER);
        } else {
            ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, CLEAR_Y + 17f, 15f, themedAccent, Align.CENTER);
        }
    }

    private void renderComboBadge(Sdl3UiRenderer ui, HUDState hud) {
        int combo = hud.getCombo();
        if (combo <= 1) return;

        int comboColor = switch (combo) {
            case 2 -> Sdl3UiRenderer.ACCENT_GOLD;
            case 3, 4 -> 0xFB923CFF;
            case 5, 6 -> 0xEF4444FF;
            case 7, 8, 9 -> 0xA855F7FF;
            default -> Sdl3UiRenderer.ACCENT_CYAN;
        };

        String comboText = combo + " COMBO";
        ui.fillRect(LEFT_PANEL_LEFT, COMBO_Y, SIDE_PANEL_W, COMBO_H, 0x0F131CE6);
        ui.strokeRect(LEFT_PANEL_LEFT, COMBO_Y, SIDE_PANEL_W, COMBO_H, 1.5f, comboColor);
        ui.drawText(comboText, LEFT_CENTER_X, COMBO_Y + 8f, 14f, comboColor, Align.CENTER);
    }
}