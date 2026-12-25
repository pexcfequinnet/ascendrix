package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.mechanics.HandlingConfig;

public enum GameMode {
    SPRINT("40 LINES", "#00C8C8", true),
    ULTRA("ULTRA", "#FFA726", false),
    MARATHON("MARATHON", "#66BB6A", false),
    MASTER("MASTER", "#42A5F5", false),
    MASTER_EXTRA("MASTER EXTRA", "#AB47BC", false),
    OVERDRIVE("OVERDRIVE", "#EF5350", false),
    TUTORIAL("TUTORIAL", "#26C6DA", false);

    private final String displayName;
    private final String accentColor;
    private final boolean allowsCustomHandling;

    GameMode(String displayName, String accentColor, boolean allowsCustomHandling) {
        this.displayName = displayName;
        this.accentColor = accentColor;
        this.allowsCustomHandling = allowsCustomHandling;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAccentColor() {
        return accentColor;
    }

    public boolean allowsCustomHandling() {
        return allowsCustomHandling;
    }

    public boolean isPseudoMode() {
        return this == TUTORIAL;
    }

    public ModeRuleset createRuleset() {
        return createRuleset(null);
    }

    public ModeRuleset createRuleset(HandlingConfig playerHandling) {
        HandlingConfig resolved = (allowsCustomHandling && playerHandling != null)
                ? playerHandling
                : null;

        return switch (this) {
            case SPRINT       -> SprintRuleset.create(resolved);
            case ULTRA        -> UltraRuleset.create(resolved);
            case MARATHON     -> MarathonRuleset.create(resolved);
            case MASTER       -> MasterRuleset.create();
            case MASTER_EXTRA -> MasterExtraRuleset.create();
            case OVERDRIVE    -> OverdriveRuleset.create();
            case TUTORIAL     -> TutorialRuleset.create();
        };
    }
}