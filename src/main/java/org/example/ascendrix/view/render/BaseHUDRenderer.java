package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mechanics.rotation.SpinType;
import org.example.ascendrix.model.state.HUDState;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public abstract class BaseHUDRenderer implements ModeHUDRenderer {

    private static final double FADE_WINDOW_NS = 800_000_000.0;

    // Board-anchored geometry derived directly from GameRenderer
    protected static final float BOARD_LEFT     = GameRenderer.OFFSET_X;                     // 480f
    protected static final float BOARD_RIGHT    = GameRenderer.RIGHT_X;                      // 800f
    protected static final float BOARD_CENTER_X = BOARD_LEFT + GameRenderer.BOARD_W * 0.5f;  // 640f
    protected static final float BOARD_TOP      = GameRenderer.TOP_PANEL;                    // 40f
    protected static final float BOARD_BOTTOM   = BOARD_TOP + GameRenderer.BOARD_H;          // 680f
    protected static final float BOARD_CENTER_Y = BOARD_TOP + GameRenderer.BOARD_H * 0.5f;   // 360f

    // Symmetric side-column anchors flanking the board (36px gap, 148px panel width)
    protected static final float SIDE_GAP            = 36f;
    protected static final float SIDE_PANEL_W        = 168f;
    protected static final float LEFT_PANEL_RIGHT    = BOARD_LEFT - SIDE_GAP;                // 444f
    protected static final float LEFT_PANEL_LEFT     = LEFT_PANEL_RIGHT - SIDE_PANEL_W;      // 276f
    protected static final float LEFT_CENTER_X       = LEFT_PANEL_LEFT + SIDE_PANEL_W * 0.5f;// 360f
    protected static final float RIGHT_PANEL_LEFT    = BOARD_RIGHT + SIDE_GAP;               // 836f
    protected static final float RIGHT_CENTER_X      = RIGHT_PANEL_LEFT + SIDE_PANEL_W * 0.5f;// 920f

    protected void renderClearNotification(Sdl3UiRenderer ui, HUDState hud, long now) {
        if (!hud.hasActiveClearCallout(now)) return;

        String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
        if (clearText.isEmpty()) return;

        float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
        if (alpha <= 0.01f) return;

        float boxW = SIDE_PANEL_W;
        float boxH = 54f;
        float boxX = LEFT_PANEL_LEFT;
        float boxY = BOARD_TOP + 150f;

        boolean isSpin = hud.getLastSpin() != null && hud.getLastSpin() != SpinType.NONE;
        int accentColor = withAlpha(isSpin ? 0xE879F9FF : 0xFB923CFF, alpha);
        int bgColor = withAlpha(0x090C14FF, 0.85f * alpha);

        ui.fillRect(boxX, boxY, boxW, boxH, bgColor);
        ui.strokeRect(boxX, boxY, boxW, boxH, 1.5f, accentColor);

        String[] lines = clearText.split("\n");
        if (lines.length >= 2 && !lines[0].isEmpty()) {
            ui.drawText(lines[0], LEFT_CENTER_X, boxY + 9f, 13f, accentColor, Align.CENTER);
            ui.drawText(lines[1], LEFT_CENTER_X, boxY + 28f, 17f, accentColor, Align.CENTER);
        } else {
            ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, boxY + 18f, 17f, accentColor, Align.CENTER);
        }
    }

    protected void renderB2BStreak(Sdl3UiRenderer ui, HUDState hud) {
        if (hud.getB2bStreak() <= 0) return;

        float badgeW = SIDE_PANEL_W;
        float badgeH = 30f;
        float badgeX = LEFT_PANEL_LEFT;
        float badgeY = BOARD_TOP + 216f;

        ui.fillRect(badgeX, badgeY, badgeW, badgeH, 0x272009E0);
        ui.strokeRect(badgeX, badgeY, badgeW, badgeH, 1.0f, Sdl3UiRenderer.ACCENT_GOLD);
        ui.drawText("B2B x" + hud.getB2bStreak(), LEFT_CENTER_X, badgeY + 7f, 16f,
                Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
    }

    protected double getAlpha(long displayUntilNs, long nowNs) {
        double raw = (displayUntilNs - nowNs) / FADE_WINDOW_NS;
        return Math.max(0.0, Math.min(1.0, raw));
    }

    protected static int withAlpha(int rgba, float alphaFactor) {
        float clamped = Math.max(0f, Math.min(1f, alphaFactor));
        int baseAlpha = rgba & 0xFF;
        int scaledAlpha = Math.round(baseAlpha * clamped);
        return (rgba & 0xFFFFFF00) | (scaledAlpha & 0xFF);
    }

    protected String buildClearText(SpinType spin, int lines) {
        if (spin == null || spin == SpinType.NONE) {
            return switch (lines) {
                case 1 -> "\nSINGLE";
                case 2 -> "\nDOUBLE";
                case 3 -> "\nTRIPLE";
                case 4 -> "\nQUAD";
                default -> "";
            };
        }

        String base = switch (spin) {
            case T_SPIN -> "T-SPIN";
            case MINI_T_SPIN -> "MINI T-SPIN";
            case MINI_L_SPIN -> "MINI L-SPIN";
            case MINI_J_SPIN -> "MINI J-SPIN";
            case MINI_S_SPIN -> "MINI S-SPIN";
            case MINI_Z_SPIN -> "MINI Z-SPIN";
            case MINI_I_SPIN -> "MINI I-SPIN";
            default -> "";
        };

        String lineText = switch (lines) {
            case 1 -> "\nSINGLE";
            case 2 -> "\nDOUBLE";
            case 3 -> "\nTRIPLE";
            case 4 -> "\nQUAD";
            default -> "";
        };

        return base + lineText;
    }

    public static String formatTime(long ms) {
        long totalSeconds = ms / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        long centiseconds = (ms % 1000) / 10;

        return String.format("%02d:%02d.%02d", minutes, seconds, centiseconds);
    }
}