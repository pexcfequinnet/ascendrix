package org.example.ascendrix.view.scene;

import org.example.ascendrix.controller.StorageController;
import org.example.ascendrix.model.input.GameKey;
import org.example.ascendrix.model.input.KeyBindingConfig;
import org.example.ascendrix.model.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.view.audio.AudioManager;
import org.example.ascendrix.view.audio.SoundEffect;
import org.example.ascendrix.view.render.Sdl3UiRenderer;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public final class KeyConfigScreen implements Screen {

    private static final int ACCENT_ORANGE = 0xFB923CFF;
    private static final int LISTENING_BG  = 0x7C2D12FF;

    private final KeyBindingConfig bindingConfig;
    private final StorageController storageController;
    private final AudioManager audioManager;
    private final Runnable onBackRequested;

    private final InputAction[] actions = InputAction.values();
    private final int itemsPerColumn = (int) Math.ceil(actions.length / 2.0);

    private InputAction listeningAction = null;
    private int focusedIndex = 0; // 0 .. actions.length - 1, actions.length = RESET, actions.length + 1 = SAVE & RETURN
    private float mouseX = -1f;
    private float mouseY = -1f;
    private long animTimeNs = 0L;

    // Cached layout rects in virtual 1280x720 space
    private final float[] rowX = new float[actions.length];
    private final float[] rowY = new float[actions.length];
    private float rowW, rowH;
    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private float backBtnX, backBtnY, backBtnW, backBtnH;

    public KeyConfigScreen(ScreenRouter router) {
        this(
                router.getKeyBindingConfig(),
                router.getStorageController(),
                router.getAudioManager(),
                router::showMenu
        );
    }

    public KeyConfigScreen(KeyBindingConfig bindingConfig,
                           StorageController storageController,
                           AudioManager audioManager,
                           Runnable onBackRequested) {
        this.bindingConfig = bindingConfig;
        this.storageController = storageController;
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

        float panelW = 940f;
        float panelH = 590f;
        float panelX = (vw - panelW) * 0.5f;
        float panelY = (vh - panelH) * 0.5f;

        // Outer Frame + Orange Accent Top Bar
        ui.fillRect(panelX, panelY, panelW, panelH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, panelY, panelW, panelH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(panelX, panelY, panelW, 5f, ACCENT_ORANGE);

        float cx = vw * 0.5f;

        // Header & Subtitle
        ui.drawText("KEYBIND CONFIGURATION", cx, panelY + 28f, 32f, ACCENT_ORANGE, Align.CENTER);
        String subtitle = isListening()
                ? "PRESS ANY KEY TO BIND  [" + formatActionName(listeningAction) + "]   (ESC TO CANCEL)"
                : "SELECT AN ACTION TO REBIND  ·  ESC TO SAVE & RETURN";
        int subColor = isListening() ? Sdl3UiRenderer.ACCENT_GOLD : Sdl3UiRenderer.TEXT_SECONDARY;
        drawFittedText(ui, subtitle, cx, panelY + 70f, panelW - 84f, 14f, subColor, Align.CENTER);

        // Two-Column Action Grid
        float colGap = 36f;
        float innerPadX = 42f;
        rowW = (panelW - innerPadX * 2f - colGap) * 0.5f;
        rowH = 54f;
        float rowGapY = 14f;
        float gridStartY = panelY + 114f;

        boolean pulse = ((animTimeNs / 320_000_000L) % 2L) == 0L;

        for (int i = 0; i < actions.length; i++) {
            int col = i / itemsPerColumn;
            int row = i % itemsPerColumn;

            float rx = panelX + innerPadX + col * (rowW + colGap);
            float ry = gridStartY + row * (rowH + rowGapY);
            rowX[i] = rx;
            rowY[i] = ry;

            InputAction action = actions[i];
            boolean listening = (listeningAction == action);
            boolean hovered = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, rx, ry, rowW, rowH);
            boolean focused = (focusedIndex == i);

            // Row Card
            int rowBg = listening ? LISTENING_BG
                    : (hovered || focused ? Sdl3UiRenderer.CARD_ELEVATED : 0x0F131CFF);
            int rowBorder = listening ? ACCENT_ORANGE
                    : (focused ? Sdl3UiRenderer.BORDER_FOCUS : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.fillRect(rx, ry, rowW, rowH, rowBg);
            ui.strokeRect(rx, ry, rowW, rowH, (listening || focused) ? 2.0f : 1.0f, rowBorder);

            // Keycap Badge Geometry (Right)
            float badgeW = 164f;
            float badgeH = 36f;
            float badgeX = rx + rowW - badgeW - 12f;
            float badgeY = ry + (rowH - badgeH) * 0.5f;

            // Action Label (Left, clamped before badgeX)
            float maxActionW = Math.max(40f, (badgeX - rx) - 28f);
            drawFittedText(ui, formatActionName(action), rx + 18f, ry + rowH * 0.5f,
                    maxActionW, 16f, Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

            // Keycap Badge Render
            int badgeBg = listening ? (pulse ? ACCENT_ORANGE : 0xEA580CFF) : 0x1E293BFF;
            int badgeTextColor = listening ? 0x090C10FF : Sdl3UiRenderer.ACCENT_CYAN;
            String keyText = listening ? "PRESS KEY..." : formatKeyName(bindingConfig.getKeyForAction(action));

            ui.fillRect(badgeX, badgeY, badgeW, badgeH, badgeBg);
            ui.strokeRect(badgeX, badgeY, badgeW, badgeH, 1.0f,
                    listening ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE);
            drawFittedText(ui, keyText, badgeX + badgeW * 0.5f, badgeY + badgeH * 0.5f,
                    badgeW - 16f, 14f, badgeTextColor, Align.CENTER);
        }

        // Bottom Action Bar
        float btnY = panelY + panelH - 76f;
        resetBtnW = 220f;
        resetBtnH = 48f;
        backBtnW = 250f;
        backBtnH = 48f;
        float btnGap = 24f;
        float totalBtnW = resetBtnW + btnGap + backBtnW;
        resetBtnX = cx - totalBtnW * 0.5f;
        resetBtnY = btnY;
        backBtnX = resetBtnX + resetBtnW + btnGap;
        backBtnY = btnY;

        boolean hoverReset = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH);
        boolean hoverBack = !isListening() && Sdl3UiRenderer.hitTest(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);

        drawFittedButton(ui, "RESET DEFAULTS", resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                0x334155FF, hoverReset, focusedIndex == actions.length, 15f);
        drawFittedButton(ui, "SAVE & RETURN", backBtnX, backBtnY, backBtnW, backBtnH,
                0xC2410CFF, hoverBack, focusedIndex == actions.length + 1, 15f);
    }

    /* ========================== INPUT & REBINDING ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == GameKey.UNKNOWN) return;

        if (isListening()) {
            if (key != GameKey.ESCAPE) {
                bindingConfig.bind(listeningAction, key);
                playUiClick();
            }
            listeningAction = null;
            return;
        }

        int resetIdx = actions.length;
        int backIdx = actions.length + 1;

        switch (key) {
            case ESCAPE -> exitScreen();
            case UP, W -> {
                if (focusedIndex >= resetIdx) {
                    focusedIndex = itemsPerColumn - 1;
                } else {
                    int col = focusedIndex / itemsPerColumn;
                    int row = focusedIndex % itemsPerColumn;
                    row = (row - 1 + itemsPerColumn) % itemsPerColumn;
                    int next = col * itemsPerColumn + row;
                    focusedIndex = Math.min(next, actions.length - 1);
                }
                playUiClick();
            }
            case DOWN, S -> {
                if (focusedIndex >= resetIdx) {
                    focusedIndex = 0;
                } else {
                    int col = focusedIndex / itemsPerColumn;
                    int row = focusedIndex % itemsPerColumn;
                    if (row + 1 >= itemsPerColumn || col * itemsPerColumn + row + 1 >= actions.length) {
                        focusedIndex = (col == 0) ? resetIdx : backIdx;
                    } else {
                        focusedIndex = col * itemsPerColumn + row + 1;
                    }
                }
                playUiClick();
            }
            case LEFT, RIGHT, TAB -> {
                if (focusedIndex == resetIdx) {
                    focusedIndex = backIdx;
                } else if (focusedIndex == backIdx) {
                    focusedIndex = resetIdx;
                } else {
                    int col = focusedIndex / itemsPerColumn;
                    int row = focusedIndex % itemsPerColumn;
                    int targetCol = 1 - col;
                    int target = targetCol * itemsPerColumn + row;
                    focusedIndex = Math.min(target, actions.length - 1);
                }
                playUiClick();
            }
            case ENTER, SPACE -> activateFocusedItem();
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
        if (isListening()) return;

        for (int i = 0; i < actions.length; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, rowX[i], rowY[i], rowW, rowH)) {
                focusedIndex = i;
                return;
            }
        }
        if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            focusedIndex = actions.length;
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            focusedIndex = actions.length + 1;
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        if (isListening()) {
            // Clicking outside cancels active key capture
            listeningAction = null;
            return;
        }

        for (int i = 0; i < actions.length; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, rowX[i], rowY[i], rowW, rowH)) {
                focusedIndex = i;
                startListening(actions[i]);
                return;
            }
        }

        if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            resetDefaults();
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            exitScreen();
        }
    }

    private void activateFocusedItem() {
        if (focusedIndex < actions.length) {
            startListening(actions[focusedIndex]);
        } else if (focusedIndex == actions.length) {
            resetDefaults();
        } else {
            exitScreen();
        }
    }

    private void startListening(InputAction action) {
        listeningAction = action;
        playUiClick();
    }

    private void resetDefaults() {
        listeningAction = null;
        bindingConfig.resetToDefaults();
        playUiClick();
    }

    private void exitScreen() {
        listeningAction = null;
        playUiClick();
        if (storageController != null) {
            storageController.saveKeybinds(bindingConfig);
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
        String name = key.name();
        return name.startsWith("DIGIT") ? name.substring(5) : name;
    }

    public boolean isListening() {
        return listeningAction != null;
    }

    private static void drawFittedText(Sdl3UiRenderer ui,
                                       String text,
                                       float vx,
                                       float centerY,
                                       float maxWidth,
                                       float maxFontPx,
                                       int rgba,
                                       Align align) {
        float rawW = ui.measureTextWidth(text, maxFontPx);
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(9f, maxFontPx * (maxWidth / rawW));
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