package org.example.ascendrix.view.scene;

import org.example.ascendrix.controller.InputController;
import org.example.ascendrix.controller.StorageController;
import org.example.ascendrix.model.input.KeyBindingConfig;
import org.example.ascendrix.model.mechanics.HandlingConfig;
import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.progression.PlayerProfile;
import org.example.ascendrix.model.state.GameSession;
import org.example.ascendrix.view.audio.AudioManager;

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
    StorageController getStorageController();
    KeyBindingConfig getKeyBindingConfig();
    InputController getInputController();
    AudioManager getAudioManager();
    HandlingConfig getPlayerHandling();
    void updatePlayerHandling(HandlingConfig handling);
}