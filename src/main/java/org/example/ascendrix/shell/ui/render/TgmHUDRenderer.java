package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public class TgmHUDRenderer extends BaseHUDRenderer {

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

        // 1. Upper-Left Panel: Action / Spin Clear Callout (below HOLD)
        renderTgmClearCallout(ui, hud, now);

        // 2. Unified Bottom-Left Card (296f with live GRADE in replays; 216f with GRADE hidden in live play)
        float cardH = isReplay ? 296f : 216f;
        float cardY = drawUnifiedCard(ui, cardH, accentColor);

        // Mode Header
        ui.drawText(modeTitle, LEFT_CENTER_X, cardY + 12f, 14f, accentColor, Align.CENTER);
        drawCardDivider(ui, cardY + 34f);

        // Stacked Section Indicator (Numerator / Bar / Denominator)
        float gradeTop = SectionGradeHUDModule.renderStackedSectionIndicator(
                ui, hud, maxLevel, accentColor, cardY + 42f
        );

        // Replay-Exclusive Centered Grade Section
        if (isReplay) {
            float gradeBottom = BOARD_BOTTOM - TIMER_SECTION_H;
            drawCardDivider(ui, gradeTop);
            SectionGradeHUDModule.renderCenteredGrade(ui, hud, gradeTop, gradeBottom);
        }

        // Shared Bottom Timer Section
        drawElapsedCardTimer(ui, hud, timer, now);

        // 3. Playfield Border Flash (Green = COOL, Red = REGRET)
        SectionGradeHUDModule.renderBoardBorderFlash(ui, hud);
    }

    private void renderTgmClearCallout(Sdl3UiRenderer ui, HUDState hud, long now) {
        if (!hud.hasActiveClearCallout(now)) return;

        String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
        if (clearText.isEmpty()) return;

        float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
        if (alpha <= 0.01f) return;

        float boxW = SIDE_PANEL_W;
        float boxH = 52f;
        float boxX = LEFT_PANEL_LEFT;
        float boxY = BOARD_TOP + 150f;

        int themedAccent = withAlpha(accentColor, alpha);
        int bg = withAlpha(0x090C14FF, 0.85f * alpha);

        ui.fillRect(boxX, boxY, boxW, boxH, bg);
        ui.strokeRect(boxX, boxY, boxW, boxH, 1.5f, themedAccent);

        String[] lines = clearText.split("\n");
        if (lines.length >= 2 && !lines[0].isEmpty()) {
            ui.drawText(lines[0], LEFT_CENTER_X, boxY + 8f, 12f, themedAccent, Align.CENTER);
            ui.drawText(lines[1], LEFT_CENTER_X, boxY + 26f, 16f, themedAccent, Align.CENTER);
        } else {
            ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, boxY + 17f, 17f, themedAccent, Align.CENTER);
        }
    }
}