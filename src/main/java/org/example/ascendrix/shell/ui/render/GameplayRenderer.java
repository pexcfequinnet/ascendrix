package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.state.GameSession;

public interface GameplayRenderer {
    void render(Sdl3UiRenderer ui, GameSession session, long nowNs);
    default void render(Sdl3UiRenderer ui, GameSession session, long nowNs, boolean isReplay) {
        render(ui, session, nowNs);
    }
}