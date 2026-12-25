package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.master.MasterGrade;
import org.example.ascendrix.core.mode.master_extra.MasterExtraGrade;
import org.example.ascendrix.core.mode.overdrive.OverdriveGrade;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public final class SectionGradeHUDModule {

    private static final int ROLL_ACTIVE_BAR_COLOR    = Sdl3UiRenderer.ACCENT_GOLD;
    private static final int ROLL_CLEARED_GRADE_COLOR = 0xFB923CFF;

    private static final int COOL_FLASH_COLOR   = 0x22C55EFF; // Green
    private static final int REGRET_FLASH_COLOR = 0xEF4444FF; // Red

    private SectionGradeHUDModule() {}

    /**
     * Renders the TGM-style stacked LEVEL / sectionEnd block (numerator above centered bar,
     * denominator below) matching Marathon's unified card format.
     *
     * @return the bottom Y coordinate of the rendered section block
     */
    public static float renderStackedSectionIndicator(Sdl3UiRenderer ui,
                                                      HUDState hud,
                                                      int maxLevel,
                                                      int accentColor,
                                                      float topY) {
        int displayLevel = Math.clamp(hud.getLevel(), 0, maxLevel);
        int sectionIndex = displayLevel / 100;
        int sectionStart = sectionIndex * 100;
        int sectionEnd = Math.max(sectionStart, hud.getNextLevel());
        int sectionSpan = Math.max(1, sectionEnd - sectionStart);
        float sectionPercent = (displayLevel >= maxLevel)
                ? 1.0f
                : Math.clamp((float) (displayLevel - sectionStart) / sectionSpan, 0f, 1f);

        // Header row: LEVEL on left, SEC / CLEAR tag on right
        String rightTag = hud.isRollActive() ? "CLEARED" : ("SEC " + (sectionIndex + 1));
        int rightTagColor = hud.isRollActive() ? ROLL_ACTIVE_BAR_COLOR : Sdl3UiRenderer.TEXT_SECONDARY;

        ui.drawText("LEVEL", BaseHUDRenderer.LEFT_INNER_X, topY, 11f,
                Sdl3UiRenderer.ACCENT_GOLD, Align.LEFT);
        ui.drawText(rightTag, BaseHUDRenderer.LEFT_INNER_RIGHT, topY, 11f,
                rightTagColor, Align.RIGHT);

        // Numerator (3-digit or 4-digit current level centered)
        float numY = topY + 18f;
        String levelStr = (displayLevel >= 1000)
                ? String.format("%04d", displayLevel)
                : String.format("%03d", displayLevel);
        ui.drawText(levelStr, BaseHUDRenderer.LEFT_CENTER_X, numY, 15f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // Centered Horizontal Section Progress Bar (matching Marathon's 96x6 bar)
        float barW = 96f;
        float barH = 6f;
        float barX = BaseHUDRenderer.LEFT_CENTER_X - barW * 0.5f;
        float barY = numY + 19f;

        ui.fillRect(barX, barY, barW, barH, 0x111827FF);
        if (sectionPercent > 0f) {
            int barColor = hud.isRollActive() ? ROLL_ACTIVE_BAR_COLOR : accentColor;
            ui.fillRect(barX, barY, barW * sectionPercent, barH, barColor);
        }
        ui.strokeRect(barX, barY, barW, barH, 1.0f, 0x334155FF);

        // Denominator (section target centered below bar)
        float denY = barY + 10f;
        String targetStr = (sectionEnd >= 1000)
                ? String.format("%04d", sectionEnd)
                : String.format("%03d", sectionEnd);
        ui.drawText(targetStr, BaseHUDRenderer.LEFT_CENTER_X, denY, 15f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        return denY + 21f;
    }

    /**
     * Resolves the display color for a grade string directly from the mode grade enums.
     */
    public static int resolveGradeColor(String grade, boolean rollCleared) {
        if (grade != null) {
            String trimmed = grade.trim();
            if (MasterGrade.GM_S.label().equalsIgnoreCase(trimmed)
                    || MasterExtraGrade.GM_S.label().equalsIgnoreCase(trimmed)
                    || OverdriveGrade.GM_S.label().equalsIgnoreCase(trimmed)) {
                return Sdl3UiRenderer.ACCENT_GOLD;
            }
            if (MasterGrade.GM.label().equalsIgnoreCase(trimmed)
                    || MasterExtraGrade.GM.label().equalsIgnoreCase(trimmed)
                    || OverdriveGrade.GM.label().equalsIgnoreCase(trimmed)) {
                return Sdl3UiRenderer.ACCENT_CYAN;
            }
        }
        return rollCleared ? ROLL_CLEARED_GRADE_COLOR : Sdl3UiRenderer.TEXT_PRIMARY;
    }

    public static int resolveGradeColor(String grade) {
        return resolveGradeColor(grade, false);
    }

    /**
     * Renders the centered GRADE block inside the unified card between the section divider
     * and the bottom timer divider. Displays the internal numeric grade value below the
     * rank label when provided (Master only).
     */
    public static void renderCenteredGrade(Sdl3UiRenderer ui,
                                           HUDState hud,
                                           float sectionTop,
                                           float sectionBottom) {
        String rawGrade = (hud.getGrade() != null) ? hud.getGrade() : "";
        // Keep your existing GM shortening and resolveGradeColor(...) call here
        String displayGrade = "Grand Master".equalsIgnoreCase(rawGrade) ? "GM" : rawGrade;
        int gradeColor = resolveGradeColor(displayGrade, hud.isRollCleared());

        boolean showValue = hud.hasGradeValue();
        float labelFont = 11f;
        float gradeFont = 26f;
        float valueFont = 11f;
        float valueGap  = 4f;

        float blockH = labelFont + 7f + gradeFont
                + (showValue ? (valueGap + valueFont) : 0f);
        float startY = sectionTop + (sectionBottom - sectionTop - blockH) * 0.5f;

        ui.drawText("GRADE", BaseHUDRenderer.LEFT_CENTER_X, startY, labelFont,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(displayGrade, BaseHUDRenderer.LEFT_CENTER_X, startY + 18f, gradeFont,
                gradeColor, Align.CENTER);

        if (showValue) {
            String valueStr = String.format(Locale.US, "(%.1f)", hud.getGradeValue());
            ui.drawText(valueStr, BaseHUDRenderer.LEFT_CENTER_X,
                    startY + 18f + gradeFont + valueGap, valueFont,
                    Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        }
    }

    /**
     * Flashes the playfield outer border once in green (COOL) or red (REGRET).
     */
    public static void renderBoardBorderFlash(Sdl3UiRenderer ui, HUDState hud) {
        float coolAlpha = (float) hud.getCoolAlpha();
        float regretAlpha = (float) hud.getRegretAlpha();
        if (coolAlpha <= 0.01f && regretAlpha <= 0.01f) return;

        boolean isCool = coolAlpha >= regretAlpha;
        float alpha = isCool ? coolAlpha : regretAlpha;
        int flashColor = isCool ? COOL_FLASH_COLOR : REGRET_FLASH_COLOR;

        float borderX = BaseHUDRenderer.BOARD_LEFT - 2f;
        float borderY = BaseHUDRenderer.BOARD_TOP - 2f;
        float borderW = GameRenderer.BOARD_W + 4f;
        float borderH = GameRenderer.BOARD_H + 4f;

        // Outer soft glow + primary border stroke aligned over the playfield frame
        ui.strokeRect(borderX - 2f, borderY - 2f, borderW + 4f, borderH + 4f,
                4.0f, BaseHUDRenderer.withAlpha(flashColor, alpha * 0.45f));
        ui.strokeRect(borderX, borderY, borderW, borderH,
                2.5f, BaseHUDRenderer.withAlpha(flashColor, alpha));
    }
}