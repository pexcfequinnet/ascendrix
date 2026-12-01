package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.MasterRuleset;

public class MasterHUDRenderer extends AbstractTgmHUDRenderer {

    public MasterHUDRenderer() {
        super("MASTER", Sdl3UiRenderer.ACCENT_BLUE, MasterRuleset.MAX_LEVEL);
    }
}