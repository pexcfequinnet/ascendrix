package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.profile.ScoreRecord;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.BaseHUDRenderer;
import org.example.ascendrix.shell.ui.render.PlayfieldRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public final class GameEndOverlay implements Screen {

    private static final long INITIAL_DELAY_NS    = 220_000_000L; // 0.22s before 1st supporting stat
    private static final long SUPPORT_INTERVAL_NS = 300_000_000L; // 0.30s between supporting stats
    private static final long FINAL_STAT_DELAY_NS = 460_000_000L; // 0.46s beat before the final hero stat

    private final double pps;
    private final int totalLines;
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
    private int focusedButton = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;

    // Sequential stat reveal state
    private long overlayElapsedNs = 0L;
    private int revealedStats = 0;
    private boolean finalCuePlayed = false;

    // Cached layout rects for mouse hit-testing (in virtual 1280x720 space)
    private float primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH;
    private float saveBtnX, saveBtnY, saveBtnW, saveBtnH;
    private float secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH;

    public GameEndOverlay(double pps,
                          int totalLines,
                          ScreenRouter router,
                          PlayerProfile playerProfile,
                          StorageAdapter storageAdapter,
                          GameMode mode,
                          boolean isClear,
                          GameResult result,
                          ReplayData completedReplay) {
        this.pps = pps;
        this.totalLines = totalLines;
        this.router = router;
        this.playerProfile = playerProfile;
        this.storageAdapter = storageAdapter;
        this.mode = mode;
        this.isClear = isClear;
        this.displayValue = (result != null) ? result.displayText() : "";
        this.sortValue = (result != null) ? result.asSortValue() : 0L;
        this.elapsedMs = (result != null) ? result.elapsedMs() : 0L;
        this.isSprintFail = (mode == GameMode.SPRINT && !isClear);
        this.completedReplay = completedReplay;

        recordRun();
    }

    private int totalStats() {
        return (mode == GameMode.SPRINT || mode == GameMode.MARATHON) ? 2 : 3;
    }

    private boolean hasSaveButton() {
        return !mode.isPseudoMode() && completedReplay != null && storageAdapter != null;
    }

    private void exitOverlay() {
        if (mode != null && mode.isPseudoMode()) {
            router.showModeSelect();
        } else {
            router.showModeDetail(mode);
        }
    }
    private int buttonCount() {
        return hasSaveButton() ? 3 : 2;
    }

    private boolean isRevealComplete() {
        return revealedStats >= totalStats();
    }

    private void revealAllImmediately() {
        int statCount = totalStats();
        if (revealedStats < statCount) {
            revealedStats = statCount;
            playFinalStatCue();
        }
    }

    private void playFinalStatCue() {
        if (finalCuePlayed || isSprintFail) return;
        finalCuePlayed = true;
        playSe(SoundEffect.STAT_REVEAL);
    }

    private void playSe(SoundEffect effect) {
        if (router != null && router.getAudioManager() != null) {
            router.getAudioManager().playSe(effect);
        }
    }

    private void recordRun() {
        if (submitted || isSprintFail || playerProfile == null || storageAdapter == null) {
            return;
        }
        submitted = true;

        if (mode != null && mode.isPseudoMode()) {
            if (playerProfile.markTutorialCompleted()) {
                storageAdapter.saveProfile(playerProfile);
            }
            return;
        }

        ScoreRecord record = buildScoreRecord();
        if (record == null) {
            return;
        }

        boolean isMasterMode = (mode == GameMode.MASTER || mode == GameMode.MASTER_EXTRA);
        boolean achievedGM = isMasterMode && (
                isClear
                        || "Grand Master".equalsIgnoreCase(displayValue)
                        || (displayValue != null && displayValue.toUpperCase(Locale.ROOT).startsWith("GM"))
        );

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
            case TUTORIAL -> null;
        };
    }

    private void saveReplayToDisk() {
        if (!hasSaveButton() || replaySaved) return;
        ReplayData finalized = completedReplay.withOutcome(isClear, buildScoreRecord());
        storageAdapter.saveReplay(finalized);
        replaySaved = true;
        playSe(SoundEffect.UI_CLICK);
    }

    @Override
    public void update(long dtNs) {
        int statCount = totalStats();
        if (revealedStats >= statCount) return;

        overlayElapsedNs += dtNs;
        int supportCount = statCount - 1;
        int targetRevealed = 0;

        if (overlayElapsedNs >= INITIAL_DELAY_NS) {
            long postInitial = overlayElapsedNs - INITIAL_DELAY_NS;
            targetRevealed = Math.min(supportCount, 1 + (int) (postInitial / SUPPORT_INTERVAL_NS));

            long finalThresholdNs = INITIAL_DELAY_NS
                    + (long) (supportCount - 1) * SUPPORT_INTERVAL_NS
                    + FINAL_STAT_DELAY_NS;
            if (overlayElapsedNs >= finalThresholdNs) {
                targetRevealed = statCount;
            }
        }

        if (targetRevealed > revealedStats) {
            revealedStats = targetRevealed;
            if (revealedStats >= statCount) {
                playFinalStatCue();
            }
        }
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float boardX = PlayfieldRenderer.OFFSET_X;
        final float boardY = PlayfieldRenderer.TOP_PANEL;
        final float boardW = PlayfieldRenderer.BOARD_W;
        final float boardH = PlayfieldRenderer.BOARD_H;

        final float cx = boardX + boardW * 0.5f;
        final float textMaxW = boardW - 24f;
        final int statCount = totalStats();
        final int supportCount = Math.max(0, statCount - 1);

        int statusColor = isClear ? Sdl3UiRenderer.ACCENT_GREEN : Sdl3UiRenderer.ACCENT_RED;
        int tintColor   = isClear ? 0x0514108C : 0x14070A98;

        // Translucent tint spanning the entire playfield so grid & blocks remain visible
        ui.fillRect(boardX, boardY, boardW, boardH, tintColor);
        ui.strokeRect(boardX - 2f, boardY - 2f, boardW + 4f, boardH + 4f, 2.0f, withAlpha(statusColor, 0.85f));
        ui.fillRect(boardX, boardY, boardW, 4f, statusColor);

        float y = boardY + 20f;

        // Mode Tag
        String modeLabel = mode.name().replace('_', ' ');
        ui.drawText(modeLabel, cx, y, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
        y += 20f;

        // Banner Header
        String title;
        if (mode == GameMode.TUTORIAL) {
            title = isClear ? "TUTORIAL COMPLETE!" : "TUTORIAL ENDED";
        } else {
            title = isClear ? "GAME CLEAR!" : "GAME OVER";
        }
        float titleFont = 26f;
        float rawTitleW = ui.measureTextWidth(title, titleFont);
        if (rawTitleW > textMaxW && rawTitleW > 0f) {
            titleFont = Math.max(15f, titleFont * (textMaxW / rawTitleW));
        }
        ui.drawText(title, cx + 2f, y + 2f, titleFont, 0x000000B0, Align.CENTER);
        ui.drawText(title, cx, y, titleFont, statusColor, Align.CENTER);
        y += titleFont + 16f;

        String formattedTime = BaseHUDRenderer.formatTime(elapsedMs);

        // Supporting Stats Block (shown first, silently)
        float supportRowH = 44f;
        float supportBoxH = supportRowH * supportCount;

        if (supportCount > 0) {
            ui.fillRect(boardX, y, boardW, supportBoxH, 0x090D1678);
            ui.fillRect(boardX, y, boardW, 1f, 0xFFFFFF28);
            ui.fillRect(boardX, y + supportBoxH, boardW, 1f, 0xFFFFFF28);

            // Supporting Stat 1
            if (revealedStats >= 1) {
                if (mode == GameMode.SPRINT && !isSprintFail) {
                    String ppsText = String.format(Locale.US, "%.2f PPS", pps);
                    drawSupportingRow(ui, "PACE", ppsText, boardX, boardW, y, supportRowH, Sdl3UiRenderer.ACCENT_CYAN);
                } else {
                    drawSupportingRow(ui, "TIME", formattedTime, boardX, boardW, y, supportRowH, Sdl3UiRenderer.TEXT_PRIMARY);
                }
            }

            // Supporting Stat 2 (Ultra & 3 TGM modes)
            if (supportCount >= 2 && revealedStats >= 2) {
                float rowTop = y + supportRowH;
                ui.fillRect(boardX, rowTop, boardW, 1f, 0xFFFFFF20);
                drawSupportingRow(ui, "LINES", String.valueOf(totalLines), boardX, boardW, rowTop, supportRowH, Sdl3UiRenderer.TEXT_PRIMARY);
            }

            y += supportBoxH + 10f;
        }

        // Final Highlighted Hero Stat Showcase (displayed LAST with 1 sound cue)
        float featuredH = 92f;
        if (revealedStats >= statCount) {
            String heroLabel;
            String heroValue;
            int heroColor;

            if (isSprintFail) {
                heroLabel = "RESULT";
                heroValue = "DNF";
                heroColor = Sdl3UiRenderer.ACCENT_RED;
            } else if (mode == GameMode.TUTORIAL) {
                heroLabel = "STATUS";
                heroValue = (displayValue == null || displayValue.isBlank())
                        ? (isClear ? "COMPLETE" : "SKIPPED")
                        : displayValue;
                heroColor = statusColor;
            } else if (mode == GameMode.SPRINT) {
                heroLabel = "CLEAR TIME";
                heroValue = formattedTime;
                heroColor = Sdl3UiRenderer.ACCENT_GOLD;
            } else if (mode == GameMode.MARATHON || mode == GameMode.ULTRA) {
                heroLabel = "TOTAL SCORE";
                heroValue = formatScoreValue();
                heroColor = Sdl3UiRenderer.ACCENT_GOLD;
            } else {
                heroLabel = "GRADE";
                heroValue = (displayValue == null || displayValue.isBlank()) ? "-" : displayValue;
                heroColor = Sdl3UiRenderer.ACCENT_GOLD;
            }

            drawFeaturedStatCard(ui, heroLabel, heroValue, boardX, y, boardW, featuredH, heroColor);
        } else {
            ui.fillRect(boardX, y, boardW, featuredH, 0x070A1255);
            ui.strokeRect(boardX, y, boardW, featuredH, 1.0f, 0xFFFFFF18);
        }

        y += featuredH + 24f;

        if (!isRevealComplete()) {
            ui.drawText("ENTER / CLICK TO SKIP", cx, y + 46f, 12f,
                    Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            return;
        }

        // Full-board-spanned Action Buttons
        float btnPad = 12f;
        float btnW = boardW - btnPad * 2f;
        float btnH = 42f;
        float btnGap = 10f;
        float btnX = boardX + btnPad;

        if (hasSaveButton()) {
            primaryBtnX = btnX;
            primaryBtnY = y;
            primaryBtnW = btnW;
            primaryBtnH = btnH;

            saveBtnX = btnX;
            saveBtnY = primaryBtnY + btnH + btnGap;
            saveBtnW = btnW;
            saveBtnH = btnH;

            secondaryBtnX = btnX;
            secondaryBtnY = saveBtnY + btnH + btnGap;
            secondaryBtnW = btnW;
            secondaryBtnH = btnH;

            boolean hoverRetry = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            boolean hoverSave  = Sdl3UiRenderer.hitTest(mouseX, mouseY, saveBtnX, saveBtnY, saveBtnW, saveBtnH);
            boolean hoverBack  = Sdl3UiRenderer.hitTest(mouseX, mouseY, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH);

            drawFittedButton(ui, "RETRY", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    withAlpha(Sdl3UiRenderer.ACCENT_CYAN, 0.85f), hoverRetry, focusedButton == 0, 14f);
            drawFittedButton(ui, replaySaved ? "REPLAY SAVED" : "SAVE REPLAY [R]", saveBtnX, saveBtnY, saveBtnW, saveBtnH,
                    withAlpha(replaySaved ? Sdl3UiRenderer.ACCENT_GREEN : 0xD97706FF, 0.85f), hoverSave, focusedButton == 1, 14f);
            drawFittedButton(ui, "BACK", secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH,
                    0x1E293BB8, hoverBack, focusedButton == 2, 14f);
        } else {
            primaryBtnX = btnX;
            primaryBtnY = y + 12f;
            primaryBtnW = btnW;
            primaryBtnH = btnH;

            secondaryBtnX = btnX;
            secondaryBtnY = primaryBtnY + btnH + btnGap;
            secondaryBtnW = btnW;
            secondaryBtnH = btnH;

            boolean hoverRetry = Sdl3UiRenderer.hitTest(mouseX, mouseY, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH);
            boolean hoverBack  = Sdl3UiRenderer.hitTest(mouseX, mouseY, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH);

            drawFittedButton(ui, "RETRY", primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH,
                    withAlpha(Sdl3UiRenderer.ACCENT_CYAN, 0.85f), hoverRetry, focusedButton == 0, 14f);
            drawFittedButton(ui, "BACK", secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH,
                    0x1E293BB8, hoverBack, focusedButton == 1, 14f);
        }
    }

    private String formatScoreValue() {
        if (displayValue != null && !displayValue.isBlank()) {
            boolean allDigits = true;
            for (int i = 0; i < displayValue.length(); i++) {
                if (!Character.isDigit(displayValue.charAt(i))) {
                    allDigits = false;
                    break;
                }
            }
            if (!allDigits) {
                return displayValue;
            }
        }
        return String.format(Locale.US, "%,d", sortValue);
    }

    private static void drawSupportingRow(Sdl3UiRenderer ui,
                                          String label,
                                          String value,
                                          float boardX,
                                          float boardW,
                                          float rowTopY,
                                          float rowH,
                                          int valueColor) {
        float pad = 16f;
        float labelFont = 12f;
        float valFont = 16f;
        ui.drawText(label, boardX + pad, rowTopY + (rowH - labelFont) * 0.5f,
                labelFont, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(value, boardX + boardW - pad, rowTopY + (rowH - valFont) * 0.5f,
                valFont, valueColor, Align.RIGHT);
    }

    private static void drawFeaturedStatCard(Sdl3UiRenderer ui,
                                             String label,
                                             String value,
                                             float boardX,
                                             float topY,
                                             float boardW,
                                             float height,
                                             int accentColor) {
        float cx = boardX + boardW * 0.5f;
        float maxTextW = boardW - 24f;

        ui.fillRect(boardX, topY, boardW, height, 0x070B14D0);
        ui.fillRect(boardX, topY, boardW, height, withAlpha(accentColor, 0.14f));
        ui.strokeRect(boardX, topY, boardW, height, 2.0f, withAlpha(accentColor, 0.90f));
        ui.fillRect(boardX, topY, boardW, 3f, accentColor);
        ui.fillRect(boardX, topY + height - 3f, boardW, 3f, accentColor);

        ui.drawText(label, cx, topY + 13f, 13f, accentColor, Align.CENTER);

        float heroFont = fitFontSize(ui, value, 36f, 20f, maxTextW);
        float valueY = topY + 34f + (36f - heroFont) * 0.5f;
        ui.drawText(value, cx + 2f, valueY + 2f, heroFont, 0x000000D8, Align.CENTER);
        ui.drawText(value, cx, valueY, heroFont, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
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

        float fontPx = fitFontSize(ui, label, maxFontPx, 10f, Math.max(12f, vw - 20f));
        float textY = vy + (vh - fontPx) * 0.5f;
        ui.drawText(label, vx + vw * 0.5f, textY, fontPx, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    private static int withAlpha(int rgba, float alphaFactor) {
        float clamped = Math.clamp(alphaFactor, 0f, 1f);
        int baseAlpha = rgba & 0xFF;
        int scaledAlpha = Math.round(baseAlpha * clamped);
        return (rgba & 0xFFFFFF00) | (scaledAlpha & 0xFF);
    }

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == null) return;

        if (!isRevealComplete()) {
            if (key == GameKey.ENTER || key == GameKey.SPACE || key == GameKey.ESCAPE) {
                revealAllImmediately();
            }
            return;
        }

        int count = buttonCount();
        switch (key) {
            case UP, W, LEFT, A -> {
                focusedButton = (focusedButton - 1 + count) % count;
                playSe(SoundEffect.UI_CLICK);
            }
            case DOWN, S, RIGHT, D, TAB -> {
                focusedButton = (focusedButton + 1) % count;
                playSe(SoundEffect.UI_CLICK);
            }
            case R -> saveReplayToDisk();
            case ENTER, SPACE -> {
                playSe(SoundEffect.UI_CLICK);
                if (focusedButton == 0) {
                    router.startGame(mode);
                } else if (hasSaveButton() && focusedButton == 1) {
                    saveReplayToDisk();
                } else {
                    router.showModeDetail(mode);
                }
            }
            case ESCAPE -> {
                playSe(SoundEffect.UI_BACK);
                router.showModeDetail(mode);
            }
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

        if (!isRevealComplete()) {
            revealAllImmediately();
            return;
        }

        if (Sdl3UiRenderer.hitTest(vx, vy, primaryBtnX, primaryBtnY, primaryBtnW, primaryBtnH)) {
            playSe(SoundEffect.UI_CLICK);
            router.startGame(mode);
        } else if (hasSaveButton() && Sdl3UiRenderer.hitTest(vx, vy, saveBtnX, saveBtnY, saveBtnW, saveBtnH)) {
            saveReplayToDisk();
        } else if (Sdl3UiRenderer.hitTest(vx, vy, secondaryBtnX, secondaryBtnY, secondaryBtnW, secondaryBtnH)) {
            playSe(SoundEffect.UI_BACK);
            router.showModeDetail(mode);
        }
    }
}