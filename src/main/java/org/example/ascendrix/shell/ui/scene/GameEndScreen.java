package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.input.GameKey;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.profile.ScoreRecord;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.state.GameSession.GameResult;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.BaseHUDRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public final class GameEndScreen implements Screen {

    private final double pps;
    private final ScreenRouter router;
    private final PlayerProfile playerProfile;
    private final StorageAdapter storageAdapter;
    private final GameMode mode;
    private final boolean isClear;
    private final String displayValue;
    private final long sortValue;
    private final long elapsedMs;
    private final boolean isSprintFail;
    private final ReplayData completedReplay;

    private boolean submitted = false;
    private boolean replaySaved = false;
    private int focusedButton = 0; // 0 = RETRY, 1 = SAVE REPLAY (if available), last = BACK
    private float mouseX = -1f;
    private float mouseY = -1f;

    // Cached layout rects for mouse hit-testing (in virtual 1280x720 space)
    private float primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH;
    private float saveBtnX, saveBtnY, saveBtnW, saveBtnH;
    private float secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH;

    public GameEndScreen(double pps,
                         ScreenRouter router,
                         PlayerProfile playerProfile,
                         StorageAdapter storageAdapter,
                         GameMode mode,
                         boolean isClear,
                         String displayValue,
                         long sortValue,
                         long elapsedMs,
                         ReplayData completedReplay) {
        this.pps = pps;
        this.router = router;
        this.playerProfile = playerProfile;
        this.storageAdapter = storageAdapter;
        this.mode = mode;
        this.isClear = isClear;
        this.displayValue = displayValue;
        this.sortValue = sortValue;
        this.elapsedMs = elapsedMs;
        this.isSprintFail = (mode == GameMode.SPRINT && !isClear);
        this.completedReplay = completedReplay;

        recordRun();
    }

    private boolean hasSaveButton() {
        return completedReplay != null && storageAdapter != null;
    }

    private int buttonCount() {
        return hasSaveButton() ? 3 : 2;
    }

    private void recordRun() {
        if (submitted || isSprintFail || playerProfile == null || storageAdapter == null) {
            return;
        }
        submitted = true;

        boolean isMasterMode = (mode == GameMode.MASTER || mode == GameMode.MASTER_EXTRA);
        boolean achievedGM = isMasterMode && (
                isClear
                        || "Grand Master".equalsIgnoreCase(displayValue)
                        || (displayValue != null && displayValue.toUpperCase(Locale.ROOT).startsWith("GM"))
        );

        ScoreRecord record = switch (mode) {
            case SPRINT -> ScoreRecord.forSprint(elapsedMs, pps);
            case MARATHON, ULTRA -> ScoreRecord.forScoreAttack(sortValue, elapsedMs);
            case MASTER, MASTER_EXTRA, OVERDRIVE ->
                    ScoreRecord.forGradeMode((int) sortValue, displayValue, elapsedMs);
        };

        storageAdapter.recordAndSaveRun(
                playerProfile,
                mode,
                record,
                isClear,
                achievedGM
        );
    }
    private ScoreRecord buildScoreRecord() {
        return switch (mode) {
            case SPRINT -> ScoreRecord.forSprint(elapsedMs, pps);
            case MARATHON, ULTRA -> ScoreRecord.forScoreAttack(sortValue, elapsedMs);
            case MASTER, MASTER_EXTRA, OVERDRIVE ->
                    ScoreRecord.forGradeMode((int) sortValue, displayValue, elapsedMs);
        };
    }

    private void saveReplayToDisk() {
        if (!hasSaveButton() || replaySaved) return;
        ReplayData finalized = completedReplay.withOutcome(isClear, buildScoreRecord());
        storageAdapter.saveReplay(finalized);
        replaySaved = true;
        if (router != null && router.getAudioManager() != null) {
            router.getAudioManager().playSe(SoundEffect.UI_CLICK);
        }
    }

    @Override
    public void update(long dtNs) {
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;

        // Edge-to-edge physical window background
        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        float cardW = 620f;
        float cardH = 396f;
        float cardX = (vw - cardW) * 0.5f;
        float cardY = (vh - cardH) * 0.5f;
        float maxCardTextW = cardW - 56f;

        int statusColor = isClear ? Sdl3UiRenderer.ACCENT_GREEN : Sdl3UiRenderer.ACCENT_RED;

        // Main Summary Card + Top Status Accent Bar
        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(cardX, cardY, cardW, 5f, statusColor);

        float cx = vw * 0.5f;
        float y = cardY + 32f;

        // Mode Tag
        String modeLabel = mode.name().replace('_', ' ');
        float modeFont = fitFontSize(ui, modeLabel, 14f, 10f, maxCardTextW);
        ui.drawText(modeLabel, cx, y, modeFont, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        y += 28f;

        // Status Header
        String title = isClear ? "GAME CLEAR!" : "GAME OVER";
        float titleFont = fitFontSize(ui, title, 32f, 18f, maxCardTextW);
        ui.drawText(title, cx, y + (32f - titleFont) * 0.5f, titleFont, statusColor, Align.CENTER);
        y += 56f;

        // Result Stat Panel
        float statBoxW = cardW - 72f;
        float statBoxH = 90f;
        float statBoxX = cardX + 36f;
        float maxStatTextW = statBoxW - 36f;
        ui.fillRect(statBoxX, y, statBoxW, statBoxH, Sdl3UiRenderer.CARD_ELEVATED);
        ui.strokeRect(statBoxX, y, statBoxW, statBoxH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

        String formattedTime = BaseHUDRenderer.formatTime(elapsedMs);
        if (isSprintFail) {
            ui.drawText("DNF", cx, y + 16f, 28f, Sdl3UiRenderer.ACCENT_RED, Align.CENTER);
            String sub = "ELAPSED  " + formattedTime;
            float subFont = fitFontSize(ui, sub, 15f, 11f, maxStatTextW);
            ui.drawText(sub, cx, y + 54f, subFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        } else if (mode == GameMode.SPRINT) {
            float timeFont = fitFontSize(ui, formattedTime, 30f, 18f, maxStatTextW);
            ui.drawText(formattedTime, cx, y + 15f, timeFont, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
            String ppsText = String.format(Locale.US, "%.2f PPS", pps);
            float ppsFont = fitFontSize(ui, ppsText, 15f, 11f, maxStatTextW);
            ui.drawText(ppsText, cx, y + 54f, ppsFont, Sdl3UiRenderer.ACCENT_CYAN, Align.CENTER);
        } else {
            String primaryText = (displayValue == null || displayValue.isBlank()) ? formattedTime : displayValue;
            float valFont = fitFontSize(ui, primaryText, 28f, 14f, maxStatTextW);
            ui.drawText(primaryText, cx, y + 15f + (28f - valFont) * 0.5f, valFont,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
            String timeSub = "TIME  " + formattedTime;
            float subFont = fitFontSize(ui, timeSub, 15f, 11f, maxStatTextW);
            ui.drawText(timeSub, cx, y + 53f, subFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        }
        y += statBoxH + 30f;

        // Status / Replay Hint
        String hint;
        if (replaySaved) {
            hint = "Replay saved to data/replays/.";
        } else if (isSprintFail) {
            hint = hasSaveButton()
                    ? "DNF — Press [R] to save replay anyway."
                    : "Clear 40 lines to record a leaderboard time.";
        } else {
            hint = hasSaveButton()
                    ? "Record saved. Press [R] to save replay."
                    : "Record saved to player profile.";
        }
        float hintFont = fitFontSize(ui, hint, 13f, 8.5f, maxCardTextW);
        ui.drawText(hint, cx, y, hintFont,
                replaySaved ? Sdl3UiRenderer.ACCENT_GREEN : Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        y += 44f;

        // Action Buttons (all labels auto-fitted inside button bounds)
        if (hasSaveButton()) {
            float gap = 14f;
            primaryBtnW = 160f;
            primaryBtnH = 46f;
            saveBtnW = 196f;
            saveBtnH = 46f;
            secondaryBtnW = 160f;
            secondaryBtnH = 46f;

            float totalW = primaryBtnW + saveBtnW + secondaryBtnW + gap * 2f;
            primaryBtnX = cx - totalW * 0.5f;
            primaryBtnY = y;
            saveBtnX = primaryBtnX + primaryBtnW + gap;
            saveBtnY = y;
            secondaryBtnX = saveBtnX + saveBtnW + gap;
            secondaryBtnY = y;

            boolean hoverRetry = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            boolean hoverSave = Sdl3UiRenderer.hitTest(mouseX, mouseY, saveBtnX, saveBtnY, saveBtnW, saveBtnH);
            boolean hoverBack = Sdl3UiRenderer.hitTest(mouseX, mouseY, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH);

            drawFittedButton(ui, "RETRY", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    Sdl3UiRenderer.ACCENT_CYAN, hoverRetry, focusedButton == 0, 15f);
            drawFittedButton(ui, replaySaved ? "SAVED" : "SAVE REPLAY", saveBtnX, saveBtnY, saveBtnW, saveBtnH,
                    replaySaved ? Sdl3UiRenderer.ACCENT_GREEN : 0xD97706FF, hoverSave, focusedButton == 1, 14f);
            drawFittedButton(ui, "BACK", secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH,
                    0x334155FF, hoverBack, focusedButton == 2, 15f);
        } else {
            primaryBtnW = 190f;
            primaryBtnH = 46f;
            secondaryBtnW = 190f;
            secondaryBtnH = 46f;
            float gap = 22f;
            primaryBtnX = cx - primaryBtnW - gap * 0.5f;
            primaryBtnY = y;
            secondaryBtnX = cx + gap * 0.5f;
            secondaryBtnY = y;

            boolean hoverRetry = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            boolean hoverBack = Sdl3UiRenderer.hitTest(mouseX, mouseY, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH);

            drawFittedButton(ui, "RETRY", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    Sdl3UiRenderer.ACCENT_CYAN, hoverRetry, focusedButton == 0, 15f);
            drawFittedButton(ui, "BACK", secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH,
                    0x334155FF, hoverBack, focusedButton == 1, 15f);
        }
    }

    private static float fitFontSize(Sdl3UiRenderer ui, String text, float maxFontPx, float minFontPx, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) return maxFontPx;
        float widthAtMax = ui.measureTextWidth(text, maxFontPx);
        if (widthAtMax <= maxWidth) return maxFontPx;
        return Math.max(minFontPx, maxFontPx * (maxWidth / widthAtMax));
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

        float fontPx = fitFontSize(ui, label, maxFontPx, 9f, Math.max(12f, vw - 20f));
        float textY = vy + (vh - fontPx) * 0.5f;
        ui.drawText(label, vx + vw * 0.5f, textY, fontPx, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == null) return;
        int count = buttonCount();
        switch (key) {
            case LEFT, A -> focusedButton = (focusedButton - 1 + count) % count;
            case RIGHT, D, TAB -> focusedButton = (focusedButton + 1) % count;
            case R -> saveReplayToDisk();
            case ENTER, SPACE -> {
                if (focusedButton == 0) {
                    router.startGame(mode);
                } else if (hasSaveButton() && focusedButton == 1) {
                    saveReplayToDisk();
                } else {
                    router.showModeDetail(mode);
                }
            }
            case ESCAPE -> router.showModeDetail(mode);
            default -> {}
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
        if (Sdl3UiRenderer.hitTest(vx, vy, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH)) {
            router.startGame(mode);
        } else if (hasSaveButton() && Sdl3UiRenderer.hitTest(vx, vy, saveBtnX, saveBtnY, saveBtnW, saveBtnH)) {
            saveReplayToDisk();
        } else if (Sdl3UiRenderer.hitTest(vx, vy, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH)) {
            router.showModeDetail(mode);
        }
    }
}