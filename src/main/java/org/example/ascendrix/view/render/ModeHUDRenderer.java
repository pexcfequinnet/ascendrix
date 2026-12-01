package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.ModeRuleset;
import org.example.ascendrix.model.state.GameTimer;

public interface ModeHUDRenderer {
    void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now);
}