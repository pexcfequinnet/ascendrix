package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.InputController;
import org.example.ascendrix.shell.input.KeyBindingConfig;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.SprintRuleset;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.BgmTrack;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.GameplayRenderer;

public final class ScreenManager implements ScreenRouter {
    private final Runnable onToggleFullscreen;
    private final Runnable onToggleVsync;
    private final Runnable onQuit;
    private final StorageAdapter storageAdapter;
    private final PlayerProfile playerProfile;
    private final InputController inputController;
    private final AudioManager audioManager;
    private final GameplayRenderer gameplayRenderer;
    private HandlingConfig playerHandling;
    private Screen currentScreen;

    public ScreenManager(StorageAdapter storageAdapter,
                         PlayerProfile loadedProfile,
                         GameplayRenderer gameplayRenderer,
                         Runnable onToggleFullscreen,
                         Runnable onToggleVsync,
                         Runnable onQuit) {
        this.storageAdapter = (storageAdapter != null) ? storageAdapter : new StorageAdapter();
        this.playerProfile = (loadedProfile != null) ? loadedProfile : this.storageAdapter.loadProfile();
        this.gameplayRenderer = gameplayRenderer;
        this.onToggleFullscreen = onToggleFullscreen;
        this.onToggleVsync = onToggleVsync;
        this.onQuit = onQuit;

        this.playerHandling = this.storageAdapter.loadHandling();
        this.inputController = new InputController(
                this.playerProfile.getKeyBindingConfig(),
                this.storageAdapter
        );
        this.audioManager = new AudioManager(this.playerProfile);
    }

    public Screen getCurrentScreen() {
        return currentScreen;
    }

    public void setScreen(Screen newScreen) {
        if (newScreen == null) return;
        if (currentScreen != null) {
            currentScreen.onExit();
        }
        currentScreen = newScreen;
        currentScreen.onEnter();
    }

    @Override
    public void showMenu() {
        if (audioManager != null) {
            audioManager.playBgm(BgmTrack.MENU);
        }
        setScreen(new MenuScreen(this));
    }

    @Override
    public void showOptions() {
        setScreen(new OptionScreen(this));
    }

    @Override
    public void showModeDetail(GameMode mode) {
        setScreen(new ModeDetailScreen(this, mode));
    }

    @Override
    public void showKeyConfig() {
        setScreen(new KeyConfigScreen(
                getKeyBindingConfig(),
                storageAdapter,
                audioManager,
                this::showOptions
        ));
    }

    @Override
    public void showReplay() {
        if (audioManager != null) {
            audioManager.playBgm(BgmTrack.MENU);
        }
        setScreen(new ReplayScreen(this, storageAdapter));
    }

    @Override
    public void startGame(GameMode mode) {
        inputController.resetState();
        if (audioManager != null) {
            audioManager.stopBgm();
        }
        setScreen(new GameScreen(this, inputController, gameplayRenderer, mode, getPlayerHandling()));
    }

    @Override
    public void startReplay(ReplayData replay) {
        if (replay == null) return;
        inputController.resetState();
        if (audioManager != null) {
            audioManager.stopBgm();
        }
        setScreen(new GameScreen(this, inputController, gameplayRenderer, replay));
    }

    @Override
    public void showGameEnd(GameMode mode, GameSession session) {
        showGameEnd(mode, session, null);
    }

    @Override
    public void showGameEnd(GameMode mode, GameSession session, ReplayData completedReplay) {
        if (audioManager != null) {
            audioManager.stopBgm();
        }
        setScreen(createGameEndOverlay(mode, session, completedReplay));
    }

    @Override
    public GameEndOverlay createGameEndOverlay(GameMode mode, GameSession session, ReplayData completedReplay) {
        GameResult result = session.getResult();
        long elapsedMs = (result != null && result.elapsedMs() > 0L)
                ? result.elapsedMs()
                : session.getTimer().getElapsedMs();

        double pps = 0.0;
        if (session.getRuleset() instanceof SprintRuleset sprint && elapsedMs > 0L) {
            pps = (sprint.getPiecesPlaced() * 1000.0) / elapsedMs;
        }

        return new GameEndOverlay(
                pps,
                session.getTotalLines(),
                this,
                playerProfile,
                storageAdapter,
                mode,
                session.isCleared(),
                result,
                completedReplay
        );
    }

    @Override
    public void toggleFullscreen() {
        if (onToggleFullscreen != null) {
            onToggleFullscreen.run();
        }
    }

    @Override
    public void toggleVsync() {
        if (onToggleVsync != null) {
            onToggleVsync.run();
        }
    }

    @Override
    public void quit() {
        if (onQuit != null) {
            onQuit.run();
        }
    }

    @Override
    public void playBackAudio() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_BACK);
        }
    }

    @Override
    public void playHoverAudio() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_HOVER);
        }
    }

    @Override
    public PlayerProfile getPlayerProfile() {
        return playerProfile;
    }

    @Override
    public StorageAdapter getStorageController() {
        return storageAdapter;
    }

    @Override
    public KeyBindingConfig getKeyBindingConfig() {
        return playerProfile.getKeyBindingConfig();
    }

    @Override
    public InputController getInputController() {
        return inputController;
    }

    @Override
    public AudioManager getAudioManager() {
        return audioManager;
    }

    @Override
    public HandlingConfig getPlayerHandling() {
        if (playerHandling == null) {
            playerHandling = HandlingConfig.defaultConfig();
        }
        return playerHandling;
    }

    @Override
    public void showModeSelect() {
        setScreen(new ModeSelectScreen(this));
    }

    @Override
    public void updatePlayerHandling(HandlingConfig playerHandling) {
        this.playerHandling = (playerHandling != null)
                ? playerHandling.copy()
                : HandlingConfig.defaultConfig();
        this.storageAdapter.saveHandling(this.playerHandling);
    }
}