package org.example.ascendrix.view.scene;

import org.example.ascendrix.controller.InputController;
import org.example.ascendrix.controller.StorageController;
import org.example.ascendrix.model.input.KeyBindingConfig;
import org.example.ascendrix.model.mechanics.HandlingConfig;
import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.progression.PlayerProfile;
import org.example.ascendrix.model.state.GameSession;
import org.example.ascendrix.view.audio.AudioManager;
import org.example.ascendrix.view.audio.BgmTrack;
import org.example.ascendrix.view.audio.SoundEffect;
import org.example.ascendrix.view.scene.GameScreen.BoardRenderer;

public final class ScreenManager implements ScreenRouter {
    private final Runnable onToggleFullscreen;
    private final Runnable onToggleVsync;
    private final Runnable onQuit;
    private final StorageController storageController;
    private final PlayerProfile playerProfile;
    private final InputController inputController;
    private final AudioManager audioManager;
    private final BoardRenderer boardRenderer;
    private HandlingConfig playerHandling;
    private Screen currentScreen;

//    public ScreenManager(BoardRenderer boardRenderer,
//                         Runnable onToggleFullscreen,
//                         Runnable onQuit) {
//        this(new StorageController(), null, boardRenderer, onToggleFullscreen, () -> {}, onQuit);
//    }
//
//    public ScreenManager(StorageController storageController,
//                         PlayerProfile loadedProfile,
//                         BoardRenderer boardRenderer,
//                         Runnable onToggleFullscreen,
//                         Runnable onQuit) {
//        this(storageController, loadedProfile, boardRenderer, onToggleFullscreen, () -> {}, onQuit);
//    }

    public ScreenManager(StorageController storageController,
                         PlayerProfile loadedProfile,
                         BoardRenderer boardRenderer,
                         Runnable onToggleFullscreen,
                         Runnable onToggleVsync,
                         Runnable onQuit) {
        this.storageController = (storageController != null) ? storageController : new StorageController();
        this.playerProfile = (loadedProfile != null) ? loadedProfile : this.storageController.loadProfile();
        this.boardRenderer = boardRenderer;
        this.onToggleFullscreen = onToggleFullscreen;
        this.onToggleVsync = onToggleVsync;
        this.onQuit = onQuit;

        this.playerHandling = this.storageController.loadHandling();
        this.inputController = new InputController(
                this.playerProfile.getKeyBindingConfig(),
                this.storageController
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
                storageController,
                audioManager,
                this::showOptions
        ));
    }

    @Override
    public void startGame(GameMode mode) {
        inputController.resetState();
        if (audioManager != null) {
            audioManager.stopBgm();
        }
        setScreen(new GameScreen(this, inputController, boardRenderer, mode, getPlayerHandling()));
    }

    @Override
    public void showGameEnd(GameMode mode, GameSession session) {
        if (audioManager != null) {
            audioManager.stopBgm();
        }

        GameSession.GameResult base = session.getRuleset().getResult();
        long elapsedMs = session.getTimer().getElapsedMs();

        setScreen(new GameEndScreen(
                this,
                playerProfile,
                storageController,
                mode,
                session.isCleared(),
                base.displayText(),
                base.asSortValue(),
                elapsedMs
        ));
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
    public StorageController getStorageController() {
        return storageController;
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
    public void updatePlayerHandling(HandlingConfig playerHandling) {
        this.playerHandling = (playerHandling != null)
                ? playerHandling.copy()
                : HandlingConfig.defaultConfig();
        this.storageController.saveHandling(this.playerHandling);
    }
}