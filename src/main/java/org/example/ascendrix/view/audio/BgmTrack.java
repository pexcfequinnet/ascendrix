package org.example.ascendrix.view.audio;

import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.mode.shared.RollPhase;

public enum BgmTrack {
    MENU("menu"),

    // Single-track modes
    SPRINT("sprint"),
    ULTRA("ultra"),

    // Marathon (Levels 1-20)
    MARATHON_1("marathon_1"),
    MARATHON_2("marathon_2"),
    MARATHON_3("marathon_3"),

    // Master 1.0 (3 main tracks + 2 roll tracks)
    MASTER_1("master_1"),
    MASTER_2("master_2"),
    MASTER_3("master_3"),
    MASTER_ROLL_FADING("master_roll_fading"),
    MASTER_ROLL_INVISIBLE("master_roll_invisible"),

    // Master 1.1 (Speed Levels 1-7 + Roll)
    MASTER_11_1("master_11_1"),
    MASTER_11_2("master_11_2"),
    MASTER_11_3("master_11_3"),
    MASTER_11_4("master_11_4"),
    MASTER_11_ROLL("master_11_roll"),

    // Overdrive (Speed Levels + Ultimate Roll)
    OVERDRIVE_1("overdrive_1"),
    OVERDRIVE_2("overdrive_2"),
    OVERDRIVE_3("overdrive_3"),
    OVERDRIVE_4("overdrive_4"),
    OVERDRIVE_5("overdrive_5"),
    OVERDRIVE_ROLL("overdrive_roll");

    private final String fileStem;

    BgmTrack(String fileStem) {
        this.fileStem = fileStem;
    }

    public String getFileStem() {
        return fileStem;
    }

    public static BgmTrack resolve(GameMode mode, int level, int speedLevel, boolean rollActive, RollPhase rollPhase) {
        if (mode == null) return MENU;

        return switch (mode) {
            case SPRINT -> SPRINT;
            case ULTRA  -> ULTRA;

            case MARATHON -> {
                if (level >= 15) yield MARATHON_3;
                if (level >= 8)  yield MARATHON_2;
                yield MARATHON_1;
            }

            case MASTER -> {
                if (rollActive) {
                    yield (rollPhase == RollPhase.INVISIBLE)
                            ? MASTER_ROLL_INVISIBLE
                            : MASTER_ROLL_FADING;
                }
                if (speedLevel >= 3 || level >= 700) yield MASTER_3;
                if (speedLevel == 2 || level >= 500) yield MASTER_2;
                yield MASTER_1;
            }

            case MASTER_11 -> {
                if (rollActive || level >= 1500) yield MASTER_11_ROLL;
                if (level >= 1000)               yield MASTER_11_4;
                if (level >= 700)               yield MASTER_11_3;
                if (level >= 500)                yield MASTER_11_2;
                yield MASTER_11_1;
            }

            case OVERDRIVE -> {
                if (rollActive || level >= 2000) yield OVERDRIVE_ROLL;
                if (level >= 1700)               yield OVERDRIVE_5;
                if (level >= 1400)               yield OVERDRIVE_4;
                if (level >= 1000)                yield OVERDRIVE_3;
                if (level >= 500)                yield OVERDRIVE_2;
                yield OVERDRIVE_1;
            }
        };
    }
}