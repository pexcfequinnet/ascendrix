package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.profile.ScoreRecord;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.shell.ui.render.BaseHUDRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;
import org.example.ascendrix.shell.ui.render.SectionGradeHUDModule;
import org.example.ascendrix.shell.ui.render.FractalPreset;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ModeDetailScreen implements Screen {

    private static final int LEADERBOARD_SLOTS = 10;

    private static final double REFERENCE_FPS = 60.0;
    private static final double STEP_FRAMES   = 0.1;

    private static final double MIN_DAS_F     = 0.0;
    private static final double MAX_DAS_F     = 20.0;
    private static final double DEFAULT_DAS_F = 8.1; // 135 ms

    private static final double MIN_ARR_F     = 0.0;
    private static final double MAX_ARR_F     = 6.0;
    private static final double DEFAULT_ARR_F = 2.0; // 33.3 ms

    private static final double MIN_SDF_F     = 0.0;
    private static final double MAX_SDF_F     = 20.0;
    private static final double DEFAULT_SDF_F = 3.0; // 50 ms

    private final ScreenRouter router;
    private final GameMode mode;
    private final PlayerProfile profile;
    private final AudioManager audioManager;
    private final boolean isUnlocked;
    private final int accentRgba;

    // Sprint handling state (in frames at 60 FPS)
    private double dasF;
    private double arrF;
    private double sdfF;

    // Focus & mouse interaction state
    // For SPRINT: 0 = DAS, 1 = ARR, 2 = SDF, 3 = RESET, 4 = START, 5 = BACK
    // For other modes: 0 = START (if unlocked), 1 = BACK / SKIP TUTORIAL
    private int focusedControl;
    private int draggingSlider = -1; // 0 = DAS, 1 = ARR, 2 = SDF
    private float mouseX = -1f;
    private float mouseY = -1f;

    // Cached rects in virtual 1280x720 space
    private final float[] sliderCardX  = new float[3];
    private final float[] sliderCardY  = new float[3];
    private float sliderCardW, sliderCardH;
    private final float[] minusBtnX    = new float[3];
    private final float[] minusBtnY    = new float[3];
    private final float[] plusBtnX     = new float[3];
    private final float[] plusBtnY     = new float[3];
    private float stepBtnW, stepBtnH;
    private final float[] trackX       = new float[3];
    private final float[] trackY       = new float[3];
    private float trackW, trackH;

    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private float playBtnX, playBtnY, playBtnW, playBtnH;
    private float backBtnX, backBtnY, backBtnW, backBtnH;

    public ModeDetailScreen(ScreenRouter router, GameMode mode) {
        this.router = router;
        this.mode = mode;
        this.profile = router.getPlayerProfile();
        this.audioManager = router.getAudioManager();
        this.isUnlocked = (profile == null) || profile.isModeUnlocked(mode);
        this.accentRgba = parseHexColor(mode.getAccentColor());

        if (mode == GameMode.SPRINT) {
            HandlingConfig current = router.getPlayerHandling();
            if (current != null) {
                this.dasF = clampAndRound(nsToFrames(current.getDasNs()), MIN_DAS_F, MAX_DAS_F);
                this.arrF = current.isInstantArr()
                        ? 0.0
                        : clampAndRound(nsToFrames(current.getArrNs()), MIN_ARR_F, MAX_ARR_F);
                this.sdfF = current.isInstantSdf()
                        ? 0.0
                        : clampAndRound(nsToFrames(current.getSdfNs()), MIN_SDF_F, MAX_SDF_F);
            } else {
                this.dasF = DEFAULT_DAS_F;
                this.arrF = DEFAULT_ARR_F;
                this.sdfF = DEFAULT_SDF_F;
            }
            this.focusedControl = 4; // Default focus on START GAME
        } else {
            this.focusedControl = isUnlocked ? 0 : 1;
        }
    }

    @Override
    public void update(long dtNs) {
        // Purely event-driven screen
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float cx = vw * 0.5f;

        ui.drawFractalBackdrop(isUnlocked
                ? FractalPreset.forModePreview(mode)
                : FractalPreset.MENU);

        // 1. Header Banner
        float headerW = 1060f;
        float headerH = 76f;
        float headerX = (vw - headerW) * 0.5f;
        float headerY = 28f;

        int headerAccent = isUnlocked ? accentRgba : Sdl3UiRenderer.TEXT_MUTED;
        ui.fillRect(headerX, headerY, headerW, headerH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(headerX, headerY, headerW, headerH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(headerX, headerY, headerW, 4f, headerAccent);

        String titleText;
        if (mode == GameMode.TUTORIAL) {
            titleText = "INTERACTIVE TUTORIAL";
        } else if (isUnlocked) {
            titleText = mode.getDisplayName() + " MODE";
        } else {
            titleText = mode.getDisplayName() + " MODE  [LOCKED]";
        }
        drawFittedText(ui, titleText, cx, headerY + headerH * 0.5f + 2f,
                headerW - 64f, 28f, headerAccent, Align.CENTER);

        // 2. Two-Column Content Area
        float contentY = headerY + headerH + 20f;
        float contentH = 496f;
        float colGap = 32f;
        float leftW = 490f;
        float rightW = headerW - leftW - colGap;
        float leftX = headerX;
        float rightX = leftX + leftW + colGap;

        renderConfigPanel(ui, leftX, contentY, leftW, contentH, headerAccent);
        renderLeaderboardPanel(ui, rightX, contentY, rightW, contentH);

        // 3. Bottom Action Bar
        float footerY = contentY + contentH + 22f;
        playBtnW = (mode == GameMode.TUTORIAL) ? 290f : 250f;
        playBtnH = 48f;
        backBtnW = 260f;
        backBtnH = 48f;
        float btnGap = 28f;
        float totalFooterW = playBtnW + btnGap + backBtnW;

        playBtnX = cx - totalFooterW * 0.5f;
        playBtnY = footerY;
        backBtnX = playBtnX + playBtnW + btnGap;
        backBtnY = footerY;

        int startFocusIdx = (mode == GameMode.SPRINT) ? 4 : 0;
        int backFocusIdx  = (mode == GameMode.SPRINT) ? 5 : 1;

        boolean hoverPlay = isUnlocked && Sdl3UiRenderer.hitTest(mouseX, mouseY, playBtnX, playBtnY, playBtnW, playBtnH);
        boolean hoverBack = Sdl3UiRenderer.hitTest(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);

        if (isUnlocked) {
            String startLabel = (mode == GameMode.TUTORIAL) ? "START TUTORIAL" : "START GAME";
            drawFittedButton(ui, startLabel, playBtnX, playBtnY, playBtnW, playBtnH,
                    darken(accentRgba), hoverPlay, focusedControl == startFocusIdx, 15f);
        } else {
            ui.fillRect(playBtnX, playBtnY, playBtnW, playBtnH, 0x1E2430FF);
            ui.strokeRect(playBtnX, playBtnY, playBtnW, playBtnH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);
            drawFittedText(ui, "LOCKED", playBtnX + playBtnW * 0.5f, playBtnY + playBtnH * 0.5f,
                    playBtnW - 24f, 15f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        }

        boolean tutorialDone = (profile != null && profile.isTutorialCompleted());
        String secondaryLabel = (mode == GameMode.TUTORIAL && !tutorialDone)
                ? "SKIP TUTORIAL"
                : "BACK TO MENU";
        drawFittedButton(ui, secondaryLabel, backBtnX, backBtnY, backBtnW, backBtnH,
                0x283244FF, hoverBack, focusedControl == backFocusIdx, 15f);
    }

    /* ========================== LEFT PANEL: CONFIG & UNLOCKS ========================== */

    private void renderConfigPanel(Sdl3UiRenderer ui, float x, float y, float w, float h, int accent) {
        ui.fillRect(x, y, w, h, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(x, y, w, h, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        float pad = 26f;
        float innerW = w - pad * 2f;
        float curY = y + 22f;

        ui.drawText("CONFIGURATION", x + pad, curY, 15f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.fillRect(x + pad, curY + 24f, innerW, 1f, Sdl3UiRenderer.BORDER_SUBTLE);
        curY += 38f;

        if (mode == GameMode.SPRINT) {
            renderSprintHandlingControls(ui, x + pad, curY, innerW, accent);
        } else {
            renderFixedRulesetSpecs(ui, x + pad, curY, innerW);
        }
    }

    private void renderFixedRulesetSpecs(Sdl3UiRenderer ui, float x, float y, float w) {
        List<String[]> specs = new ArrayList<>();
        if (mode == GameMode.TUTORIAL) {
            boolean done = (profile != null && profile.isTutorialCompleted());
            specs.add(new String[]{"STATUS", done ? "COMPLETED" : "NEW PLAYER"});
            specs.add(new String[]{"CURRICULUM", "6 INTERACTIVE STEPS"});
            specs.add(new String[]{"GRAVITY", "1/60 G (RELAXED)"});
            specs.add(new String[]{"LOCK DELAY", "750 ms"});
            specs.add(new String[]{"ROTATION", "SRS+"});
        } else {
            if (mode == GameMode.MASTER_EXTRA || mode == GameMode.OVERDRIVE) {
                specs.add(new String[]{"START LEVEL", "0"});
            } else if (mode != GameMode.ULTRA) {
                specs.add(new String[]{"START LEVEL", "1"});
            }
            specs.add(new String[]{"DAS", "AUTO (TIERED)"});
            specs.add(new String[]{"ARR", "AUTO (TIERED)"});
            specs.add(new String[]{"ROTATION", "SRS+"});
        }

        float rowH = 48f;
        float rowGap = 12f;
        float maxKeyW = 152f;
        float maxValW = Math.max(80f, w - maxKeyW - 36f);

        for (String[] pair : specs) {
            ui.fillRect(x, y, w, rowH, 0x0F131CFF);
            ui.strokeRect(x, y, w, rowH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

            float rowCenterY = y + rowH * 0.5f;
            drawFittedText(ui, pair[0], x + 16f, rowCenterY, maxKeyW, 13f,
                    Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
            drawFittedText(ui, pair[1], x + w - 16f, rowCenterY, maxValW, 13.5f,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.RIGHT);
            y += rowH + rowGap;
        }
    }

    private void renderSprintHandlingControls(Sdl3UiRenderer ui, float x, float y, float w, int accent) {
        // Target header pill
        float objH = 38f;
        ui.fillRect(x, y, w, objH, 0x0F131CFF);
        ui.strokeRect(x, y, w, objH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);
        drawFittedText(ui, "OBJECTIVE", x + 16f, y + objH * 0.5f, 140f, 13f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        drawFittedText(ui, "CLEAR 40 LINES", x + w - 16f, y + objH * 0.5f, w - 180f, 13f,
                accent, Align.RIGHT);
        y += objH + 12f;

        String[] names = {"DAS", "ARR", "SDF"};
        double[] values = {dasF, arrF, sdfF};
        double[] mins = {MIN_DAS_F, MIN_ARR_F, MIN_SDF_F};
        double[] maxs = {MAX_DAS_F, MAX_ARR_F, MAX_SDF_F};
        boolean[] zeroInstant = {false, true, true};

        sliderCardW = w;
        sliderCardH = 82f;
        stepBtnW = 32f;
        stepBtnH = 26f;

        for (int i = 0; i < 3; i++) {
            sliderCardX[i] = x;
            sliderCardY[i] = y;

            boolean focused = (focusedControl == i);
            ui.fillRect(x, y, sliderCardW, sliderCardH,
                    focused ? Sdl3UiRenderer.CARD_ELEVATED : 0x0F131CFF);
            ui.strokeRect(x, y, sliderCardW, sliderCardH,
                    focused ? 1.5f : 1.0f,
                    focused ? accent : Sdl3UiRenderer.BORDER_SUBTLE);

            // Label & Live Frame/ms Readout
            ui.drawText(names[i], x + 16f, y + 12f, 14f, Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
            drawFittedText(ui, formatFrameValue(values[i], zeroInstant[i]),
                    x + sliderCardW - 16f, y + 19f, sliderCardW - 110f, 13.5f, accent, Align.RIGHT);

            // [-] [====Track====] [+]
            float barY = y + 44f;
            minusBtnX[i] = x + 16f;
            minusBtnY[i] = barY;
            plusBtnX[i] = x + sliderCardW - 16f - stepBtnW;
            plusBtnY[i] = barY;

            boolean hoverMinus = Sdl3UiRenderer.hitTest(mouseX, mouseY, minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH);
            boolean hoverPlus  = Sdl3UiRenderer.hitTest(mouseX, mouseY, plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH);

            drawMiniStepButton(ui, "-", minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH, hoverMinus);
            drawMiniStepButton(ui, "+", plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH, hoverPlus);

            trackX[i] = minusBtnX[i] + stepBtnW + 14f;
            trackW = plusBtnX[i] - 14f - trackX[i];
            trackH = 8f;
            trackY[i] = barY + (stepBtnH - trackH) * 0.5f;

            // Background Track
            ui.fillRect(trackX[i], trackY[i], trackW, trackH, 0x1E293BFF);

            // Filled Progress
            float ratio = (float) ((values[i] - mins[i]) / (maxs[i] - mins[i]));
            ratio = Math.clamp(ratio, 0f, 1f);
            float fillW = trackW * ratio;
            if (fillW > 0f) {
                ui.fillRect(trackX[i], trackY[i], fillW, trackH, accent);
            }

            // Thumb Knob
            float knobW = 12f;
            float knobH = 18f;
            float knobX = trackX[i] + fillW - knobW * 0.5f;
            float knobY = trackY[i] + (trackH - knobH) * 0.5f;
            ui.fillRect(knobX, knobY, knobW, knobH, Sdl3UiRenderer.TEXT_PRIMARY);
            ui.strokeRect(knobX, knobY, knobW, knobH, 1.0f, 0x090C10FF);

            y += sliderCardH + 10f;
        }

        // Reset Defaults Button
        resetBtnW = w;
        resetBtnH = 40f;
        resetBtnX = x;
        resetBtnY = y + 4f;
        boolean hoverReset = Sdl3UiRenderer.hitTest(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH);
        drawFittedButton(ui, "RESET HANDLING DEFAULTS", resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                0x242D3DFF, hoverReset, focusedControl == 3, 14f);
    }

    private void drawMiniStepButton(Sdl3UiRenderer ui, String text, float x, float y, float w, float h, boolean hovered) {
        ui.fillRect(x, y, w, h, hovered ? 0x334155FF : 0x1E293BFF);
        ui.strokeRect(x, y, w, h, 1.0f, hovered ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText(text, x + w * 0.5f, y + 5f, 15f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    /* ========================== RIGHT PANEL: LEADERBOARD / TUTORIAL ========================== */

    private void renderLeaderboardPanel(Sdl3UiRenderer ui, float x, float y, float w, float h) {
        if (mode == GameMode.TUTORIAL) {
            renderTutorialCurriculumPanel(ui, x, y, w, h);
            return;
        }

        ui.fillRect(x, y, w, h, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(x, y, w, h, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        float pad = 26f;
        float rowW = w - pad * 2f;
        float curY = y + 22f;

        ui.drawText("HIGH SCORES  (TOP 10)", x + pad, curY, 15f, Sdl3UiRenderer.ACCENT_GOLD, Align.LEFT);
        ui.fillRect(x + pad, curY + 24f, rowW, 1f, Sdl3UiRenderer.BORDER_SUBTLE);
        curY += 38f;

        List<ScoreRecord> topScores = (profile != null) ? profile.getTopScores(mode.name()) : List.of();
        float rowH = 36f;
        float rowGap = 5f;

        if (topScores.isEmpty()) {
            float emptyH = 152f;
            float boxCenterX = x + pad + rowW * 0.5f;
            float innerTextW = rowW - 40f;

            ui.fillRect(x + pad, curY, rowW, emptyH, 0x0F131CFF);
            ui.strokeRect(x + pad, curY, rowW, emptyH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

            drawFittedText(ui, "NO RECORDS YET", boxCenterX, curY + 52f, innerTextW, 18f,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
            drawFittedText(ui,
                    isUnlocked
                            ? "Complete a run to claim the #1 spot."
                            : "Unlock this mode to record scores.",
                    boxCenterX, curY + 94f, innerTextW, 13f,
                    Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);
            return;
        }

        float primaryColOffset = 82f;
        float maxSecondaryW = 150f;
        float maxPrimaryW = Math.max(80f, rowW - primaryColOffset - maxSecondaryW - 28f);

        for (int i = 0; i < LEADERBOARD_SLOTS; i++) {
            float ry = curY + i * (rowH + rowGap);
            float rowCenterY = ry + rowH * 0.5f;
            int rowBg = (i % 2 == 0) ? 0x0F131CFF : 0x151B28FF;
            ui.fillRect(x + pad, ry, rowW, rowH, rowBg);

            int rankColor = switch (i) {
                case 0 -> Sdl3UiRenderer.ACCENT_GOLD;
                case 1 -> 0xCBD5E1FF; // Silver
                case 2 -> 0xD97706FF; // Bronze
                default -> Sdl3UiRenderer.TEXT_MUTED;
            };

            String rankStr = String.format("#%d", i + 1);
            drawFittedText(ui, rankStr, x + pad + 16f, rowCenterY, 52f, 13.5f, rankColor, Align.LEFT);

            if (i < topScores.size()) {
                ScoreRecord record = topScores.get(i);
                String timeStr = BaseHUDRenderer.formatTime(record.elapsedMs());

                String primaryStat;
                String secondaryStat;
                int primaryColor;
                switch (mode) {
                    case SPRINT -> {
                        primaryStat = timeStr;
                        secondaryStat = String.format(Locale.US, "%.2f PPS", record.pps());
                        primaryColor = Sdl3UiRenderer.TEXT_PRIMARY;
                    }
                    case MARATHON, ULTRA -> {
                        primaryStat = String.format(Locale.US, "%,d", record.score());
                        secondaryStat = timeStr;
                        primaryColor = Sdl3UiRenderer.TEXT_PRIMARY;
                    }
                    default -> { // MASTER, MASTER_EXTRA, OVERDRIVE
                        String rawGrade = record.grade();
                        primaryStat = (rawGrade == null || rawGrade.isBlank()) ? "-" : rawGrade;
                        secondaryStat = timeStr;
                        primaryColor = SectionGradeHUDModule.resolveGradeColor(rawGrade);
                    }
                }

                drawFittedText(ui, primaryStat, x + pad + primaryColOffset, rowCenterY,
                        maxPrimaryW, 14f, primaryColor, Align.LEFT);
                drawFittedText(ui, secondaryStat, x + pad + rowW - 16f, rowCenterY,
                        maxSecondaryW, 13.5f, Sdl3UiRenderer.ACCENT_CYAN, Align.RIGHT);
            } else {
                drawFittedText(ui, "---", x + pad + primaryColOffset, rowCenterY,
                        maxPrimaryW, 13.5f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
            }
        }
    }

    private void renderTutorialCurriculumPanel(Sdl3UiRenderer ui, float x, float y, float w, float h) {
        ui.fillRect(x, y, w, h, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(x, y, w, h, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        float pad = 26f;
        float curY = y + 22f;
        float rowW = w - pad * 2f;

        ui.drawText("LESSON CURRICULUM  (6 STEPS)", x + pad, curY, 15f, accentRgba, Align.LEFT);
        ui.fillRect(x + pad, curY + 24f, rowW, 1f, Sdl3UiRenderer.BORDER_SUBTLE);
        curY += 38f;

        String[][] lessons = {
                {"STEP 1", "Movement & Hard Drop"},
                {"STEP 2", "Rotation & SRS Wall Kicks"},
                {"STEP 3", "Clearing Lines & Combos"},
                {"STEP 4", "Hold Piece & 4-Line Tetris"},
                {"STEP 5", "T-Spin Double Setup"},
                {"STEP 6", "Graduation Free Practice"}
        };

        float rowH = 56f;
        float rowGap = 10f;
        float titleOffsetX = 116f;
        float maxTitleW = Math.max(120f, rowW - titleOffsetX - 16f);

        for (int i = 0; i < lessons.length; i++) {
            float ry = curY + i * (rowH + rowGap);
            float rowCenterY = ry + rowH * 0.5f;
            int rowBg = (i % 2 == 0) ? 0x0F131CFF : 0x151B28FF;
            ui.fillRect(x + pad, ry, rowW, rowH, rowBg);
            ui.strokeRect(x + pad, ry, rowW, rowH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

            drawFittedText(ui, lessons[i][0], x + pad + 16f, rowCenterY, 84f, 13f,
                    accentRgba, Align.LEFT);
            drawFittedText(ui, lessons[i][1], x + pad + titleOffsetX, rowCenterY, maxTitleW, 13.5f,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
        }
    }

    /* ========================== INPUT & SLIDER SYNC ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (key == GameKey.ESCAPE) {
            playUiClick();
            exitOrSkipTutorial();
            return;
        }

        if (mode == GameMode.SPRINT) {
            handleSprintKey(key);
        } else {
            handleStandardKey(key);
        }
    }

    private void handleStandardKey(GameKey key) {
        switch (key) {
            case LEFT, RIGHT, UP, DOWN, TAB -> {
                if (isUnlocked) {
                    focusedControl = (focusedControl == 0) ? 1 : 0;
                    playUiClick();
                }
            }
            case ENTER, SPACE -> {
                playUiClick();
                if (focusedControl == 0 && isUnlocked) {
                    router.startGame(mode);
                } else {
                    exitOrSkipTutorial();
                }
            }
            default -> {}
        }
    }

    private void handleSprintKey(GameKey key) {
        switch (key) {
            case UP -> {
                focusedControl = (focusedControl - 1 + 6) % 6;
                playUiClick();
            }
            case DOWN, TAB -> {
                focusedControl = (focusedControl + 1) % 6;
                playUiClick();
            }
            case LEFT -> {
                if (focusedControl >= 0 && focusedControl <= 2) {
                    stepSlider(focusedControl, -STEP_FRAMES);
                } else if (focusedControl == 5) {
                    focusedControl = 4;
                    playUiClick();
                }
            }
            case RIGHT -> {
                if (focusedControl >= 0 && focusedControl <= 2) {
                    stepSlider(focusedControl, STEP_FRAMES);
                } else if (focusedControl == 4) {
                    focusedControl = 5;
                    playUiClick();
                }
            }
            case ENTER, SPACE -> {
                if (focusedControl == 3) {
                    resetHandlingDefaults();
                } else if (focusedControl == 4 && isUnlocked) {
                    playUiClick();
                    router.startGame(mode);
                } else if (focusedControl == 5) {
                    playUiClick();
                    exitOrSkipTutorial();
                }
            }
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        if (draggingSlider >= 0 && mode == GameMode.SPRINT) {
            applySliderDrag(draggingSlider, vx);
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        if (mode == GameMode.SPRINT) {
            for (int i = 0; i < 3; i++) {
                if (Sdl3UiRenderer.hitTest(vx, vy, minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH)) {
                    focusedControl = i;
                    stepSlider(i, -STEP_FRAMES);
                    return;
                }
                if (Sdl3UiRenderer.hitTest(vx, vy, plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH)) {
                    focusedControl = i;
                    stepSlider(i, STEP_FRAMES);
                    return;
                }
                if (Sdl3UiRenderer.hitTest(vx, vy, trackX[i] - 8f, trackY[i] - 8f, trackW + 16f, trackH + 16f)) {
                    focusedControl = i;
                    draggingSlider = i;
                    applySliderDrag(i, vx);
                    return;
                }
            }

            if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
                focusedControl = 3;
                resetHandlingDefaults();
                return;
            }
        }

        if (isUnlocked && Sdl3UiRenderer.hitTest(vx, vy, playBtnX, playBtnY, playBtnW, playBtnH)) {
            playUiClick();
            router.startGame(mode);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            playUiClick();
            exitOrSkipTutorial();
        }
    }

    @Override
    public void onMouseUp(float vx, float vy, int button) {
        if (button == 1) {
            draggingSlider = -1;
        }
    }

    private void exitOrSkipTutorial() {
        if (mode == GameMode.TUTORIAL) {
            boolean wasDone = (profile != null && profile.isTutorialCompleted());
            if (!wasDone) {
                if (profile != null && profile.markTutorialCompleted() && router.getStorageController() != null) {
                    router.getStorageController().saveProfile(profile);
                }
                router.showModeSelect();
            } else {
                router.showMenu();
            }
        } else {
            router.showMenu();
        }
    }

    private void applySliderDrag(int sliderIdx, float vx) {
        double ratio = Math.max(0.0, Math.min(1.0, (vx - trackX[sliderIdx]) / trackW));
        switch (sliderIdx) {
            case 0 -> dasF = clampAndRound(MIN_DAS_F + ratio * (MAX_DAS_F - MIN_DAS_F), MIN_DAS_F, MAX_DAS_F);
            case 1 -> arrF = clampAndRound(MIN_ARR_F + ratio * (MAX_ARR_F - MIN_ARR_F), MIN_ARR_F, MAX_ARR_F);
            case 2 -> sdfF = clampAndRound(MIN_SDF_F + ratio * (MAX_SDF_F - MIN_SDF_F), MIN_SDF_F, MAX_SDF_F);
            default -> {}
        }
        syncHandlingConfig();
    }

    private void stepSlider(int sliderIdx, double delta) {
        switch (sliderIdx) {
            case 0 -> dasF = clampAndRound(dasF + delta, MIN_DAS_F, MAX_DAS_F);
            case 1 -> arrF = clampAndRound(arrF + delta, MIN_ARR_F, MAX_ARR_F);
            case 2 -> sdfF = clampAndRound(sdfF + delta, MIN_SDF_F, MAX_SDF_F);
            default -> {}
        }
        playUiClick();
        syncHandlingConfig();
    }

    private void resetHandlingDefaults() {
        dasF = DEFAULT_DAS_F;
        arrF = DEFAULT_ARR_F;
        sdfF = DEFAULT_SDF_F;
        playUiClick();
        syncHandlingConfig();
    }

    private void syncHandlingConfig() {
        boolean instantArr = (arrF <= 0.0);
        boolean instantSdf = (sdfF <= 0.0);
        HandlingConfig updated = new HandlingConfig(
                framesToNs(dasF),
                instantArr ? 0L : framesToNs(arrF),
                instantSdf ? 0L : framesToNs(sdfF),
                instantArr,
                instantSdf
        );
        router.updatePlayerHandling(updated);
    }

    /* ========================== HELPERS ========================== */

    private static void drawFittedText(Sdl3UiRenderer ui,
                                       String text,
                                       float vx,
                                       float centerY,
                                       float maxWidth,
                                       float maxFontPx,
                                       int rgba,
                                       Align align) {
        if (text == null || text.isEmpty()) return;
        float safeW = Math.max(8f, maxWidth);
        float rawW = ui.measureTextWidth(text, maxFontPx);
        float fontPx = (rawW <= safeW) ? maxFontPx : Math.max(4f, maxFontPx * (safeW / rawW));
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
                Math.max(12f, vw - 32f), maxFontPx, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }

    private static String formatFrameValue(double frames, boolean zeroIsInstant) {
        if (zeroIsInstant && frames <= 0.0) {
            return "0.0F (INSTANT)";
        }
        long ms = Math.round(frames * 1000.0 / REFERENCE_FPS);
        return String.format(Locale.US, "%.1fF (%d ms)", frames, ms);
    }

    private static double clampAndRound(double value, double min, double max) {
        double rounded = Math.round(value * 10.0) / 10.0;
        return Math.clamp(rounded, min, max);
    }

    private static double nsToFrames(long ns) {
        return (ns * REFERENCE_FPS) / 1_000_000_000.0;
    }

    private static long framesToNs(double frames) {
        return Math.round(frames * 1_000_000_000.0 / REFERENCE_FPS);
    }

    private static int parseHexColor(String hex) {
        if (hex == null) return Sdl3UiRenderer.ACCENT_CYAN;
        String clean = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            if (clean.length() == 6) {
                return (Integer.parseInt(clean, 16) << 8) | 0xFF;
            }
            if (clean.length() == 8) {
                return (int) Long.parseLong(clean, 16);
            }
        } catch (NumberFormatException ignored) {}
        return Sdl3UiRenderer.ACCENT_CYAN;
    }

    private static int darken(int rgba) {
        float keep = Math.max(0f, 1f - (float) 0.25);
        int r = (int) (((rgba >>> 24) & 0xFF) * keep);
        int g = (int) (((rgba >>> 16) & 0xFF) * keep);
        int b = (int) (((rgba >>> 8) & 0xFF) * keep);
        return (r << 24) | (g << 16) | (b << 8) | (rgba & 0xFF);
    }
}