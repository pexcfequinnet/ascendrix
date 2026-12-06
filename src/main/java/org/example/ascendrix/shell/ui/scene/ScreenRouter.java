package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.input.InputController;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.core.input.KeyBindingConfig;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.shell.audio.AudioManager;

public interface ScreenRouter {
    void showMenu();
    void showOptions();
    void showModeDetail(GameMode mode);
    void showKeyConfig();
    void startGame(GameMode mode);
    void showGameEnd(GameMode mode, GameSession session);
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
}