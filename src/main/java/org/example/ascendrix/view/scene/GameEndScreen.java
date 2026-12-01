package org.example.ascendrix.view.scene;

import org.example.ascendrix.controller.StorageController;
import org.example.ascendrix.model.input.GameKey;
import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.progression.PlayerProfile;
import org.example.ascendrix.model.state.GameSession.GameResult;
import org.example.ascendrix.view.render.BaseHUDRenderer;
import org.example.ascendrix.view.render.Sdl3UiRenderer;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public final class GameEndScreen implements Screen {

    private static final int MAX_NAME_LENGTH = 8;
    private static final String DEFAULT_NAME = "STACKER";

    private final ScreenRouter router;
    private final PlayerProfile playerProfile;
    private final StorageController storageController;
    private final GameMode mode;
    private final boolean isClear;
    private final String displayValue;
    private final long sortValue;
    private final long elapsedMs;
    private final boolean isSprintFail;

    private final StringBuilder nameBuffer = new StringBuilder();
    private boolean submitted = false;
    private int focusedButton = 0; // Sprint DNF: 0 = RETRY, 1 = BACK
    private float mouseX = -1f;
    private float mouseY = -1f;
    private long animTimeNs = 0L;

    // Cached layout rects for mouse hit-testing (in virtual 1280x720 space)
    private float primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH;
    private float secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH;

    public GameEndScreen(ScreenRouter router,
                         PlayerProfile playerProfile,
                         StorageController storageController,
                         GameMode mode,
                         boolean isClear,
                         GameResult result) {
        this(
                router,
                playerProfile,
                storageController,
                mode,
                isClear,
                (result != null) ? result.displayText() : "",
                (result != null) ? result.asSortValue() : 0L,
                (result != null) ? result.elapsedMs() : 0L
        );
    }

    public GameEndScreen(ScreenRouter router,
                         PlayerProfile playerProfile,
                         StorageController storageController,
                         GameMode mode,
                         boolean isClear,
                         String displayValue,
                         long sortValue) {
        this(router, playerProfile, storageController, mode, isClear, displayValue, sortValue, 0L);
    }

    public GameEndScreen(ScreenRouter router,
                         PlayerProfile playerProfile,
                         StorageController storageController,
                         GameMode mode,
                         boolean isClear,
                         String displayValue,
                         long sortValue,
                         long elapsedMs) {
        this.router = router;
        this.playerProfile = playerProfile;
        this.storageController = storageController;
        this.mode = mode;
        this.isClear = isClear;
        this.displayValue = displayValue;
        this.sortValue = sortValue;
        this.elapsedMs = elapsedMs;
        this.isSprintFail = (mode == GameMode.SPRINT && !isClear);
    }

    @Override
    public void update(long dtNs) {
        animTimeNs += dtNs;
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;

        // Edge-to-edge physical window background (no black bars on ultrawide / 4:3 / fullscreen)
        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        float cardW = 560f;
        float cardH = isSprintFail ? 390f : 470f;
        float cardX = (vw - cardW) * 0.5f;
        float cardY = (vh - cardH) * 0.5f;
        float maxCardTextW = cardW - 48f;

        int statusColor = isClear ? Sdl3UiRenderer.ACCENT_GREEN : Sdl3UiRenderer.ACCENT_RED;

        // Main Summary Card + Top Status Accent Bar
        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(cardX, cardY, cardW, 5f, statusColor);

        float cx = vw * 0.5f;
        float y = cardY + 34f;

        // Mode Tag
        ui.drawText(mode.name().replace('_', ' '), cx, y, 14f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        y += 28f;

        // Status Header (auto-fitted inside card bounds)
        String title = isClear ? "GAME CLEAR!" : "GAME OVER";
        float titleFont = fitFontSize(ui, title, 32f, 18f, maxCardTextW);
        ui.drawText(title, cx, y + (32f - titleFont) * 0.5f, titleFont, statusColor, Align.CENTER);
        y += 58f;

        // Result Stat Panel
        float statBoxW = cardW - 72f;
        float statBoxH = 88f;
        float statBoxX = cardX + 36f;
        float maxStatTextW = statBoxW - 32f;
        ui.fillRect(statBoxX, y, statBoxW, statBoxH, Sdl3UiRenderer.CARD_ELEVATED);
        ui.strokeRect(statBoxX, y, statBoxW, statBoxH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

        String formattedTime = BaseHUDRenderer.formatTime(elapsedMs);
        if (isSprintFail) {
            ui.drawText("DNF", cx, y + 16f, 28f, Sdl3UiRenderer.ACCENT_RED, Align.CENTER);
            ui.drawText("ELAPSED  " + formattedTime, cx, y + 54f, 15f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        } else if (mode == GameMode.SPRINT || displayValue == null || displayValue.isBlank()) {
            ui.drawText("CLEAR TIME", cx, y + 14f, 13f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
            ui.drawText(formattedTime, cx, y + 36f, 30f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
        } else {
            float valFont = fitFontSize(ui, displayValue, 28f, 14f, maxStatTextW);
            ui.drawText(displayValue, cx, y + 15f + (28f - valFont) * 0.5f, valFont,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
            ui.drawText("TIME  " + formattedTime, cx, y + 53f, 15f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        }
        y += statBoxH + 34f;

        if (isSprintFail) {
            String hint = "Clear 40 lines to record a leaderboard time.";
            float hintFont = fitFontSize(ui, hint, 13f, 10f, maxCardTextW);
            ui.drawText(hint, cx, y, hintFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            y += 46f;

            primaryBtnW = 175f;
            primaryBtnH = 46f;
            secondaryBtnW = 175f;
            secondaryBtnH = 46f;
            float gap = 20f;
            primaryBtnX = cx - primaryBtnW - gap * 0.5f;
            primaryBtnY = y;
            secondaryBtnX = cx + gap * 0.5f;
            secondaryBtnY = y;

            boolean hoverRetry = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            boolean hoverBack = Sdl3UiRenderer.hitTest(mouseX, mouseY, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH);

            ui.drawButton("RETRY", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    Sdl3UiRenderer.ACCENT_CYAN, hoverRetry, focusedButton == 0);
            ui.drawButton("BACK", secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH,
                    0x334155FF, hoverBack, focusedButton == 1);
        } else {
            ui.drawText("ENTER INITIALS / NAME", cx, y, 14f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            y += 28f;

            // 8-Character Arcade Slot Box
            float slotW = 42f;
            float slotH = 52f;
            float slotGap = 6f;
            float totalSlotsW = MAX_NAME_LENGTH * slotW + (MAX_NAME_LENGTH - 1) * slotGap;
            float startSlotX = cx - totalSlotsW * 0.5f;
            boolean cursorBlink = ((animTimeNs / 450_000_000L) % 2L) == 0L;

            for (int i = 0; i < MAX_NAME_LENGTH; i++) {
                float sx = startSlotX + i * (slotW + slotGap);
                boolean isCursor = (i == nameBuffer.length());
                ui.fillRect(sx, y, slotW, slotH, 0x090C10FF);
                ui.strokeRect(sx, y, slotW, slotH, isCursor ? 2.0f : 1.0f,
                        isCursor ? Sdl3UiRenderer.ACCENT_CYAN : Sdl3UiRenderer.BORDER_SUBTLE);

                if (i < nameBuffer.length()) {
                    String ch = String.valueOf(nameBuffer.charAt(i));
                    ui.drawText(ch, sx + slotW * 0.5f, y + 12f, 26f, 0x00FFCCFF, Align.CENTER);
                } else if (isCursor && cursorBlink) {
                    ui.fillRect(sx + 10f, y + slotH - 10f, slotW - 20f, 3f, Sdl3UiRenderer.ACCENT_CYAN);
                }
            }
            y += slotH + 34f;

            primaryBtnW = 220f;
            primaryBtnH = 46f;
            primaryBtnX = cx - primaryBtnW * 0.5f;
            primaryBtnY = y;

            boolean hoverSubmit = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            ui.drawButton("SUBMIT", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    Sdl3UiRenderer.ACCENT_BLUE, hoverSubmit, true);
        }
    }

    private static float fitFontSize(Sdl3UiRenderer ui, String text, float maxFontPx, float minFontPx, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) return maxFontPx;
        float widthAtMax = ui.measureTextWidth(text, maxFontPx);
        if (widthAtMax <= maxWidth) return maxFontPx;
        return Math.max(minFontPx, maxFontPx * (maxWidth / widthAtMax));
    }

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isSprintFail) {
            switch (key) {
                case LEFT, RIGHT, TAB -> focusedButton = 1 - focusedButton;
                case ENTER, SPACE -> {
                    if (focusedButton == 0) router.startGame(mode);
                    else router.showModeDetail(mode);
                }
                case ESCAPE -> router.showModeDetail(mode);
                default -> {}
            }
            return;
        }

        if (key == GameKey.BACKSPACE) {
            if (!nameBuffer.isEmpty()) {
                nameBuffer.deleteCharAt(nameBuffer.length() - 1);
            }
            return;
        }
        if (key == GameKey.ENTER) {
            submitScore();
            return;
        }
        if (key == GameKey.ESCAPE) {
            router.showModeDetail(mode);
            return;
        }

        // Direct GameKey letter/digit fallback when SDL_TextInput is off
        char typed = toAlphaNumericChar(key);
        if (typed != 0 && nameBuffer.length() < MAX_NAME_LENGTH) {
            nameBuffer.append(typed);
        }
    }

    @Override
    public void onTextInput(String text) {
        if (isSprintFail || text == null) return;
        for (int i = 0; i < text.length() && nameBuffer.length() < MAX_NAME_LENGTH; i++) {
            char c = Character.toUpperCase(text.charAt(i));
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                nameBuffer.append(c);
            }
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;
        if (isSprintFail) {
            if (Sdl3UiRenderer.hitTest(vx, vy, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH)) {
                router.startGame(mode);
            } else if (Sdl3UiRenderer.hitTest(vx, vy, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH)) {
                router.showModeDetail(mode);
            }
        } else if (Sdl3UiRenderer.hitTest(vx, vy, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH)) {
            submitScore();
        }
    }

    private void submitScore() {
        if (submitted) return;
        submitted = true;

        String playerName = nameBuffer.toString().trim();
        if (playerName.isEmpty()) {
            playerName = DEFAULT_NAME;
        }

        boolean isMasterMode = (mode == GameMode.MASTER || mode == GameMode.MASTER_11);
        boolean achievedGM = isMasterMode && (
                isClear
                        || "Grand Master".equalsIgnoreCase(displayValue)
                        || (displayValue != null && displayValue.toUpperCase().startsWith("GM"))
        );

        storageController.recordAndSaveRun(
                playerProfile,
                mode,
                playerName,
                sortValue,
                displayValue,
                elapsedMs,
                isClear,
                achievedGM
        );
        router.showModeDetail(mode);
    }

    private static char toAlphaNumericChar(GameKey key) {
        String name = key.name();
        if (name.length() == 1 && name.charAt(0) >= 'A' && name.charAt(0) <= 'Z') {
            return name.charAt(0);
        }
        if (name.startsWith("DIGIT") && name.length() == 6) {
            return name.charAt(5);
        }
        return 0;
    }
}