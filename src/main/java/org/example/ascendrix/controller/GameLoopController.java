package org.example.ascendrix.controller;

import org.example.ascendrix.model.state.GameSession;
import org.example.ascendrix.view.render.Sdl3UiRenderer;
import org.example.ascendrix.view.scene.GameScreen.BoardRenderer;

import java.util.Objects;

public class GameLoopController {

    private static final long INPUT_STEP_NS = 1_000_000L;          // 1000Hz (1ms)
    private static final long SIM_STEP_NS   = 1_000_000_000L / 60L;  // 60Hz (16.67ms)
    private static final long MAX_DELTA_NS  = 100_000_000L;        // 100ms spiral-of-death clamp

    private final GameSession session;
    private final BoardRenderer renderer;
    private final InputController inputController;
    private final Runnable postTickCallback;

    private boolean running = false;
    private long simClockNs = -1L;
    private long lastFrameNs = -1L;
    private long inputAccumNs = 0L;
    private long simAccumNs = 0L;

    public GameLoopController(GameSession session, BoardRenderer renderer) {
        this(session, renderer, null, null);
    }

    public GameLoopController(GameSession session,
                              BoardRenderer renderer,
                              InputController inputController) {
        this(session, renderer, inputController, null);
    }

    public GameLoopController(GameSession session,
                              BoardRenderer renderer,
                              InputController inputController,
                              Runnable postTickCallback) {
        this.session = Objects.requireNonNull(session, "GameSession cannot be null");
        this.renderer = Objects.requireNonNull(renderer, "BoardRenderer cannot be null");
        this.inputController = inputController;
        this.postTickCallback = postTickCallback;
    }

    public void start() {
        long startNs = System.nanoTime();
        resetClock(startNs);
        session.start(startNs);
        running = true;
    }

    public void stop() {
        running = false;
    }

    public void tick(long now) {
        if (!running) return;

        if (lastFrameNs < 0L) {
            resetClock(now);
        }

        if (!session.isPaused()) {
            long rawDelta = Math.max(0L, now - lastFrameNs);
            lastFrameNs = now;

            if (rawDelta > MAX_DELTA_NS) {
                simClockNs += (rawDelta - MAX_DELTA_NS);
                rawDelta = MAX_DELTA_NS;
            }

            inputAccumNs += rawDelta;
            simAccumNs += rawDelta;

            int horizontal = (inputController != null) ? inputController.getHorizontal() : 0;
            boolean softDrop = (inputController != null) && inputController.isSoftDropHeld();

            while (inputAccumNs >= INPUT_STEP_NS) {
                simClockNs += INPUT_STEP_NS;
                session.stepInput(simClockNs, horizontal, softDrop);
                inputAccumNs -= INPUT_STEP_NS;
            }

            while (simAccumNs >= SIM_STEP_NS) {
                session.stepSimulation(simClockNs);
                simAccumNs -= SIM_STEP_NS;
            }

            if (postTickCallback != null) {
                postTickCallback.run();
            }
        } else {
            lastFrameNs = now;
        }
    }

    public void render(Sdl3UiRenderer ui, long now) {
        renderer.render(ui, session, now);
    }

    public void pause() {
        if (inputController != null) {
            inputController.resetState();
        }
        session.pause();
    }

    public void resume() {
        long now = System.nanoTime();
        resetClock(now);
        session.resume(now);
    }

    private void resetClock(long now) {
        lastFrameNs = now;
        simClockNs = now;
        inputAccumNs = 0L;
        simAccumNs = 0L;
    }

    public GameSession getSession() {
        return session;
    }
}