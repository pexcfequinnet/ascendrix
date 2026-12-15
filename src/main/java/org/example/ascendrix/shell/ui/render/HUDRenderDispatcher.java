package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.*;
import org.example.ascendrix.core.state.GameTimer;

import java.util.EnumMap;
import java.util.Map;

public class HUDRenderDispatcher {

    private final Map<GameMode, ModeHUDRenderer> renderers = new EnumMap<>(GameMode.class);

    public HUDRenderDispatcher() {
        renderers.put(GameMode.SPRINT, new SprintHUDRenderer());
        renderers.put(GameMode.ULTRA, new UltraHUDRenderer());
        renderers.put(GameMode.MARATHON, new MarathonHUDRenderer());
        renderers.put(GameMode.MASTER, new TgmHUDRenderer("MASTER", Sdl3UiRenderer.ACCENT_BLUE, MasterRuleset.MAX_LEVEL));
        renderers.put(GameMode.MASTER_EXTRA, new TgmHUDRenderer("MASTER EX", 0xA855F7FF, MasterExtraRuleset.MAX_LEVEL));
        renderers.put(GameMode.OVERDRIVE, new TgmHUDRenderer("OVERDRIVE", 0xF97316FF, OverdriveRuleset.MAX_LEVEL));
    }

    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now) {
        render(ui, ruleset, timer, now, false);
    }

    public void render(Sdl3UiRenderer ui, ModeRuleset ruleset, GameTimer timer, long now, boolean isReplay) {
        if (ruleset == null) return;

        ModeHUDRenderer renderer = renderers.get(ruleset.getMode());
        if (renderer != null) {
            renderer.render(ui, ruleset, timer, now, isReplay);
        }
    }
}