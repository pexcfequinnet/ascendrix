package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.replay.ReplayPlayer;
import org.example.ascendrix.core.replay.ReplayRecorder;
import org.example.ascendrix.core.state.GamePhase;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.shell.input.InputBuffer;
import org.example.ascendrix.shell.input.InputController;
import org.example.ascendrix.shell.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.shell.ui.render.FractalPreset;
import org.example.ascendrix.shell.ui.render.GameplayRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class GameScreen implements Screen {

    private static final long INPUT_STEP_NS  = 1_000_000L;     // 1000 Hz input / DAS / ARR / SDF
    private static final long SIM_STEP_NS    = 16_666_667L;    // 60 Hz physics / gravity (1 frame)
    private static final long BASE_SIM_NS    = 1_000_000_000L; // Deterministic simulation epoch
    private static final long DEFAULT_POST_WIPE_DELAY_NS = 2_000_000_000L; // 2.0s wait after wipe completes


    // Replay controls card (bottom-right panel, aligned with NEXT panel at x=836 and board bottom at y=680)
    private static final float[] PLAYBACK_SPEEDS = { 0.25f, 0.5f, 1.0f, 2.0f, 4.0f };
    private static final int DEFAULT_SPEED_INDEX = 2; // 1.0x
    private static final float REPLAY_CARD_X = 836f;
    private static final float REPLAY_CARD_Y = 592f;
    private static final float REPLAY_CARD_W = 420f;
    private static final float REPLAY_CARD_H = 88f;

    private static final float REPLAY_BAR_W  = REPLAY_CARD_W - 32f;
    private static final float REPLAY_BAR_H  = 8f;
    private static final float REPLAY_BAR_X  = REPLAY_CARD_X + 16f;
    private static final float REPLAY_BAR_Y  = REPLAY_CARD_Y + 18f;

    private final ScreenRouter router;
    private final InputController inputController;
    private final GameMode mode;
    private final AudioManager audioManager;
    private final GameplayRenderer gameplayRenderer;

    private GameSession session;
    private InputBuffer inputBuffer;
    private GameEndOverlay endOverlay = null;
    // Fractal BG
    private GameSession trackedFractalSession;
    private int lastFractalSection = -1;
    private int lastFractalLevel = -1;
    private int latchedFractalSpeedLevel = 1;

    // Replay recording (live) vs playback (replay)
    private final ReplayRecorder replayRecorder;
    private final ReplayPlayer replayPlayer;
    private int playbackSpeedIndex = DEFAULT_SPEED_INDEX;
    private float playbackSpeed = PLAYBACK_SPEEDS[DEFAULT_SPEED_INDEX];
    private boolean seeking = false;
    private boolean scrubbingBar = false;

    private boolean paused = false;
    private boolean terminalAudioPlayed = false;
    private long simClockNs = 0L;
    private long inputAccumNs = 0L;
    private long simAccumNs = 0L;
    private long replayPlayStartSimNs = -1L; // Simulation tick where Ready-Go ended (-1 during initial countdown)

    // Pause menu state
    private int pauseSelection = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;
    private float pauseBtnStartX, pauseBtnStartY, pauseBtnW, pauseBtnH, pauseBtnGap;

    // Board wipe
    private long postWipeDelayNs   = DEFAULT_POST_WIPE_DELAY_NS;
    private long postWipeElapsedNs = 0L;

    /** Live gameplay constructor (records deterministic replay). */
    public GameScreen(ScreenRouter router,
                      InputController inputController,
                      GameplayRenderer gameplayRenderer,
                      GameMode mode,
                      HandlingConfig playerHandling) {
        this.router = router;
        this.inputController = inputController;
        this.gameplayRenderer = gameplayRenderer;
        this.mode = mode;
        this.audioManager = (router != null) ? router.getAudioManager() : null;

        long rngSeed = ThreadLocalRandom.current().nextLong();
        HandlingConfig activeHandling = (playerHandling != null)
                ? playerHandling.copy()
                : HandlingConfig.defaultConfig();

        this.inputBuffer = new InputBuffer();
        ModeRuleset ruleset = mode.createRuleset(activeHandling);
        this.session = new GameSession(mode, ruleset, rngSeed);
        this.replayRecorder = new ReplayRecorder(mode, rngSeed, activeHandling);
        this.replayPlayer = null;

        bindSessionAudio();
    }

    /** Replay playback constructor (drives GameSession deterministically from ReplayData). */
    public GameScreen(ScreenRouter router,
                      InputController inputController,
                      GameplayRenderer gameplayRenderer,
                      ReplayData replay) {
        this.router = router;
        this.inputController = inputController;
        this.gameplayRenderer = gameplayRenderer;
        this.mode = replay.getMode();
        this.audioManager = (router != null) ? router.getAudioManager() : null;
        this.replayRecorder = null;
        this.replayPlayer = new ReplayPlayer(replay);

        initReplaySession(replay);
    }

    private String[] getPauseItems() {
        if (mode == GameMode.TUTORIAL) {
            return new String[]{ "CONTINUE", "RESTART", "SKIP TUTORIAL", "MAIN MENU" };
        }
        return new String[]{ "CONTINUE", "RESTART", "MAIN MENU" };
    }

    private void attachReplayPlacementVerifier() {
        session.setPieceLockListener((idx, nowNs, type, x, y, rot, blocks, cleared) -> {
            if (!replayPlayer.verifyPlacement(idx, type, x, y, rot)) {
                var placements = replayPlayer.getReplay().getPlacements();
                if (idx >= 0 && idx < placements.size()) {
                    var exp = placements.get(idx);
                    System.err.printf("[Replay] Desync at #%d: expected=(%s,%d,%d,r%d) actual=(%s,%d,%d,r%d)%n",
                            idx, exp.type(), exp.x(), exp.y(), exp.rotation(), type, x, y, rot);
                } else {
                    System.err.printf("[Replay] Desync at #%d: actual=(%s,%d,%d,r%d)%n",
                            idx, type, x, y, rot);
                }
            }
        });
    }

    private void initReplaySession(ReplayData replay) {
        HandlingConfig replayHandling = replay.getHandling();
        this.inputBuffer = new InputBuffer();
        ModeRuleset ruleset = mode.createRuleset(replayHandling);
        this.session = new GameSession(mode, ruleset, replay.getRngSeed());
        bindSessionAudio();
        attachReplayPlacementVerifier();
    }

    private boolean isReplayMode() {
        return replayPlayer != null;
    }

    @Override
    public void onEnter() {
        simClockNs = BASE_SIM_NS;
        replayPlayStartSimNs = -1L;
        terminalAudioPlayed = false;
        paused = false;
        playbackSpeedIndex = DEFAULT_SPEED_INDEX;
        playbackSpeed = PLAYBACK_SPEEDS[playbackSpeedIndex];
        inputAccumNs = 0L;
        simAccumNs = 0L;
        endOverlay = null;
        postWipeElapsedNs = 0L;
        if (isReplayMode()) {
            attachReplayPlacementVerifier();
        } else {
            inputController.attachSession(session, inputBuffer);
            if (replayRecorder != null) {
                session.setPieceLockListener(replayRecorder::recordPieceLock);
            }
        }
        session.start(simClockNs);
    }

    @Override
    public void onExit() {
        scrubbingBar = false;
        if (!isReplayMode()) {
            inputController.detachSession();
        }
    }

    @Override
    public void onFocusLost() {
        scrubbingBar = false;
        if (!isReplayMode()) {
            if (replayRecorder != null) {
                replayRecorder.releaseAll(simClockNs);
            }
            resetInputState();
        }
    }

    public void setPostWipeDelayMs(long delayMs) {
        long safeMs = Math.clamp(delayMs, 0L, Long.MAX_VALUE / 1_000_000L);
        this.postWipeDelayNs = safeMs * 1_000_000L;
    }

    @Override
    public void update(long dtNs) {
        long clampedDt = Math.clamp(dtNs, 0L, 100_000_000L);

        if (isReplayMode()) {
            if (playbackSpeed <= 0.0f || scrubbingBar) {
                return;
            }
            stepFrame((long) (clampedDt * playbackSpeed));
            syncAudioState();
            return;
        }

        if (paused) {
            return;
        }

        if (session.getPhase().isTerminal()) {
            if (session.isClearWipeAnimating()) {
                stepFrame(clampedDt);
            } else {
                simClockNs += clampedDt; // Keeps LineClearAnimator shards falling smoothly
                if (endOverlay == null) {
                    if (postWipeElapsedNs < postWipeDelayNs) {
                        postWipeElapsedNs += clampedDt;
                    }
                    if (postWipeElapsedNs >= postWipeDelayNs && router != null) {
                        inputController.resetState();
                        endOverlay = router.createGameEndOverlay(mode, session, buildCompletedReplay());
                    }
                } else {
                    endOverlay.update(clampedDt);
                }
            }
            syncAudioState();
            return;
        }

        stepFrame(clampedDt);
        syncAudioState();
    }

    private void stepFrame(long deltaNs) {
        inputAccumNs += deltaNs;
        while (inputAccumNs >= INPUT_STEP_NS) {
            simClockNs += INPUT_STEP_NS;
            inputAccumNs -= INPUT_STEP_NS;
            simAccumNs += INPUT_STEP_NS;

            if (!isReplayMode() || replayPlayStartSimNs >= 0L) {
                stepSingleInputTick(simClockNs);
            }

            if (simAccumNs >= SIM_STEP_NS) {
                boolean wasCountdown = (session.getPhase() == GamePhase.COUNTDOWN);
                session.stepSimulation(simClockNs);
                simAccumNs -= SIM_STEP_NS;

                // Ready-Go just finished -> start recording or replay timeline at 0:00.00
                if (wasCountdown && session.getPhase() != GamePhase.COUNTDOWN) {
                    if (isReplayMode()) {
                        replayPlayStartSimNs = simClockNs;
                        replayPlayer.begin(replayPlayStartSimNs);
                        replayPlayer.feedUpTo(simClockNs, session);
                    } else if (replayRecorder != null) {
                        replayRecorder.begin(simClockNs);
                    }
                }
            }
        }
    }

    private void stepSingleInputTick(long tickNs) {
        if (isReplayMode()) {
            replayPlayer.feedUpTo(tickNs, session);
            session.stepInput(
                    tickNs,
                    replayPlayer.getHorizontalDir(session),
                    replayPlayer.isSoftDropHeld(session)
            );
        } else {
            drainInputBufferToSession(tickNs);
            session.stepInput(
                    tickNs,
                    inputController.getHorizontal(),
                    inputController.isSoftDropHeld()
            );
        }
    }

    private void drainInputBufferToSession(long tickNs) {
        InputBuffer.TimedInput event;
        while ((event = inputBuffer.pollActionUpTo(tickNs)) != null) {
            GamePhase phase = session.getPhase();
            if (phase.isTerminal() || phase == GamePhase.PAUSED) {
                continue;
            }

            boolean canAct = session.canControlPiece();
            switch (event.action()) {
                case LEFT       -> { if (canAct) session.move(-1, event.timestampNs()); }
                case RIGHT      -> { if (canAct) session.move(1, event.timestampNs()); }
                case ROTATE_CCW -> { if (canAct) session.rotate(RotationDirection.CCW, event.timestampNs()); }
                case ROTATE_CW  -> { if (canAct) session.rotate(RotationDirection.CW, event.timestampNs()); }
                case ROTATE_180 -> { if (canAct) session.rotate(RotationDirection.FLIP, event.timestampNs()); }
                case HOLD       -> { if (canAct) session.hold(event.timestampNs()); }
                case HARD_DROP  -> { if (canAct) session.hardDrop(event.timestampNs()); }
                case SOFT_DROP  -> {}
            }
        }
        session.setHeldIRS(inputController.getHeldIRS());
        session.setHoldHeld(inputBuffer.isHoldHeld());
    }

    private void stepReplayFrames(int frameDelta) {
        if (!isReplayMode() || frameDelta == 0) return;

        playbackSpeed = 0.0f;

        // If still in initial Ready-Go, jump straight into gameplay
        if (replayPlayStartSimNs < 0L) {
            seekReplayTo(frameDelta > 0 ? SIM_STEP_NS : 0L);
            return;
        }

        if (frameDelta > 0) {
            if (session.getPhase().isTerminal()) return;
            long totalNs = replayPlayer.getTotalDurationNs();
            long targetSimNs = Math.min(replayPlayStartSimNs + totalNs, simClockNs + frameDelta * SIM_STEP_NS);
            long deltaNs = Math.max(0L, targetSimNs - simClockNs);
            if (deltaNs > 0L) {
                seeking = true;
                try {
                    stepFrame(deltaNs);
                } finally {
                    seeking = false;
                }
                syncAudioState();
            }
        } else {
            long currentOffset = Math.max(0L, simClockNs - replayPlayStartSimNs);
            seekReplayTo(currentOffset + frameDelta * SIM_STEP_NS);
        }
    }

    private void stepPlaybackSpeed(int delta) {
        playbackSpeedIndex = Math.clamp(playbackSpeedIndex + delta, 0, PLAYBACK_SPEEDS.length - 1);
        playbackSpeed = PLAYBACK_SPEEDS[playbackSpeedIndex];
    }

    private static String formatPlaybackSpeed(float speed) {
        if (speed == 0.25f) return "0.25x";
        if (speed == 0.5f)  return "0.5x";
        return String.format(Locale.US, "%.0fx", speed);
    }

    /* ========================== REPLAY SEEKING ========================== */

    private void seekReplayTo(long targetOffsetNs) {
        if (!isReplayMode()) return;

        long totalNs = replayPlayer.getTotalDurationNs();
        long clampedOffset = Math.clamp(targetOffsetNs, 0L, totalNs);

        seeking = true;
        try {
            initReplaySession(replayPlayer.getReplay());
            simClockNs = BASE_SIM_NS;
            replayPlayStartSimNs = -1L;
            inputAccumNs = 0L;
            simAccumNs = 0L;

            session.start(BASE_SIM_NS);

            // 1. Advance silently through Ready-Go so seeking can never land in COUNTDOWN
            while (session.getPhase() == GamePhase.COUNTDOWN) {
                simClockNs += INPUT_STEP_NS;
                simAccumNs += INPUT_STEP_NS;
                if (simAccumNs >= SIM_STEP_NS) {
                    session.stepSimulation(simClockNs);
                    simAccumNs -= SIM_STEP_NS;
                }
            }

            replayPlayStartSimNs = simClockNs;
            replayPlayer.begin(replayPlayStartSimNs);
            replayPlayer.feedUpTo(simClockNs, session);

            // 2. Advance gameplay up to targetOffsetNs
            long targetSimNs = replayPlayStartSimNs + clampedOffset;
            while (simClockNs < targetSimNs && !session.getPhase().isTerminal()) {
                simClockNs += INPUT_STEP_NS;
                simAccumNs += INPUT_STEP_NS;

                replayPlayer.feedUpTo(simClockNs, session);
                session.stepInput(
                        simClockNs,
                        replayPlayer.getHorizontalDir(session),
                        replayPlayer.isSoftDropHeld(session)
                );

                if (simAccumNs >= SIM_STEP_NS) {
                    session.stepSimulation(simClockNs);
                    simAccumNs -= SIM_STEP_NS;
                }
            }

            terminalAudioPlayed = session.getPhase().isTerminal();
            if (audioManager != null && terminalAudioPlayed) {
                audioManager.stopBgm();
            }
        } finally {
            seeking = false;
        }
    }

    private void seekReplayToRatio(float ratio) {
        long totalNs = replayPlayer.getTotalDurationNs();
        seekReplayTo((long) (Math.clamp(ratio, 0f, 1f) * totalNs));
    }

    /* ========================== RENDERING ========================== */

    @Override
    public void render(Sdl3UiRenderer ui) {
        FractalPreset preset;
        if (session != null) {
            ModeRuleset ruleset = session.getRuleset();
            int latchedSpeed = resolveLatchedFractalSpeedLevel(session, ruleset);
            preset = FractalPreset.resolve(mode, ruleset, session.getPhase(), latchedSpeed);
        } else {
            preset = FractalPreset.forModePreview(mode);
        }
        ui.drawFractalBackdrop(preset);

        if (gameplayRenderer != null) {
            gameplayRenderer.render(ui, session, simClockNs, isReplayMode());
        }

        if (isReplayMode()) {
            renderReplayControlsHud(ui);
        } else if (endOverlay != null) {
            endOverlay.render(ui);
        } else if (paused) {
            renderPauseOverlay(ui);
        }
    }

    private void renderReplayControlsHud(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;

        // Top-right Replay Badge
        float badgeW = 240f;
        float badgeH = 38f;
        float badgeX = vw - badgeW - 24f;
        float badgeY = 20f;
        ui.fillRect(badgeX, badgeY, badgeW, badgeH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(badgeX, badgeY, badgeW, badgeH, 1.5f, Sdl3UiRenderer.ACCENT_CYAN);

        String speedLabel = (playbackSpeed <= 0.0f)
                ? "REPLAY [PAUSED]"
                : "REPLAY [" + formatPlaybackSpeed(playbackSpeed) + "]";
        drawCenteredFittedText(ui, speedLabel, badgeX + badgeW * 0.5f, badgeY + badgeH * 0.5f,
                badgeW - 20f, 15f, Sdl3UiRenderer.ACCENT_CYAN);

        // Bottom-right Scrubber Card (zero board overlap)
        ui.fillRect(REPLAY_CARD_X, REPLAY_CARD_Y, REPLAY_CARD_W, REPLAY_CARD_H, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(REPLAY_CARD_X, REPLAY_CARD_Y, REPLAY_CARD_W, REPLAY_CARD_H, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        float progress = replayPlayer.getProgressRatio(simClockNs);
        ui.fillRect(REPLAY_BAR_X, REPLAY_BAR_Y, REPLAY_BAR_W, REPLAY_BAR_H, Sdl3UiRenderer.CARD_ELEVATED);
        ui.fillRect(REPLAY_BAR_X, REPLAY_BAR_Y, REPLAY_BAR_W * progress, REPLAY_BAR_H, Sdl3UiRenderer.ACCENT_CYAN);
        ui.strokeRect(REPLAY_BAR_X, REPLAY_BAR_Y, REPLAY_BAR_W, REPLAY_BAR_H, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

        float thumbX = REPLAY_BAR_X + REPLAY_BAR_W * progress - 4f;
        ui.fillRect(thumbX, REPLAY_BAR_Y - 4f, 8f, REPLAY_BAR_H + 8f, Sdl3UiRenderer.TEXT_PRIMARY);

        float cardCenterX = REPLAY_CARD_X + REPLAY_CARD_W * 0.5f;
        float maxTextW = REPLAY_CARD_W - 24f;
        String line1 = session.getPhase().isTerminal()
                ? "FINISHED  -  [LEFT/RIGHT] FRAME"
                : "[SPACE] PAUSE   [LEFT/RIGHT] FRAME";
        String line2 = session.getPhase().isTerminal()
                ? "[0] RESTART   [ENTER/ESC] EXIT"
                : "[UP/DOWN] SPEED   [0] RESET   [ESC] EXIT";

        drawCenteredFittedText(ui, line1, cardCenterX, REPLAY_CARD_Y + 46f,
                maxTextW, 11f, Sdl3UiRenderer.TEXT_SECONDARY);
        drawCenteredFittedText(ui, line2, cardCenterX, REPLAY_CARD_Y + 66f,
                maxTextW, 11f, Sdl3UiRenderer.TEXT_SECONDARY);
    }

    /* ========================== INPUT & HOTKEYS ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        GamePhase phase = session.getPhase();

        if (isReplayMode()) {
            handleReplayKeyDown(key, phase);
            return;
        }

        if (endOverlay != null) {
            endOverlay.onKeyDown(key, isRepeat);
            return;
        }

        if (key == GameKey.ESCAPE) {
            if (paused) {
                resumeGame();
            } else if (phase == GamePhase.COUNTDOWN || phase.isPlayable()) {
                pauseGame();
            }
            return;
        }

        if (paused) {
            handlePauseKey(key);
            return;
        }

        long eventTs = simClockNs + INPUT_STEP_NS;
        if (!isRepeat && replayRecorder != null && router != null && router.getKeyBindingConfig() != null) {
            InputAction action = router.getKeyBindingConfig().getActionForKey(key);
            if (action != null) {
                replayRecorder.recordActionDown(eventTs, action);
            }
        }
        inputController.onKeyDown(key, isRepeat, eventTs);
    }

    @Override
    public void onKeyUp(GameKey key) {
        if (isReplayMode() || endOverlay != null) {
            return;
        }

        long eventTs = simClockNs + INPUT_STEP_NS;
        if (replayRecorder != null && router != null && router.getKeyBindingConfig() != null) {
            InputAction action = router.getKeyBindingConfig().getActionForKey(key);
            if (action != null) {
                replayRecorder.recordActionUp(eventTs, action);
            }
        }
        inputController.onKeyUp(key);
    }

    private void handleReplayKeyDown(GameKey key, GamePhase phase) {
        if (key == null) return;
        switch (key) {
            case SPACE -> playbackSpeed = (playbackSpeed <= 0.0f)
                    ? PLAYBACK_SPEEDS[playbackSpeedIndex]
                    : 0.0f;
            case LEFT, A -> stepReplayFrames(-1);
            case RIGHT, D -> stepReplayFrames(1);
            case UP, W -> stepPlaybackSpeed(1);
            case DOWN, S -> stepPlaybackSpeed(-1);
            case DIGIT0 -> seekReplayToRatio(0.0f);
            case ENTER -> {
                if (phase.isTerminal() && router != null) {
                    router.showReplay();
                }
            }
            case ESCAPE -> {
                if (router != null) {
                    router.showReplay();
                }
            }
            default -> {}
        }
    }

    private void handlePauseKey(GameKey key) {
        String[] items = getPauseItems();
        switch (key) {
            case UP, W -> {
                pauseSelection = (pauseSelection - 1 + items.length) % items.length;
                playUiClick();
            }
            case DOWN, S, TAB -> {
                pauseSelection = (pauseSelection + 1) % items.length;
                playUiClick();
            }
            case ENTER, SPACE -> executePauseSelection(pauseSelection);
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        if (isReplayMode() && scrubbingBar) {
            seekReplayToRatio((vx - REPLAY_BAR_X) / REPLAY_BAR_W);
            return;
        }

        if (endOverlay != null) {
            endOverlay.onMouseMove(vx, vy);
            return;
        }

        if (!paused) return;

        String[] items = getPauseItems();
        for (int i = 0; i < items.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            if (Sdl3UiRenderer.hitTest(vx, vy, pauseBtnStartX, by, pauseBtnW, pauseBtnH)) {
                pauseSelection = i;
                break;
            }
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        if (isReplayMode()) {
            if (Sdl3UiRenderer.hitTest(vx, vy, REPLAY_BAR_X - 8f, REPLAY_BAR_Y - 12f,
                    REPLAY_BAR_W + 16f, REPLAY_BAR_H + 24f)) {
                scrubbingBar = true;
                seekReplayToRatio((vx - REPLAY_BAR_X) / REPLAY_BAR_W);
            }
            return;
        }

        if (endOverlay != null) {
            endOverlay.onMouseDown(vx, vy, button);
            return;
        }

        if (!paused) return;

        String[] items = getPauseItems();
        for (int i = 0; i < items.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            if (Sdl3UiRenderer.hitTest(vx, vy, pauseBtnStartX, by, pauseBtnW, pauseBtnH)) {
                executePauseSelection(i);
                return;
            }
        }
    }

    @Override
    public void onMouseUp(float vx, float vy, int button) {
        if (button == 1) {
            scrubbingBar = false;
        }
    }

    private void executePauseSelection(int index) {
        playUiClick();
        if (mode == GameMode.TUTORIAL) {
            switch (index) {
                case 0 -> resumeGame();
                case 1 -> restartGame();
                case 2 -> skipTutorial();
                case 3 -> returnToMenu();
                default -> {}
            }
        } else {
            switch (index) {
                case 0 -> resumeGame();
                case 1 -> restartGame();
                case 2 -> returnToMenu();
                default -> {}
            }
        }
    }

    /* ========================== AUDIO SYNC ========================== */

    private void bindSessionAudio() {
        if (this.audioManager == null || this.session == null) return;

        this.session.setAudioListener(new GameSession.AudioListener() {
            @Override
            public void onSoundCue(GameSession.SoundCue cue) {
                if (seeking || cue == null || cue.name().startsWith("COMBO_")) return;
                try {
                    audioManager.playSe(SoundEffect.valueOf(cue.name()));
                } catch (IllegalArgumentException ex) {
                    System.err.println("[Audio] Unmapped SoundCue: " + cue.name());
                }
            }

            @Override
            public void onCombo(int comboCount) {
                if (seeking) return;
                audioManager.playCombo(comboCount);
            }
        });
    }

    private void syncAudioState() {
        if (audioManager == null) return;
        GamePhase phase = session.getPhase();
        if (phase.isTerminal()) {
            if (!terminalAudioPlayed) {
                terminalAudioPlayed = true;
                audioManager.stopBgm();
                audioManager.playSe(session.isCleared() ? SoundEffect.MODE_CLEAR : SoundEffect.GAME_OVER);
            }
            return;
        }

        if (!phase.isPlayable()) {
            return;
        }

        ModeRuleset ruleset = session.getRuleset();
        if (ruleset.isRollIntroAnimating() || ruleset.isTorikanFailed()) {
            audioManager.stopBgm();
            return;
        }

        int level = ruleset.getHUDState().getLevel();
        int speedLevel = ruleset.getSpeedLevel();
        boolean rollActive = phase == GamePhase.ROLL || ruleset.isRollActive();
        audioManager.updateModeBgm(
                mode,
                level,
                speedLevel,
                rollActive,
                ruleset.getRollPhase()
        );
    }

    /* ========================== PAUSE / NAVIGATION ========================== */

    private void resetInputState() {
        inputController.resetState();
        if (session != null) {
            session.clearIRS();
            session.setHoldHeld(false);
        }
    }

    private void pauseGame() {
        paused = true;
        pauseSelection = 0;
        if (replayRecorder != null) {
            replayRecorder.releaseAll(simClockNs);
        }
        resetInputState();
        session.pause(simClockNs);
        if (audioManager != null) {
            audioManager.pauseBgm();
        }
    }

    private void resumeGame() {
        paused = false;
        inputAccumNs = 0L;
        simAccumNs = 0L;
        session.resume(simClockNs);
        if (audioManager != null && session.getPhase().isPlayable()) {
            audioManager.resumeBgm();
        }
    }

    private void restartGame() {
        resetInputState();
        if (router != null) {
            router.startGame(mode);
        }
    }

    private void skipTutorial() {
        resetInputState();
        if (audioManager != null) {
            audioManager.stopBgm();
        }
        if (router != null) {
            var profile = router.getPlayerProfile();
            if (profile != null && profile.markTutorialCompleted() && router.getStorageController() != null) {
                router.getStorageController().saveProfile(profile);
            }
            router.showModeSelect();
        }
    }

    private void returnToMenu() {
        resetInputState();
        if (router != null) {
            router.showMenu();
        }
    }

    private ReplayData buildCompletedReplay() {
        if (replayRecorder == null) return null;
        GameResult result = session.getRuleset().getResult();
        long elapsedMs = (result.elapsedMs() > 0L)
                ? result.elapsedMs()
                : session.getTimer().getElapsedMs(simClockNs);
        return replayRecorder.buildReplay(
                "PLAYER",
                System.currentTimeMillis(),
                result.displayText(),
                elapsedMs
        );
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }

    /* ========================== PAUSE OVERLAY UI ========================== */

    private void renderPauseOverlay(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;

        ui.fillBackdrop(0x000000C8);

        String[] items = getPauseItems();
        pauseBtnW = 280f;
        pauseBtnH = 46f;
        pauseBtnGap = 14f;

        float cardW = 400f;
        float cardH = 124f + items.length * (pauseBtnH + pauseBtnGap);
        float cardX = (vw - cardW) * 0.5f;
        float cardY = (vh - cardH) * 0.5f;

        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.ACCENT_CYAN);
        ui.fillRect(cardX, cardY, cardW, 4f, Sdl3UiRenderer.ACCENT_CYAN);

        drawCenteredFittedText(ui, "P A U S E D", vw * 0.5f, cardY + 50f, cardW - 48f, 28f);

        pauseBtnStartX = (vw - pauseBtnW) * 0.5f;
        pauseBtnStartY = cardY + 98f;

        for (int i = 0; i < items.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, pauseBtnStartX, by, pauseBtnW, pauseBtnH);
            boolean focused = (pauseSelection == i);
            int fill = (i == 0) ? 0x164E63FF : Sdl3UiRenderer.CARD_ELEVATED;
            drawPauseButton(ui, items[i], by, fill, hovered, focused);
        }
    }

    private static void drawCenteredFittedText(Sdl3UiRenderer ui,
                                               String text,
                                               float centerX,
                                               float centerY,
                                               float maxWidth,
                                               float maxFontPx) {
        drawCenteredFittedText(ui, text, centerX, centerY, maxWidth, maxFontPx, Sdl3UiRenderer.TEXT_PRIMARY);
    }

    private static void drawCenteredFittedText(Sdl3UiRenderer ui,
                                               String text,
                                               float centerX,
                                               float centerY,
                                               float maxWidth,
                                               float maxFontPx,
                                               int rgba) {
        float rawW = ui.measureTextWidth(text, maxFontPx);
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(9f, maxFontPx * (maxWidth / rawW));
        ui.drawText(text, centerX, centerY - fontPx * 0.5f, fontPx, rgba, Align.CENTER);
    }

    private void drawPauseButton(Sdl3UiRenderer ui,
                                 String label,
                                 float y,
                                 int fillRgba,
                                 boolean hovered,
                                 boolean focused) {
        int bg = hovered ? Sdl3UiRenderer.brighten(fillRgba, 0.14f) : fillRgba;
        ui.fillRect(pauseBtnStartX, y, pauseBtnW, pauseBtnH, bg);
        int border = (focused || hovered) ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE;
        ui.strokeRect(pauseBtnStartX, y, pauseBtnW, pauseBtnH, focused ? 2.0f : 1.0f, border);

        drawCenteredFittedText(ui, label,
                pauseBtnStartX + pauseBtnW * 0.5f,
                y + pauseBtnH * 0.5f,
                Math.max(10f, pauseBtnW - 24f),
                16f);
    }
    /* ========================== FRACTAL BACKGROUND ========================== */
    private int resolveLatchedFractalSpeedLevel(GameSession currentSession, ModeRuleset ruleset) {
        if (mode != GameMode.MASTER || ruleset == null) {
            trackedFractalSession = currentSession;
            lastFractalSection = -1;
            lastFractalLevel = -1;
            latchedFractalSpeedLevel = (ruleset != null) ? ruleset.getSpeedLevel() : 1;
            return latchedFractalSpeedLevel;
        }

        int level = (ruleset.getHUDState() != null) ? ruleset.getHUDState().getLevel() : 0;
        int currentSection = Math.max(0, level) / 100;
        int liveSpeed = ruleset.getSpeedLevel();

        // Re-latch on new session, crossing an x00 boundary, or moving backward (restart / debug jump)
        if (currentSession != trackedFractalSession
                || currentSection != lastFractalSection
                || level < lastFractalLevel) {
            trackedFractalSession = currentSession;
            lastFractalSection = currentSection;
            latchedFractalSpeedLevel = liveSpeed;
        }
        lastFractalLevel = level;
        return latchedFractalSpeedLevel;
    }
}