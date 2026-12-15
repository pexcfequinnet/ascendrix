package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.InputController;
import org.example.ascendrix.shell.input.KeyBindingConfig;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.audio.AudioManager;

public interface ScreenRouter {
    void showMenu();
    void showOptions();
    void showModeDetail(GameMode mode);
    void showKeyConfig();
    void showReplay();
    void startGame(GameMode mode);
    void startReplay(ReplayData replay);
    void showGameEnd(GameMode mode, GameSession session);
    default void showGameEnd(GameMode mode, GameSession session, ReplayData completedReplay) {
        showGameEnd(mode, session);
    }
    void toggleFullscreen();
    default void toggleVsync() {}
    void quit();
    default void playBackAudio() {}
    default void playHoverAudio() {}
    PlayerProfile getPlayerProfile();
    StorageAdapter getStorageController();
    KeyBindingConfig getKeyBindingConfig();
    InputController getInputController();
    AudioManager getAudioManager();
    HandlingConfig getPlayerHandling();
    void updatePlayerHandling(HandlingConfig handling);
    void showModeSelect();

    GameEndOverlay createGameEndOverlay(GameMode mode, GameSession session, ReplayData completedReplay);
}