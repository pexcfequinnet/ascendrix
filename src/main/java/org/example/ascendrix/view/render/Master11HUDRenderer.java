package org.example.ascendrix.view.render;

import org.example.ascendrix.model.mode.Master11Ruleset;

public class Master11HUDRenderer extends AbstractTgmHUDRenderer {

    private static final int ACCENT_PURPLE = 0xA855F7FF;

    public Master11HUDRenderer() {
        super("MASTER 1.1", ACCENT_PURPLE, Master11Ruleset.MAX_LEVEL);
    }
}