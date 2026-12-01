package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.OverdriveRuleset;

public class OverdriveHUDRenderer extends AbstractTgmHUDRenderer {

    private static final int ACCENT_ORANGE = 0xF97316FF;

    public OverdriveHUDRenderer() {
        super("OVERDRIVE", ACCENT_ORANGE, OverdriveRuleset.MAX_LEVEL);
    }
}