package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.core.input.GameKey;
import org.example.ascendrix.core.input.KeyBindingConfig;
import org.example.ascendrix.core.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public final class KeyConfigScreen implements Screen {

    private static final int ACCENT_ORANGE = 0xFB923CFF;
    private static final int LISTENING_BG  = 0x7C2D12FF;
    private static final int SLOTS         = KeyBindingConfig.MAX_SLOTS; // 3

    private final KeyBindingConfig bindingConfig;
    private final StorageAdapter storageAdapter;
    private final AudioManager audioManager;
    private final Runnable onBackRequested;

    private final InputAction[] actions = InputAction.values();
    private final int itemsPerColumn = (int) Math.ceil(actions.length / 2.0);

    private InputAction listeningAction = null;
    private int listeningSlot = -1;

    // 0 .. (actions.length * SLOTS - 1) = action/slot badges
    // actions.length * SLOTS = RESET DEFAULTS, +1 = SAVE & RETURN
    private int focusedIndex = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;
    private long animTimeNs = 0L;

    // Cached badge rects in virtual 1280x720 space
    private final float[][] badgeX = new float[actions.length][SLOTS];
    private final float[][] badgeY = new float[actions.length][SLOTS];
    private float badgeW, badgeH;
    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private float backBtnX, backBtnY, backBtnW, backBtnH;

    public KeyConfigScreen(KeyBindingConfig bindingConfig,
                           StorageAdapter storageAdapter,
                           AudioManager audioManager,
                           Runnable onBackRequested) {
        this.bindingConfig = bindingConfig;
        this.storageAdapter = storageAdapter;
        this.audioManager = audioManager;
        this.onBackRequested = onBackRequested;
    }

    @Override
    public void update(long dtNs) {
        animTimeNs += dtNs;
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;

        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        float panelW = 1140f;
        float panelH = 610f;
        float panelX = (vw - panelW) * 0.5f;
        float panelY = (vh - panelH) * 0.5f;

        // Outer Frame + Orange Accent Top Bar
        ui.fillRect(panelX, panelY, panelW, panelH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, panelY, panelW, panelH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(panelX, panelY, panelW, 5f, ACCENT_ORANGE);

        float cx = vw * 0.5f;

        // Header & Subtitle
        ui.drawText("KEYBIND CONFIGURATION", cx, panelY + 24f, 32f, ACCENT_ORANGE, Align.CENTER);
        String subtitle = isListening()
                ? "PRESS ANY KEY OR CONTROLLER INPUT FOR  [" + formatActionName(listeningAction)
                + " · SLOT " + (listeningSlot + 1) + "]   (ESC TO CANCEL)"
                : "CLICK OR SELECT A SLOT TO REBIND  ·  RIGHT-CLICK / DEL TO CLEAR  ·  ESC TO SAVE & RETURN";
        int subColor = isListening() ? Sdl3UiRenderer.ACCENT_GOLD : Sdl3UiRenderer.TEXT_SECONDARY;
        drawFittedText(ui, subtitle, cx, panelY + 64f, panelW - 72f, 13.5f, subColor, Align.CENTER);

        // Two-Column Action Grid
        float colGap = 28f;
        float innerPadX = 32f;
        float rowW = (panelW - innerPadX * 2f - colGap) * 0.5f;
        float rowH = 54f;
        float rowGapY = 14f;
        float gridStartY = panelY + 118f;

        // Slot badge geometry inside each row
        float slotGap = 6f;
        float rightPad = 10f;
        badgeW = 108f;
        badgeH = 36f;
        float totalBadgesW = SLOTS * badgeW + (SLOTS - 1) * slotGap;

        // Column Slot Headers (PRIMARY / SECONDARY / PAD)
        String[] slotLabels = {"SLOT 1", "SLOT 2", "PAD / 3"};
        for (int col = 0; col < 2; col++) {
            float rx = panelX + innerPadX + col * (rowW + colGap);
            float firstBadgeX = rx + rowW - rightPad - totalBadgesW;
            for (int s = 0; s < SLOTS; s++) {
                float bx = firstBadgeX + s * (badgeW + slotGap);
                drawFittedText(ui, slotLabels[s], bx + badgeW * 0.5f, gridStartY - 14f,
                        badgeW - 4f, 11f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            }
        }

        boolean pulse = ((animTimeNs / 320_000_000L) % 2L) == 0L;

        for (int i = 0; i < actions.length; i++) {
            int col = i / itemsPerColumn;
            int row = i % itemsPerColumn;

            float rx = panelX + innerPadX + col * (rowW + colGap);
            float ry = gridStartY + row * (rowH + rowGapY);

            InputAction action = actions[i];
            boolean rowListening = (listeningAction == action);
            boolean rowHasFocus = (focusedIndex < actions.length * SLOTS) && (focusedIndex / SLOTS == i);

            // Row Card
            int rowBg = rowListening ? 0x2A1810FF
                    : (rowHasFocus ? Sdl3UiRenderer.CARD_ELEVATED : 0x0F131CFF);
            int rowBorder = rowListening ? ACCENT_ORANGE
                    : (rowHasFocus ? Sdl3UiRenderer.BORDER_FOCUS : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.fillRect(rx, ry, rowW, rowH, rowBg);
            ui.strokeRect(rx, ry, rowW, rowH, (rowListening || rowHasFocus) ? 1.5f : 1.0f, rowBorder);

            float firstBadgeX = rx + rowW - rightPad - totalBadgesW;

            // Action Label (Left, clamped before first badge)
            float maxActionW = Math.max(40f, (firstBadgeX - rx) - 22f);
            drawFittedText(ui, formatActionName(action), rx + 14f, ry + rowH * 0.5f,
                    maxActionW, 15f, Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

            // Render the 3 Slot Badges
            for (int s = 0; s < SLOTS; s++) {
                float bx = firstBadgeX + s * (badgeW + slotGap);
                float by = ry + (rowH - badgeH) * 0.5f;
                badgeX[i][s] = bx;
                badgeY[i][s] = by;

                int flatIdx = i * SLOTS + s;
                boolean slotListening = (listeningAction == action && listeningSlot == s);
                boolean slotHovered = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, bx, by, badgeW, badgeH);
                boolean slotFocused = (focusedIndex == flatIdx);

                GameKey boundKey = bindingConfig.getKeyForAction(action, s);
                boolean isUnbound = (boundKey == null || boundKey == GameKey.UNKNOWN);

                int badgeBg;
                if (slotListening) {
                    badgeBg = pulse ? ACCENT_ORANGE : 0xEA580CFF;
                } else if (slotHovered || slotFocused) {
                    badgeBg = 0x2D3B52FF;
                } else {
                    badgeBg = 0x1A2232FF;
                }

                int badgeTextColor;
                if (slotListening) {
                    badgeTextColor = 0x090C10FF;
                } else if (isUnbound) {
                    badgeTextColor = 0x64748BFF;
                } else if (boundKey.isGamepad()) {
                    badgeTextColor = Sdl3UiRenderer.ACCENT_GOLD;
                } else {
                    badgeTextColor = Sdl3UiRenderer.ACCENT_CYAN;
                }

                int badgeBorder = slotListening ? Sdl3UiRenderer.TEXT_PRIMARY
                        : ((slotFocused || slotHovered) ? ACCENT_ORANGE : Sdl3UiRenderer.BORDER_SUBTLE);

                String keyText = slotListening ? "PRESS..." : formatKeyName(boundKey);

                ui.fillRect(bx, by, badgeW, badgeH, badgeBg);
                ui.strokeRect(bx, by, badgeW, badgeH, (slotListening || slotFocused) ? 1.75f : 1.0f, badgeBorder);
                drawFittedText(ui, keyText, bx + badgeW * 0.5f, by + badgeH * 0.5f,
                        badgeW - 10f, 12.5f, badgeTextColor, Align.CENTER);
            }
        }

        // Bottom Action Bar
        int resetIdx = actions.length * SLOTS;
        int backIdx = resetIdx + 1;

        float btnY = panelY + panelH - 72f;
        resetBtnW = 220f;
        resetBtnH = 46f;
        backBtnW = 250f;
        backBtnH = 46f;
        float btnGap = 24f;
        float totalBtnW = resetBtnW + btnGap + backBtnW;
        resetBtnX = cx - totalBtnW * 0.5f;
        resetBtnY = btnY;
        backBtnX = resetBtnX + resetBtnW + btnGap;
        backBtnY = btnY;

        boolean hoverReset = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH);
        boolean hoverBack = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);

        drawFittedButton(ui, "RESET DEFAULTS", resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                0x334155FF, hoverReset, focusedIndex == resetIdx, 15f);
        drawFittedButton(ui, "SAVE & RETURN", backBtnX, backBtnY, backBtnW, backBtnH,
                0xC2410CFF, hoverBack, focusedIndex == backIdx, 15f);
    }

    /* ========================== INPUT & REBINDING ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == GameKey.UNKNOWN) return;

        if (isListening()) {
            if (key != GameKey.ESCAPE) {
                bindingConfig.bind(listeningAction, listeningSlot, key);
                playUiClick();
            }
            listeningAction = null;
            listeningSlot = -1;
            return;
        }

        int totalSlots = actions.length * SLOTS;
        int resetIdx = totalSlots;
        int backIdx = totalSlots + 1;

        switch (key) {
            case ESCAPE, GP_B -> exitScreen();
            case BACKSPACE, DELETE -> {
                if (focusedIndex < totalSlots) {
                    int actionIdx = focusedIndex / SLOTS;
                    int slot = focusedIndex % SLOTS;
                    bindingConfig.unbind(actions[actionIdx], slot);
                    playUiClick();
                }
            }
            case UP, W, GP_DPAD_UP, GP_LS_UP -> {
                if (focusedIndex >= resetIdx) {
                    int col = (focusedIndex == resetIdx) ? 0 : 1;
                    int lastRow = Math.min(itemsPerColumn - 1, actions.length - 1 - col * itemsPerColumn);
                    int actionIdx = col * itemsPerColumn + Math.max(0, lastRow);
                    focusedIndex = actionIdx * SLOTS;
                } else {
                    int actionIdx = focusedIndex / SLOTS;
                    int slot = focusedIndex % SLOTS;
                    int col = actionIdx / itemsPerColumn;
                    int row = actionIdx % itemsPerColumn;
                    row = (row - 1 + itemsPerColumn) % itemsPerColumn;
                    int nextAction = Math.min(col * itemsPerColumn + row, actions.length - 1);
                    focusedIndex = nextAction * SLOTS + slot;
                }
                playUiClick();
            }
            case DOWN, S, GP_DPAD_DOWN, GP_LS_DOWN -> {
                if (focusedIndex >= resetIdx) {
                    focusedIndex = 0;
                } else {
                    int actionIdx = focusedIndex / SLOTS;
                    int slot = focusedIndex % SLOTS;
                    int col = actionIdx / itemsPerColumn;
                    int row = actionIdx % itemsPerColumn;
                    if (row + 1 >= itemsPerColumn || col * itemsPerColumn + row + 1 >= actions.length) {
                        focusedIndex = (col == 0) ? resetIdx : backIdx;
                    } else {
                        focusedIndex = (col * itemsPerColumn + row + 1) * SLOTS + slot;
                    }
                }
                playUiClick();
            }
            case LEFT, A, GP_DPAD_LEFT, GP_LS_LEFT -> {
                if (focusedIndex == resetIdx) {
                    focusedIndex = backIdx;
                } else if (focusedIndex == backIdx) {
                    focusedIndex = resetIdx;
                } else {
                    int actionIdx = focusedIndex / SLOTS;
                    int slot = focusedIndex % SLOTS;
                    int col = actionIdx / itemsPerColumn;
                    int row = actionIdx % itemsPerColumn;
                    if (slot > 0) {
                        focusedIndex = actionIdx * SLOTS + (slot - 1);
                    } else {
                        int targetCol = 1 - col;
                        int targetAction = Math.min(targetCol * itemsPerColumn + row, actions.length - 1);
                        focusedIndex = targetAction * SLOTS + (SLOTS - 1);
                    }
                }
                playUiClick();
            }
            case RIGHT, D, TAB, GP_DPAD_RIGHT, GP_LS_RIGHT -> {
                if (focusedIndex == resetIdx) {
                    focusedIndex = backIdx;
                } else if (focusedIndex == backIdx) {
                    focusedIndex = resetIdx;
                } else {
                    int actionIdx = focusedIndex / SLOTS;
                    int slot = focusedIndex % SLOTS;
                    int col = actionIdx / itemsPerColumn;
                    int row = actionIdx % itemsPerColumn;
                    if (slot + 1 < SLOTS) {
                        focusedIndex = actionIdx * SLOTS + (slot + 1);
                    } else {
                        int targetCol = 1 - col;
                        int targetAction = Math.min(targetCol * itemsPerColumn + row, actions.length - 1);
                        focusedIndex = targetAction * SLOTS;
                    }
                }
                playUiClick();
            }
            case ENTER, SPACE, GP_A -> activateFocusedItem();
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
        if (isListening()) return;

        for (int i = 0; i < actions.length; i++) {
            for (int s = 0; s < SLOTS; s++) {
                if (Sdl3UiRenderer.hitTest(vx, vy, badgeX[i][s], badgeY[i][s], badgeW, badgeH)) {
                    focusedIndex = i * SLOTS + s;
                    return;
                }
            }
        }

        int resetIdx = actions.length * SLOTS;
        if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            focusedIndex = resetIdx;
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            focusedIndex = resetIdx + 1;
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (isListening()) {
            // Clicking anywhere cancels active input capture
            listeningAction = null;
            listeningSlot = -1;
            return;
        }

        for (int i = 0; i < actions.length; i++) {
            for (int s = 0; s < SLOTS; s++) {
                if (Sdl3UiRenderer.hitTest(vx, vy, badgeX[i][s], badgeY[i][s], badgeW, badgeH)) {
                    focusedIndex = i * SLOTS + s;
                    if (button == 1) {
                        startListening(actions[i], s);
                    } else if (button == 3) {
                        // Right-click clears this binding slot
                        bindingConfig.unbind(actions[i], s);
                        playUiClick();
                    }
                    return;
                }
            }
        }

        if (button != 1) return;

        if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            resetDefaults();
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            exitScreen();
        }
    }

    private void activateFocusedItem() {
        int totalSlots = actions.length * SLOTS;
        if (focusedIndex < totalSlots) {
            startListening(actions[focusedIndex / SLOTS], focusedIndex % SLOTS);
        } else if (focusedIndex == totalSlots) {
            resetDefaults();
        } else {
            exitScreen();
        }
    }

    private void startListening(InputAction action, int slot) {
        listeningAction = action;
        listeningSlot = slot;
        playUiClick();
    }

    private void resetDefaults() {
        listeningAction = null;
        listeningSlot = -1;
        bindingConfig.resetToDefaults();
        playUiClick();
    }

    private void exitScreen() {
        listeningAction = null;
        listeningSlot = -1;
        playUiClick();
        if (storageAdapter != null) {
            storageAdapter.saveKeybinds(bindingConfig);
        }
        if (onBackRequested != null) {
            onBackRequested.run();
        }
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }

    private static String formatActionName(InputAction action) {
        return action.name().replace('_', ' ');
    }

    private static String formatKeyName(GameKey key) {
        if (key == null || key == GameKey.UNKNOWN) return "NONE";
        return switch (key) {
            case LEFT_BRACKET -> "[";
            case RIGHT_BRACKET -> "]";
            case BACKSLASH -> "\\";
            case SEMICOLON -> ";";
            case QUOTE -> "'";
            case GRAVE -> "`";
            case COMMA -> ",";
            case PERIOD -> ".";
            case SLASH -> "/";
            case BACKSPACE -> "BKSP";
            case PAGE_UP -> "PG UP";
            case PAGE_DOWN -> "PG DN";
            case CAPS_LOCK -> "CAPS";
            case PRINT_SCREEN -> "PRTSC";
            case SCROLL_LOCK -> "SCRLK";
            default -> key.getDisplayLabel();
        };
    }

    public boolean isListening() {
        return listeningAction != null && listeningSlot >= 0;
    }

    private static void drawFittedText(Sdl3UiRenderer ui,
                                       String text,
                                       float vx,
                                       float centerY,
                                       float maxWidth,
                                       float maxFontPx,
                                       int rgba,
                                       Align align) {
        if (text == null || text.isEmpty()) return;
        // Guard against both proportional measureTextWidth and 1:1 SDL_RenderDebugText glyph width
        float measuredW = ui.measureTextWidth(text, maxFontPx);
        float debugGlyphW = text.length() * maxFontPx;
        float rawW = Math.max(measuredW, debugGlyphW);

        float fontPx = (rawW <= maxWidth)
                ? maxFontPx
                : Math.max(5.5f, maxFontPx * (maxWidth / rawW));
        ui.drawText(text, vx, centerY - fontPx * 0.5f, fontPx, rgba, align);
    }

    private static void drawFittedButton(Sdl3UiRenderer ui,
                                         String label,
                                         float vx,
                                         float vy,
                                         float vw,
                                         float vh,
                                         int fillRgba,
                                         boolean hovered,
                                         boolean focused,
                                         float maxFontPx) {
        int bg = hovered ? Sdl3UiRenderer.brighten(fillRgba, 0.14f) : fillRgba;
        ui.fillRect(vx, vy, vw, vh, bg);
        int border = (focused || hovered) ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE;
        ui.strokeRect(vx, vy, vw, vh, focused ? 2.0f : 1.0f, border);

        drawFittedText(ui, label, vx + vw * 0.5f, vy + vh * 0.5f,
                Math.max(10f, vw - 24f), maxFontPx, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }
}