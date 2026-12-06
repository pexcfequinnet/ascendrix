package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public abstract class BaseHUDRenderer implements ModeHUDRenderer {

    private static final double FADE_WINDOW_NS = 800_000_000.0;

    // Board-anchored geometry derived directly from GameRenderer
    protected static final float BOARD_LEFT     = GameRenderer.OFFSET_X;                     // 480f
    protected static final float BOARD_RIGHT    = GameRenderer.RIGHT_X;                      // 800f
    protected static final float BOARD_CENTER_X = BOARD_LEFT + GameRenderer.BOARD_W * 0.5f;  // 640f
    protected static final float BOARD_TOP      = GameRenderer.TOP_PANEL;                    // 40f
    protected static final float BOARD_BOTTOM   = BOARD_TOP + GameRenderer.BOARD_H;          // 680f
    protected static final float BOARD_CENTER_Y = BOARD_TOP + GameRenderer.BOARD_H * 0.5f;   // 360f

    // Symmetric side-column anchors flanking the board (32px gap, 184px panel width)
    protected static final float SIDE_GAP            = 32f;
    protected static final float SIDE_PANEL_W        = 184f;
    protected static final float CARD_PAD            = 14f;
    protected static final float LEFT_PANEL_RIGHT    = BOARD_LEFT - SIDE_GAP;                // 448f
    protected static final float LEFT_PANEL_LEFT     = LEFT_PANEL_RIGHT - SIDE_PANEL_W;      // 264f
    protected static final float LEFT_CENTER_X       = LEFT_PANEL_LEFT + SIDE_PANEL_W * 0.5f;// 356f
    protected static final float LEFT_INNER_X        = LEFT_PANEL_LEFT + CARD_PAD;           // 278f
    protected static final float LEFT_INNER_RIGHT    = LEFT_PANEL_RIGHT - CARD_PAD;          // 434f
    protected static final float LEFT_INNER_W        = SIDE_PANEL_W - CARD_PAD * 2f;         // 156f
    protected static final float RIGHT_PANEL_LEFT    = BOARD_RIGHT + SIDE_GAP;               // 832f
    protected static final float RIGHT_CENTER_X      = RIGHT_PANEL_LEFT + SIDE_PANEL_W * 0.5f;// 924f

    // Shared height reserved at the bottom of the unified left card for the clock section
    protected static final float TIMER_SECTION_H     = 76f;

    /**
     * Draws the single unified bottom-left card container with a colored top accent strip.
     * Returns the top Y coordinate of the card.
     */
    protected float drawUnifiedCard(Sdl3UiRenderer ui, float cardH, int accentColor) {
        float cardY = BOARD_BOTTOM - cardH;
        ui.fillRect(LEFT_PANEL_LEFT, cardY, SIDE_PANEL_W, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(LEFT_PANEL_LEFT, cardY, SIDE_PANEL_W, cardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(LEFT_PANEL_LEFT, cardY, SIDE_PANEL_W, 4f, accentColor);
        return cardY;
    }

    protected void drawCardDivider(Sdl3UiRenderer ui, float y) {
        ui.fillRect(LEFT_INNER_X, y, LEFT_INNER_W, 1f, Sdl3UiRenderer.BORDER_SUBTLE);
    }

    /**
     * Draws the unified bottom clock section inside the single left card (all modes).
     */
    protected void drawCardTimer(Sdl3UiRenderer ui, String label, long timeMs, int valueColor) {
        float sectionTop = BOARD_BOTTOM - TIMER_SECTION_H;
        drawCardDivider(ui, sectionTop);

        ui.drawText(label, LEFT_CENTER_X, sectionTop + 12f, 11f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        ui.drawText(formatTime(timeMs), LEFT_CENTER_X, sectionTop + 34f, 17f,
                valueColor, Align.CENTER);
    }

    protected void drawElapsedCardTimer(Sdl3UiRenderer ui, HUDState hud, GameTimer timer, long now) {
        long elapsedMs = (timer != null) ? timer.getElapsedMs(now) : hud.getTimeMs();
        drawCardTimer(ui, "TIME", elapsedMs, Sdl3UiRenderer.TEXT_PRIMARY);
    }

    protected void renderClearNotification(Sdl3UiRenderer ui, HUDState hud, long now) {
        if (!hud.hasActiveClearCallout(now)) return;

        String clearText = buildClearText(hud.getLastSpin(), hud.getLastLinesCleared());
        if (clearText.isEmpty()) return;

        float alpha = (float) getAlpha(hud.getClearDisplayUntilNs(), now);
        if (alpha <= 0.01f) return;

        float boxW = SIDE_PANEL_W;
        float boxH = 50f;
        float boxX = LEFT_PANEL_LEFT;
        float boxY = BOARD_TOP + 136f;

        boolean isSpin = hud.getLastSpin() != null && hud.getLastSpin() != SpinType.NONE;
        int accentColor = withAlpha(isSpin ? 0xE879F9FF : 0xFB923CFF, alpha);
        int bgColor = withAlpha(0x090C14FF, 0.85f * alpha);

        ui.fillRect(boxX, boxY, boxW, boxH, bgColor);
        ui.strokeRect(boxX, boxY, boxW, boxH, 1.5f, accentColor);

        String[] lines = clearText.split("\n");
        if (lines.length >= 2 && !lines[0].isEmpty()) {
            ui.drawText(lines[0], LEFT_CENTER_X, boxY + 8f, 11f, accentColor, Align.CENTER);
            ui.drawText(lines[1], LEFT_CENTER_X, boxY + 26f, 14f, accentColor, Align.CENTER);
        } else {
            ui.drawText(lines[lines.length - 1], LEFT_CENTER_X, boxY + 17f, 15f, accentColor, Align.CENTER);
        }
    }

    protected void renderB2BStreak(Sdl3UiRenderer ui, HUDState hud) {
        if (hud.getB2bStreak() <= 0) return;

        float badgeW = SIDE_PANEL_W;
        float badgeH = 28f;
        float badgeX = LEFT_PANEL_LEFT;
        float badgeY = BOARD_TOP + 196f;

        ui.fillRect(badgeX, badgeY, badgeW, badgeH, 0x272009E0);
        ui.strokeRect(badgeX, badgeY, badgeW, badgeH, 1.0f, Sdl3UiRenderer.ACCENT_GOLD);
        ui.drawText("B2B x" + hud.getB2bStreak(), LEFT_CENTER_X, badgeY + 7f, 13f,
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
    /**
     * Scales down font size smoothly so {@code text} never exceeds {@code maxWidth}.
     */
    protected float fitFontSize(Sdl3UiRenderer ui, String text, float maxFontPx, float minFontPx, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) return maxFontPx;
        float widthAtMax = ui.measureTextWidth(text, maxFontPx);
        if (widthAtMax <= maxWidth) return maxFontPx;

        float scaled = maxFontPx * (maxWidth / widthAtMax);
        return Math.max(minFontPx, scaled);
    }
}