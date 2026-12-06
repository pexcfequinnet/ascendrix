package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.input.GameKey;
import org.example.ascendrix.core.input.InputBuffer;
import org.example.ascendrix.core.input.InputController;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GamePhase;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.GameplayRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public final class GameScreen implements Screen {

    private static final long INPUT_STEP_NS = 1_000_000L;   // 1000 Hz input / DAS / ARR / SDF
    private static final long SIM_STEP_NS   = 16_666_667L;  // 60 Hz physics / gravity

    private static final String[] PAUSE_ITEMS = { "CONTINUE", "RESTART", "MAIN MENU" };

    private final ScreenRouter router;
    private final InputController inputController;
    private final GameMode mode;
    private final AudioManager audioManager;

    private final GameSession session;
    private final InputBuffer inputBuffer;
    private final GameplayRenderer gameplayRenderer;

    private boolean paused = false;
    private boolean terminalAudioPlayed = false;
    private long simClockNs = 0L;
    private long inputAccumNs = 0L;
    private long simAccumNs = 0L;

    // Pause menu state
    private int pauseSelection = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;
    private float pauseBtnStartX, pauseBtnStartY, pauseBtnW, pauseBtnH, pauseBtnGap;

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

        this.inputBuffer = new InputBuffer();
        ModeRuleset ruleset = mode.createRuleset(playerHandling);
        this.session = new GameSession(mode, ruleset, this.inputBuffer);

        bindSessionAudio();
    }

    @Override
    public void onEnter() {
        terminalAudioPlayed = false;
        paused = false;
        simClockNs = System.nanoTime();
        inputAccumNs = 0L;
        simAccumNs = 0L;
        inputController.attachSession(session, inputBuffer);
        session.start(simClockNs);
    }

    @Override
    public void onExit() {
        inputController.detachSession(session);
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

        // Pass simClockNs so GameTimer and HUD callout fades match the simulation clock
        if (gameplayRenderer != null) {
            gameplayRenderer.render(ui, session, simClockNs);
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

        ui.fillBackdrop(0x000000C8);

        float cardW = 400f;
        float cardH = 320f;
        float cardX = (vw - cardW) * 0.5f;
        float cardY = (vh - cardH) * 0.5f;

        ui.fillRect(cardX, cardY, cardW, cardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(cardX, cardY, cardW, cardH, 1.5f, Sdl3UiRenderer.ACCENT_CYAN);
        ui.fillRect(cardX, cardY, cardW, 4f, Sdl3UiRenderer.ACCENT_CYAN);

        drawFittedText(ui, "P A U S E D", vw * 0.5f, cardY + 50f,
                cardW - 48f, 28f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        pauseBtnW = 280f;
        pauseBtnH = 46f;
        pauseBtnGap = 14f;
        pauseBtnStartX = (vw - pauseBtnW) * 0.5f;
        pauseBtnStartY = cardY + 98f;

        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            float by = pauseBtnStartY + i * (pauseBtnH + pauseBtnGap);
            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, pauseBtnStartX, by, pauseBtnW, pauseBtnH);
            boolean focused = (pauseSelection == i);
            int fill = (i == 0) ? 0x164E63FF : Sdl3UiRenderer.CARD_ELEVATED;
            drawFittedButton(ui, PAUSE_ITEMS[i], pauseBtnStartX, by, pauseBtnW, pauseBtnH,
                    fill, hovered, focused, 16f);
        }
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
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(10f, maxFontPx * (maxWidth / rawW));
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