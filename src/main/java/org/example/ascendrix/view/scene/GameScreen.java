package org.example.ascendrix.view.scene;

import org.example.ascendrix.controller.InputController;
import org.example.ascendrix.model.input.GameKey;
import org.example.ascendrix.model.input.InputBuffer;
import org.example.ascendrix.model.mechanics.HandlingConfig;
import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.mode.ModeFactory;
import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GamePhase;
import org.example.ascendrix.model.state.GameSession;
import org.example.ascendrix.view.audio.AudioManager;
import org.example.ascendrix.view.audio.SoundEffect;
import org.example.ascendrix.view.render.Sdl3UiRenderer;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

public final class GameScreen implements Screen {

    private static final long INPUT_STEP_NS = 1_000_000L;   // 1000 Hz input / DAS / ARR / SDF
    private static final long SIM_STEP_NS   = 16_666_667L;  // 60 Hz physics / gravity

    private static final String[] PAUSE_ITEMS = { "CONTINUE", "RESTART", "MAIN MENU" };

    /** Interface implemented by our SDL3 port of GameRenderer. */
    public interface BoardRenderer {
        void render(Sdl3UiRenderer ui, GameSession session, long nowNs);
    }

    private final ScreenRouter router;
    private final InputController inputController;
    private final GameMode mode;
    private final AudioManager audioManager;

    private final GameSession session;
    private final BoardRenderer boardRenderer;

    private boolean paused = false;
    private boolean terminalAudioPlayed = false;
    private long simClockNs = 0L;
    private long inputAccumNs = 0L;
    private long simAccumNs = 0L;
    private long elapsedLoopNs = 0L;

    // Pause menu state
    private int pauseSelection = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;
    private float pauseBtnStartX, pauseBtnStartY, pauseBtnW, pauseBtnH, pauseBtnGap;

    public GameScreen(ScreenRouter router,
                      InputController inputController,
                      BoardRenderer boardRenderer,
                      GameMode mode) {
        this(router, inputController, boardRenderer, mode, null);
    }

    public GameScreen(ScreenRouter router,
                      InputController inputController,
                      BoardRenderer boardRenderer,
                      GameMode mode,
                      HandlingConfig playerHandling) {
        this.router = router;
        this.inputController = inputController;
        this.boardRenderer = boardRenderer;
        this.mode = mode;
        this.audioManager = (router != null) ? router.getAudioManager() : null;

        // 1. Build Model & Controller pipeline
        InputBuffer inputBuffer = new InputBuffer();
        ModeRuleset ruleset = ModeFactory.create(mode, playerHandling);
        this.session = new GameSession(mode, ruleset, inputBuffer);

        bindSessionAudio();

        // 2. Attach raw SDL3 input controller
        this.inputController.attachSession(session, inputBuffer);
    }

    @Override
    public void onEnter() {
        terminalAudioPlayed = false;
        paused = false;
        simClockNs = System.nanoTime();
        inputAccumNs = 0L;
        simAccumNs = 0L;
        session.start(simClockNs);
    }

    @Override
    public void onExit() {
        inputController.detachSession();
    }

    @Override
    public void onFocusLost() {
        inputController.resetState();
        if (!paused && session.getPhase().isPlayable()) {
            pauseGame();
        }
    }

    @Override
    public void update(long dtNs) {
        long clampedDt = Math.clamp(dtNs, 0L, 100_000_000L);
        elapsedLoopNs += clampedDt;

        if (paused) {
            return;
        }

        inputAccumNs += clampedDt;
        simAccumNs += clampedDt;

        // 1000 Hz Input / DAS / ARR / Soft-Drop step
        while (inputAccumNs >= INPUT_STEP_NS) {
            simClockNs += INPUT_STEP_NS;
            session.stepInput(simClockNs, inputController.getHorizontal(), inputController.isSoftDropHeld());
            inputAccumNs -= INPUT_STEP_NS;
        }

        // 60 Hz GameSession simulation step
        while (simAccumNs >= SIM_STEP_NS) {
            session.stepSimulation(simClockNs);
            simAccumNs -= SIM_STEP_NS;
        }

        syncAudioState();
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        ui.fillBackdrop(0x000000FF);

        // Render board, active/ghost pieces, next/hold queues, and mode HUD
        if (boardRenderer != null) {
            boardRenderer.render(ui, session, elapsedLoopNs);
        }

        if (paused) {
            renderPauseOverlay(ui);
        }
    }

    /* ========================== INPUT & HOTKEYS ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        GamePhase phase = session.getPhase();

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

        if (key == GameKey.ENTER && phase.isTerminal()) {
            finishAndGoToEndScreen();
            return;
        }

        inputController.onKeyDown(key, isRepeat, simClockNs);
    }

    @Override
    public void onKeyUp(GameKey key) {
        inputController.onKeyUp(key);
    }

    private void handlePauseKey(GameKey key) {
        switch (key) {
            case UP, W -> {
                pauseSelection = (pauseSelection - 1 + PAUSE_ITEMS.length) % PAUSE_ITEMS.length;
                playUiClick();
            }
            case DOWN, S, TAB -> {
                pauseSelection = (pauseSelection + 1) % PAUSE_ITEMS.length;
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
        if (!paused) return;

        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            if (Sdl3UiRenderer.hitTest(vx, vy, pauseBtnStartX, by, pauseBtnW, pauseBtnH)) {
                pauseSelection = i;
                break;
            }
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (!paused || button != 1) return;

        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            if (Sdl3UiRenderer.hitTest(vx, vy, pauseBtnStartX, by, pauseBtnW, pauseBtnH)) {
                executePauseSelection(i);
                return;
            }
        }
    }

    private void executePauseSelection(int index) {
        playUiClick();
        switch (index) {
            case 0 -> resumeGame();
            case 1 -> restartGame();
            case 2 -> returnToMenu();
            default -> {}
        }
    }

    /* ========================== AUDIO SYNC ========================== */

    private void bindSessionAudio() {
        if (this.audioManager == null || this.session == null) return;

        this.session.setAudioListener(new GameSession.AudioListener() {
            @Override
            public void onSoundCue(GameSession.SoundCue cue) {
                if (cue == null || cue.name().startsWith("COMBO_")) return;
                try {
                    audioManager.playSe(SoundEffect.valueOf(cue.name()));
                } catch (IllegalArgumentException ex) {
                    System.err.println("[Audio] Unmapped SoundCue: " + cue.name());
                }
            }

            @Override
            public void onCombo(int comboCount) {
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

    private void pauseGame() {
        paused = true;
        pauseSelection = 0;
        inputController.resetState();
        session.pause();
        if (audioManager != null) {
            audioManager.pauseBgm();
        }
    }

    private void resumeGame() {
        paused = false;
        simClockNs = System.nanoTime();
        inputAccumNs = 0L;
        simAccumNs = 0L;
        session.resume(simClockNs);
        if (audioManager != null && session.getPhase().isPlayable()) {
            audioManager.resumeBgm();
        }
    }

    private void restartGame() {
        inputController.resetState();
        if (router != null) {
            router.startGame(mode);
        }
    }

    private void returnToMenu() {
        inputController.resetState();
        if (router != null) {
            router.showMenu();
        }
    }

    private void finishAndGoToEndScreen() {
        inputController.resetState();
        if (router != null) {
            router.showGameEnd(mode, session);
        }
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

        // Dim backdrop across full physical screen
        ui.fillBackdrop(0x000000C8);

        float cardW = 360f;
        float cardH = 320f;
        float cardX = (vw - cardW) * 0.5f;
        float cardY = (vh - cardH) * 0.5f;

        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.ACCENT_CYAN);
        ui.fillRect(cardX, cardY, cardW, 4f, Sdl3UiRenderer.ACCENT_CYAN);

        ui.drawText("P A U S E D", vw * 0.5f, cardY + 34f, 32f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        pauseBtnW = 240f;
        pauseBtnH = 46f;
        pauseBtnGap = 14f;
        pauseBtnStartX = (vw - pauseBtnW) * 0.5f;
        pauseBtnStartY = cardY + 98f;

        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, pauseBtnStartX, by, pauseBtnW, pauseBtnH);
            boolean focused = (pauseSelection == i);
            int fill = (i == 0) ? 0x164E63FF : Sdl3UiRenderer.CARD_ELEVATED;
            ui.drawButton(PAUSE_ITEMS[i], pauseBtnStartX, by, pauseBtnW, pauseBtnH, fill, hovered, focused);
        }
    }
}