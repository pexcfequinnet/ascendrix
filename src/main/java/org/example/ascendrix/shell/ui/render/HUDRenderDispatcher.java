package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.state.GameTimer;
import org.example.ascendrix.shell.input.KeyBindingConfig;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

public class HUDRenderDispatcher {

    private final Map<GameMode, ModeHUDRenderer> renderers = new EnumMap<>(GameMode.class);
    private final TutorialHUDRenderer tutorialRenderer;

    public HUDRenderDispatcher() {
        this(null);
    }

    public HUDRenderDispatcher(Supplier<KeyBindingConfig> keyBindingSupplier) {
        this.tutorialRenderer = new TutorialHUDRenderer(keyBindingSupplier);

        renderers.put(GameMode.SPRINT,       new SprintHUDRenderer());
        renderers.put(GameMode.ULTRA,        new UltraHUDRenderer());
        renderers.put(GameMode.MARATHON,     new MarathonHUDRenderer());
        renderers.put(GameMode.MASTER,       new TgmHUDRenderer("MASTER",       Sdl3UiRenderer.ACCENT_BLUE, 999));
        renderers.put(GameMode.MASTER_EXTRA, new TgmHUDRenderer("MASTER EXTRA", 0xA855F7FF,                 1500));
        renderers.put(GameMode.OVERDRIVE,    new TgmHUDRenderer("OVERDRIVE",    0xF97316FF,                 2500));
        renderers.put(GameMode.TUTORIAL,     tutorialRenderer);
    }

    public void setKeyBindingSupplier(Supplier<KeyBindingConfig> keyBindingSupplier) {
        tutorialRenderer.setKeyBindingSupplier(keyBindingSupplier);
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