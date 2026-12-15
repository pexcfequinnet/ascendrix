package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;

public interface Screen {
    default void onEnter() {}
    default void onExit() {}
    default void onFocusLost() {}

    void update(long dtNs);
    void render(Sdl3UiRenderer ui);

    default void onKeyDown(GameKey key, boolean isRepeat) {}
    default void onKeyUp(GameKey key) {}
    default void onTextInput(String text) {}

    /** Receives virtual 1280x720 coordinates already converted from physical window pixels. */
    default void onMouseMove(float vx, float vy) {}
    default void onMouseDown(float vx, float vy, int button) {}
    default void onMouseUp(float vx, float vy, int button) {}
}