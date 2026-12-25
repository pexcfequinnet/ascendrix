package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.shell.input.KeyBindingConfig;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.TutorialRuleset;
import org.example.ascendrix.core.mode.TutorialRuleset.HighlightCell;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.core.state.HUDState;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TutorialHUDRenderer extends BaseHUDRenderer {

    private static final int COACH_CYAN    = 0x00FFCCFF;
    private static final int T_SPIN_PURPLE = 0xC084FCFF;
    private static final float MIN_FONT_PX = 8.0f; // Matches SDL_RenderDebugText 8x8 floor at 720p

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\{([A-Z0-9_]+)}");

    private record SlotEntry(int slot, String value) {}
    private record KeyPair(String keyboard, String gamepad) {}

    private Supplier<KeyBindingConfig> keyBindingSupplier;

    public TutorialHUDRenderer() {
        this(null);
    }

    public TutorialHUDRenderer(Supplier<KeyBindingConfig> keyBindingSupplier) {
        this.keyBindingSupplier = keyBindingSupplier;
    }

    public void setKeyBindingSupplier(Supplier<KeyBindingConfig> keyBindingSupplier) {
        this.keyBindingSupplier = keyBindingSupplier;
    }

    @Override
    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        HUDState hud = ruleset.getHUDState();
        if (hud != null) {
            renderClearNotification(ui, hud, now);
            renderB2BStreak(ui, hud);
        }

        if (!(ruleset instanceof TutorialRuleset tutorial)) return;
        renderPlacementHighlights(ui, tutorial, now);

        TutorialRuleset.Step step = tutorial.getCurrentStep();
        boolean waitingForHold = tutorial.isWaitingForHold();

        double tSec = ((now > 0L) ? now : System.nanoTime()) / 1_000_000_000.0;
        float pulse = 0.5f + 0.5f * (float) Math.sin(tSec * 2.0 * Math.PI * 1.4);

        // Coach panel geometry: x = RIGHT_PANEL_LEFT, y = 330..680 (408 x 350)
        float panelX = RIGHT_PANEL_LEFT;
        float panelY = BOARD_TOP + 290f;
        float panelW = 408f;
        float panelH = BOARD_BOTTOM - panelY;
        float pad = 14f;
        float innerW = panelW - pad * 2f; // 380px (47 chars at 8px)

        ui.fillRect(panelX, panelY, panelW, panelH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, panelY, panelW, panelH, 1.5f,
                waitingForHold ? Sdl3UiRenderer.ACCENT_GOLD : COACH_CYAN);
        ui.fillRect(panelX, panelY, panelW, 4f,
                waitingForHold ? Sdl3UiRenderer.ACCENT_GOLD : COACH_CYAN);

        // 1. Step badge & title
        String badge = "STEP " + tutorial.getStepNumber() + " / " + tutorial.getTotalSteps();
        ui.drawText(badge, panelX + pad, panelY + 10f, 9f, COACH_CYAN, Align.LEFT);

        String safeTitle = clipToWidth(ui, step.title,
                fitFontSize(ui, step.title, 14f, MIN_FONT_PX, innerW), innerW);
        float titleFont = fitFontSize(ui, safeTitle, 14f, MIN_FONT_PX, innerW);
        ui.drawText(safeTitle, panelX + pad, panelY + 24f, titleFont,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

        // 2. Instruction (compact keyboard tokens so prose never overflows 3 lines)
        String instruction = resolveCompactTokens(step.instruction);
        float textY = drawWrappedText(ui, instruction, panelX + pad, panelY + 44f,
                innerW, 9f, 12f, 3, Sdl3UiRenderer.TEXT_SECONDARY);

        // 3. Objective progress bar
        int prog = tutorial.getStepProgress();
        int target = Math.max(1, step.targetCount);
        float pct = Math.min(1f, (float) prog / target);
        float barY = Math.max(textY + 6f, panelY + 84f);

        ui.drawText("OBJECTIVE", panelX + pad, barY, 9f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText(prog + " / " + target, panelX + panelW - pad, barY, 9f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);

        ui.fillRect(panelX + pad, barY + 12f, innerW, 8f, 0x1E293BFF);
        if (pct > 0f) {
            ui.fillRect(panelX + pad, barY + 12f, innerW * pct, 8f, COACH_CYAN);
        }

        // 4. Footer feedback / idle hint pinned to bottom of card
        float fbH = 40f;
        float fbY = panelY + panelH - 10f - fbH;
        float fbInnerW = innerW - 16f;

        String rawFeedback = tutorial.getFeedbackMessage();
        if (rawFeedback != null && !rawFeedback.isEmpty()) {
            String feedback = resolveCompactTokens(rawFeedback);
            ui.fillRect(panelX + pad, fbY, innerW, fbH, 0x1E1A0EFF);
            ui.strokeRect(panelX + pad, fbY, innerW, fbH, 1.0f,
                    withAlpha(Sdl3UiRenderer.ACCENT_GOLD, 0.65f));

            float fbFont = 8.5f;
            List<String> fbLines = wrapLines(ui, feedback, fbInnerW, fbFont, 2);
            float lineStep = 12f;
            float startY = fbY + (fbH - (fbLines.size() * lineStep - 3f)) * 0.5f;
            for (int i = 0; i < fbLines.size(); i++) {
                String line = fbLines.get(i);
                float fSize = fitFontSize(ui, line, fbFont, MIN_FONT_PX, fbInnerW);
                ui.drawText(clipToWidth(ui, line, fSize, fbInnerW),
                        panelX + panelW * 0.5f, startY + i * lineStep,
                        fSize, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
            }
        } else {
            ui.fillRect(panelX + pad, fbY, innerW, fbH, 0x0E131DFF);
            ui.strokeRect(panelX + pad, fbY, innerW, fbH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);
            String idle = "ESC: PAUSE OR SKIP TUTORIAL";
            float fSize = fitFontSize(ui, idle, 9f, MIN_FONT_PX, fbInnerW);
            ui.drawText(clipToWidth(ui, idle, fSize, fbInnerW),
                    panelX + panelW * 0.5f, fbY + (fbH - fSize) * 0.5f,
                    fSize, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        }

        // 5. CONTROLS card takes all vertical space between progress bar and footer (~178..180px)
        float ctrlY = barY + 28f;
        float ctrlH = Math.max(80f, (fbY - 8f) - ctrlY);
        int ctrlBorder = waitingForHold
                ? withAlpha(Sdl3UiRenderer.ACCENT_GOLD, 0.55f + 0.45f * pulse)
                : Sdl3UiRenderer.BORDER_SUBTLE;

        ui.fillRect(panelX + pad, ctrlY, innerW, ctrlH, 0x101520FF);
        ui.strokeRect(panelX + pad, ctrlY, innerW, ctrlH, waitingForHold ? 1.5f : 1.0f, ctrlBorder);
        ui.drawText("CONTROLS", panelX + pad + 8f, ctrlY + 6f, 8.5f,
                Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        if (waitingForHold) {
            ui.drawText("HOLD NOW", panelX + panelW - pad - 8f, ctrlY + 6f, 8.5f,
                    Sdl3UiRenderer.ACCENT_GOLD, Align.RIGHT);
        }

        renderControlKeycaps(ui, step.controlHint,
                panelX + pad + 8f, ctrlY + 20f, innerW - 16f, ctrlH - 26f,
                waitingForHold, pulse);
    }

    private void renderControlKeycaps(Sdl3UiRenderer ui,
                                      String rawHint,
                                      float x, float y, float w, float h,
                                      boolean waitingForHold, float pulse) {
        if (rawHint == null || rawHint.isBlank() || h <= 0f) return;

        // Split rows on '|' BEFORE expanding tokens
        String[] rawRows = rawHint.split("\\|");
        List<String> rows = new ArrayList<>(rawRows.length);
        for (String r : rawRows) {
            String trimmed = r.trim();
            if (!trimmed.isEmpty()) rows.add(trimmed);
        }
        if (rows.isEmpty()) return;

        int count = rows.size();
        float gap = (count >= 4) ? 4f : 6f;
        float rowH = Math.min(40f, (h - gap * (count - 1)) / count);
        float totalH = count * rowH + (count - 1) * gap;
        float startY = y + Math.max(0f, (h - totalH) * 0.5f);

        float keyBoxW = 180f; // 170px inner = 21 chars at 8px (fits "A / L-ARR, D / R-ARR")
        float descGap = 8f;

        for (int i = 0; i < count; i++) {
            String row = rows.get(i);
            float ry = startY + i * (rowH + gap);

            String[] parts = row.split(":", 2);
            String actionPart = parts[0].trim();
            String descPart = (parts.length > 1) ? resolveCompactTokens(parts[1].trim()) : "";

            boolean isHoldRow = waitingForHold && actionPart.contains("{HOLD}");
            int rowBg = isHoldRow
                    ? withAlpha(Sdl3UiRenderer.ACCENT_GOLD, 0.10f + 0.08f * pulse)
                    : 0x0B0F18FF;
            int rowBorder = isHoldRow
                    ? withAlpha(Sdl3UiRenderer.ACCENT_GOLD, 0.65f + 0.35f * pulse)
                    : Sdl3UiRenderer.BORDER_SUBTLE;

            ui.fillRect(x, ry, w, rowH, rowBg);
            ui.strokeRect(x, ry, w, rowH, isHoldRow ? 1.5f : 1.0f, rowBorder);

            // Keycap pill (left side)
            KeyPair keys = resolveKeycapLines(actionPart);
            float pillX = x + 4f;
            float pillY = ry + 2f;
            float pillW = (parts.length > 1) ? Math.min(keyBoxW, w - 12f) : (w - 8f);
            float pillH = Math.max(14f, rowH - 4f);
            float pillInnerW = pillW - 10f;

            ui.fillRect(pillX, pillY, pillW, pillH, isHoldRow ? 0x2A230EFF : 0x161D2BFF);
            ui.strokeRect(pillX, pillY, pillW, pillH, 1.0f,
                    isHoldRow ? Sdl3UiRenderer.ACCENT_GOLD : 0x334155FF);

            List<String> pillLines = new ArrayList<>(2);
            if (!keys.keyboard().isEmpty()) pillLines.add(keys.keyboard());
            if (!keys.gamepad().isEmpty() && pillH >= 24f) {
                pillLines.add("PAD: " + keys.gamepad());
            } else if (pillLines.isEmpty() && !keys.gamepad().isEmpty()) {
                pillLines.add(keys.gamepad());
            }
            if (pillLines.isEmpty()) pillLines.add("UNBOUND");

            if (pillLines.size() == 1) {
                String k = pillLines.get(0);
                float f = fitFontSize(ui, k, 9f, MIN_FONT_PX, pillInnerW);
                ui.drawText(clipToWidth(ui, k, f, pillInnerW),
                        pillX + pillW * 0.5f, pillY + (pillH - f) * 0.5f,
                        f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
            } else {
                // Stacked keyboard (line 1) + gamepad (line 2), guaranteed inside pillH >= 24f
                float f1 = MIN_FONT_PX;
                float f2 = MIN_FONT_PX;
                float lineStep = Math.min(12f, (pillH - 4f) * 0.5f);
                float blockH = lineStep + f2;
                float line1Y = pillY + (pillH - blockH) * 0.5f;

                ui.drawText(clipToWidth(ui, pillLines.get(0), f1, pillInnerW),
                        pillX + pillW * 0.5f, line1Y,
                        f1, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
                ui.drawText(clipToWidth(ui, pillLines.get(1), f2, pillInnerW),
                        pillX + pillW * 0.5f, line1Y + lineStep,
                        f2, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            }

            // Description (right side, wraps up to 2 lines cleanly inside remaining width)
            if (!descPart.isEmpty() && parts.length > 1) {
                float descX = pillX + pillW + descGap;
                float descW = Math.max(16f, (x + w - 6f) - descX);
                int maxDescLines = (rowH >= 28f) ? 2 : 1;
                float descFont = 8.5f;
                List<String> dLines = wrapLines(ui, descPart, descW, descFont, maxDescLines);
                float dStep = 11f;
                float dTotal = (dLines.size() - 1) * dStep + descFont;
                float dy = ry + (rowH - dTotal) * 0.5f;
                for (int j = 0; j < dLines.size(); j++) {
                    String line = dLines.get(j);
                    float f = fitFontSize(ui, line, descFont, MIN_FONT_PX, descW);
                    ui.drawText(clipToWidth(ui, line, f, descW),
                            descX, dy + j * dStep,
                            f, isHoldRow ? Sdl3UiRenderer.ACCENT_GOLD : Sdl3UiRenderer.TEXT_PRIMARY,
                            Align.LEFT);
                }
            }
        }
    }

    private void renderPlacementHighlights(Sdl3UiRenderer ui, TutorialRuleset tutorial, long now) {
        List<HighlightCell> cells = tutorial.getHighlightCells();
        if (cells == null || cells.isEmpty()) return;

        boolean waitingForHold = tutorial.isWaitingForHold();
        int baseColor;
        if (waitingForHold) {
            baseColor = Sdl3UiRenderer.ACCENT_GOLD;
        } else if (tutorial.getCurrentStep() == TutorialRuleset.Step.T_SPIN_DOUBLE) {
            baseColor = T_SPIN_PURPLE;
        } else {
            baseColor = COACH_CYAN;
        }

        double timeSec = ((now > 0L) ? now : System.nanoTime()) / 1_000_000_000.0;
        float speedHz = waitingForHold ? 1.0f : 1.8f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * speedHz * Math.PI * 2.0);

        int fillColor   = withAlpha(baseColor, waitingForHold ? (0.06f + 0.12f * pulse) : (0.12f + 0.22f * pulse));
        int borderColor = withAlpha(baseColor, waitingForHold ? (0.35f + 0.40f * pulse) : (0.50f + 0.50f * pulse));
        int haloColor   = withAlpha(baseColor, waitingForHold ? (0.08f + 0.10f * pulse) : (0.14f + 0.18f * pulse));
        int gridColor   = withAlpha(baseColor, 0.22f * pulse);

        float boardLeft   = PlayfieldRenderer.OFFSET_X;
        float boardTop    = PlayfieldRenderer.TOP_PANEL;
        float boardRight  = boardLeft + PlayfieldRenderer.BOARD_W;
        float boardBottom = boardTop + PlayfieldRenderer.BOARD_H;
        float cellSize    = PlayfieldRenderer.BOARD_W / Board.COLS;

        float borderT = 2.0f + 1.5f * pulse;
        float haloPad = 2.0f + 2.5f * pulse;

        Set<HighlightCell> cellSet = new HashSet<>(cells);
        int minCol = Integer.MAX_VALUE;
        int maxCol = Integer.MIN_VALUE;
        int maxRow = Integer.MIN_VALUE;

        for (HighlightCell cell : cells) {
            float cx = boardLeft + cell.col() * cellSize;
            float cy = boardBottom - (cell.rowFromBottom() + 1) * cellSize;
            if (cy < boardTop - 0.5f || cy >= boardBottom) continue;

            ui.fillRect(cx, cy, cellSize, cellSize, fillColor);
            ui.strokeRect(cx + 2f, cy + 2f, cellSize - 4f, cellSize - 4f, 1.0f, gridColor);

            minCol = Math.min(minCol, cell.col());
            maxCol = Math.max(maxCol, cell.col());
            maxRow = Math.max(maxRow, cell.rowFromBottom());
        }

        for (HighlightCell cell : cells) {
            int r = cell.rowFromBottom();
            int c = cell.col();
            float cx = boardLeft + c * cellSize;
            float cy = boardBottom - (r + 1) * cellSize;
            if (cy < boardTop - 0.5f || cy >= boardBottom) continue;

            if (!cellSet.contains(new HighlightCell(r + 1, c))) {
                float hx = Math.max(boardLeft, cx - haloPad);
                float hx2 = Math.min(boardRight, cx + cellSize + haloPad);
                float hy = Math.max(boardTop, cy - haloPad);
                ui.fillRect(hx, hy, hx2 - hx, cy - hy, haloColor);
                ui.fillRect(cx, cy, cellSize, borderT, borderColor);
            }
            if (!cellSet.contains(new HighlightCell(r - 1, c))) {
                float hx = Math.max(boardLeft, cx - haloPad);
                float hx2 = Math.min(boardRight, cx + cellSize + haloPad);
                float hy2 = Math.min(boardBottom, cy + cellSize + haloPad);
                ui.fillRect(hx, cy + cellSize, hx2 - hx, hy2 - (cy + cellSize), haloColor);
                ui.fillRect(cx, cy + cellSize - borderT, cellSize, borderT, borderColor);
            }
            if (!cellSet.contains(new HighlightCell(r, c - 1))) {
                float hx = Math.max(boardLeft, cx - haloPad);
                ui.fillRect(hx, cy, cx - hx, cellSize, haloColor);
                ui.fillRect(cx, cy, borderT, cellSize, borderColor);
            }
            if (!cellSet.contains(new HighlightCell(r, c + 1))) {
                float hx2 = Math.min(boardRight, cx + cellSize + haloPad);
                ui.fillRect(cx + cellSize, cy, hx2 - (cx + cellSize), cellSize, haloColor);
                ui.fillRect(cx + cellSize - borderT, cy, borderT, cellSize, borderColor);
            }
        }

        // Compact floating pill clamped strictly inside the board width (wraps if needed)
        String rawLabel = tutorial.getHighlightLabel();
        if (rawLabel != null && !rawLabel.isEmpty() && minCol <= maxCol) {
            String label = resolveCompactTokens(rawLabel);
            float maxPillW = PlayfieldRenderer.BOARD_W - 12f;
            float maxTextW = maxPillW - 14f;
            float fontPx = fitFontSize(ui, label, 9.5f, MIN_FONT_PX, maxTextW);
            List<String> lines = wrapLines(ui, label, maxTextW, fontPx, 2);

            float widest = 0f;
            for (String line : lines) {
                widest = Math.max(widest, ui.measureTextWidth(line, fontPx));
            }
            float pillW = Math.min(maxPillW, widest + 14f);
            float lineStep = fontPx + 3f;
            float pillH = (lines.size() - 1) * lineStep + fontPx + 8f;

            float centerX = boardLeft + (minCol + maxCol + 1) * 0.5f * cellSize;
            float pillX = Math.clamp(centerX - pillW * 0.5f,
                    boardLeft + 4f, boardRight - pillW - 4f);
            float groupTopY = boardBottom - (maxRow + 1) * cellSize;
            float pillY = Math.clamp(groupTopY - pillH - 8f,
                    boardTop + 4f, boardBottom - pillH - 4f);

            ui.fillRect(pillX, pillY, pillW, pillH, 0x0A0F18E0);
            ui.strokeRect(pillX, pillY, pillW, pillH, 1.0f, borderColor);

            float ly = pillY + 4f;
            for (String line : lines) {
                ui.drawText(clipToWidth(ui, line, fontPx, maxTextW),
                        pillX + pillW * 0.5f, ly, fontPx, baseColor, Align.CENTER);
                ly += lineStep;
            }
        }
    }

    /* ========================== TOKEN & KEYBIND RESOLVERS ========================== */

    private String resolveCompactTokens(String text) {
        if (text == null || text.isEmpty() || !text.contains("{")) return (text == null) ? "" : text;
        Matcher m = TOKEN_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            KeyPair kp = resolveBoundKeyPair(m.group(1));
            String compact = !kp.keyboard().isEmpty()
                    ? kp.keyboard()
                    : (!kp.gamepad().isEmpty() ? kp.gamepad() : "UNBOUND");
            m.appendReplacement(sb, Matcher.quoteReplacement(compact));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private KeyPair resolveKeycapLines(String actionSegment) {
        Set<String> kbParts = new LinkedHashSet<>();
        Set<String> gpParts = new LinkedHashSet<>();
        Matcher m = TOKEN_PATTERN.matcher(actionSegment);
        boolean foundToken = false;

        while (m.find()) {
            foundToken = true;
            KeyPair kp = resolveBoundKeyPair(m.group(1));
            if (!kp.keyboard().isEmpty()) kbParts.add(kp.keyboard());
            if (!kp.gamepad().isEmpty()) gpParts.add(kp.gamepad());
        }

        if (!foundToken) {
            return new KeyPair(actionSegment.trim(), "");
        }
        return new KeyPair(String.join(", ", kbParts), String.join(", ", gpParts));
    }

    private KeyPair resolveBoundKeyPair(String actionName) {
        KeyBindingConfig cfg = (keyBindingSupplier != null) ? keyBindingSupplier.get() : null;
        if (cfg != null) {
            Map<String, String> map = cfg.toSerializableMap();
            if (!map.isEmpty()) {
                Set<String> kb = new LinkedHashSet<>();
                Set<String> gp = new LinkedHashSet<>();

                // 1. Direct entry ("LEFT" -> "A" or "A, LEFT")
                String direct = map.get(actionName);
                if (direct != null && !direct.isBlank()) {
                    addClassifiedKeys(direct, kb, gp, false);
                }

                // 2. Multi-slot entries ("LEFT:0", "LEFT:1", "LEFT:2")
                String prefix = actionName + ":";
                List<SlotEntry> slotted = new ArrayList<>();
                for (Map.Entry<String, String> entry : map.entrySet()) {
                    String k = entry.getKey();
                    String v = entry.getValue();
                    if (k == null || v == null || v.isBlank() || !k.startsWith(prefix)) continue;
                    try {
                        slotted.add(new SlotEntry(Integer.parseInt(k.substring(prefix.length())), v));
                    } catch (NumberFormatException ignored) {
                    }
                }
                slotted.sort(Comparator.comparingInt(SlotEntry::slot));
                for (SlotEntry se : slotted) {
                    addClassifiedKeys(se.value(), kb, gp, false);
                }

                // 3. Dedicated gamepad entry ("GP:LEFT")
                String gpEntry = map.get("GP:" + actionName);
                if (gpEntry != null && !gpEntry.isBlank()) {
                    addClassifiedKeys(gpEntry, kb, gp, true);
                }

                return new KeyPair(String.join(" / ", kb), String.join(" / ", gp));
            }
        }
        return new KeyPair(defaultKeyboardKeys(actionName), defaultGamepadKeys(actionName));
    }

    private static void addClassifiedKeys(String raw, Set<String> kb, Set<String> gp, boolean forceGp) {
        for (String part : raw.split(",")) {
            String upper = part.trim().toUpperCase(Locale.ROOT);
            if (upper.isEmpty() || "NONE".equals(upper) || "UNBOUND".equals(upper) || "UNKNOWN".equals(upper)) {
                continue;
            }
            boolean isGp = forceGp || upper.startsWith("GP_");
            String label = formatSingleKey(upper);
            if (!label.isEmpty()) {
                (isGp ? gp : kb).add(label);
            }
        }
    }

    private static String formatSingleKey(String k) {
        if (k.startsWith("ARROW_"))   k = k.substring(6);
        if (k.startsWith("KEY_"))     k = k.substring(4);
        if (k.startsWith("DIGIT"))    k = k.substring(5);
        if (k.startsWith("GP_DPAD_")) return "DPAD " + shortenDir(k.substring(8));
        if (k.startsWith("GP_LS_"))   return "LS " + shortenDir(k.substring(6));
        if (k.startsWith("GP_RS_"))   return "RS " + shortenDir(k.substring(6));
        if (k.startsWith("GP_"))      return k.substring(3).replace('_', ' ');

        return switch (k) {
            case "LEFT"                                   -> "L-ARR";
            case "RIGHT"                                  -> "R-ARR";
            case "UP"                                     -> "U-ARR";
            case "DOWN"                                   -> "D-ARR";
            case "SHIFT_LEFT", "LSHIFT", "LEFT_SHIFT"     -> "LSHIFT";
            case "SHIFT_RIGHT", "RSHIFT", "RIGHT_SHIFT"   -> "RSHIFT";
            case "CONTROL_LEFT", "LCTRL", "LEFT_CTRL"     -> "LCTRL";
            case "CONTROL_RIGHT", "RCTRL", "RIGHT_CTRL"   -> "RCTRL";
            case "ALT_LEFT", "LALT", "LEFT_ALT"           -> "LALT";
            case "ALT_RIGHT", "RALT", "RIGHT_ALT"         -> "RALT";
            case "RETURN"                                 -> "ENTER";
            case "BACKSPACE"                              -> "BKSP";
            case "ESCAPE"                                 -> "ESC";
            default                                       -> k;
        };
    }

    private static String shortenDir(String d) {
        return switch (d) {
            case "LEFT"  -> "L";
            case "RIGHT" -> "R";
            case "UP"    -> "U";
            case "DOWN"  -> "D";
            default      -> d;
        };
    }

    private static String defaultKeyboardKeys(String action) {
        return switch (action) {
            case "LEFT"       -> "A / L-ARR";
            case "RIGHT"      -> "D / R-ARR";
            case "SOFT_DROP"  -> "S / D-ARR";
            case "HARD_DROP"  -> "W / SPACE";
            case "ROTATE_CCW" -> "J / Z";
            case "ROTATE_CW"  -> "L / U-ARR";
            case "ROTATE_180" -> "K / X";
            case "HOLD"       -> "LSHIFT / C";
            default           -> action;
        };
    }

    private static String defaultGamepadKeys(String action) {
        return switch (action) {
            case "LEFT"       -> "DPAD L";
            case "RIGHT"      -> "DPAD R";
            case "SOFT_DROP"  -> "DPAD D";
            case "HARD_DROP"  -> "DPAD U";
            case "ROTATE_CCW" -> "B";
            case "ROTATE_CW"  -> "A";
            case "ROTATE_180" -> "Y";
            case "HOLD"       -> "LB";
            default           -> "";
        };
    }

    /* ========================== SAFE WRAPPING & CLIPPING ========================== */

    private float drawWrappedText(Sdl3UiRenderer ui, String text, float x, float y,
                                  float maxWidth, float fontSize, float lineHeight,
                                  int maxLines, int color) {
        List<String> lines = wrapLines(ui, text, maxWidth, fontSize, maxLines);
        float curY = y;
        for (String line : lines) {
            float f = fitFontSize(ui, line, fontSize, MIN_FONT_PX, maxWidth);
            ui.drawText(clipToWidth(ui, line, f, maxWidth), x, curY, f, color, Align.LEFT);
            curY += lineHeight;
        }
        return curY;
    }

    private List<String> wrapLines(Sdl3UiRenderer ui, String text, float maxWidth,
                                   float fontSize, int maxLines) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank() || maxLines <= 0) return result;

        String[] words = text.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        int idx = 0;

        while (idx < words.length) {
            String word = words[idx];
            if (line.isEmpty()) {
                line.append(clipToWidth(ui, word, fontSize, maxWidth));
                idx++;
                continue;
            }
            String candidate = line + " " + word;
            if (ui.measureTextWidth(candidate, fontSize) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                idx++;
            } else if (result.size() + 1 < maxLines) {
                result.add(line.toString());
                line.setLength(0);
            } else {
                // Final line is full: truncate cleanly instead of overflowing the box
                result.add(clipToWidth(ui, line + "..", fontSize, maxWidth));
                return result;
            }
        }
        if (!line.isEmpty()) {
            result.add(clipToWidth(ui, line.toString(), fontSize, maxWidth));
        }
        return result;
    }

    private static String clipToWidth(Sdl3UiRenderer ui, String text, float fontSize, float maxWidth) {
        if (text == null || text.isEmpty() || ui.measureTextWidth(text, fontSize) <= maxWidth) {
            return (text == null) ? "" : text;
        }
        String ell = "..";
        float ellW = ui.measureTextWidth(ell, fontSize);
        if (ellW >= maxWidth) return "";
        int end = text.length();
        while (end > 0 && ui.measureTextWidth(text.substring(0, end), fontSize) + ellW > maxWidth) {
            end--;
        }
        return text.substring(0, end).trim() + ell;
    }

    protected static int withAlpha(int rgba, float alpha) {
        int a = Math.clamp(Math.round(alpha * 255f), 0, 255);
        return (rgba & 0xFFFFFF00) | a;
    }
}