package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GameTimer;

public interface ModeHUDRenderer {
    void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now);

    default void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now, boolean isReplay) {
        render(ui, ruleset, timer, now);
    }
}