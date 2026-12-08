package org.example.ascendrix.shell.audio;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.RollPhase;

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
    MASTER_EXTRA_1("master_extra_1"),
    MASTER_EXTRA_2("master_extra_2"),
    MASTER_EXTRA_3("master_extra_3"),
    MASTER_EXTRA_4("master_extra_4"),
    MASTER_EXTRA_ROLL("master_extra_roll"),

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

    /**
     * Returns true when the current BGM should fade out over 1.0s ahead of an upcoming track change:
     * - Marathon: halfway through the goal before the next track (e.g., 73 lines before Lv 8 / 80 lines)
     * - Master / Master Extra / Overdrive: at x80 when the next 100-level section switches BGM
     */
    public static boolean shouldFadeOutBeforeTransition(GameMode mode,
                                                        int level,
                                                        int lines,
                                                        int speedLevel,
                                                        boolean rollActive,
                                                        RollPhase rollPhase) {
        if (mode == null || rollActive) return false;

        BgmTrack current = resolve(mode, level, speedLevel, false, rollPhase);

        if (mode == GameMode.MARATHON) {
            if (current == MARATHON_1 && lines >= 73) return true;
            if (current == MARATHON_2 && lines >= 143) return true;
            return false;
        }

        if (mode == GameMode.MASTER || mode == GameMode.MASTER_EXTRA || mode == GameMode.OVERDRIVE) {
            if (level % 100 < 80) return false;

            int nextSectionLevel = ((level / 100) + 1) * 100;
            boolean nextIsRoll = (mode == GameMode.MASTER && nextSectionLevel >= 1000)
                    || (mode == GameMode.MASTER_EXTRA && nextSectionLevel >= 1500)
                    || (mode == GameMode.OVERDRIVE && nextSectionLevel >= 2500);

            BgmTrack upcoming = resolve(
                    mode,
                    nextSectionLevel,
                    speedLevel + 1,
                    nextIsRoll,
                    nextIsRoll ? RollPhase.FADING : rollPhase
            );
            return upcoming != current;
        }

        return false;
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

            case MASTER_EXTRA -> {
//                if (rollActive || level >= 1500) yield MASTER_EXTRA_ROLL;
                if (level >= 1000)               yield MASTER_EXTRA_4;
                if (level >= 700)               yield MASTER_EXTRA_3;
                if (level >= 500)                yield MASTER_EXTRA_2;
                yield MASTER_EXTRA_1;
            }

            case OVERDRIVE -> {
//                if (rollActive || level >= 2500) yield OVERDRIVE_ROLL;
                if (level >= 2000)               yield OVERDRIVE_5;
                if (level >= 1500)               yield OVERDRIVE_4;
                if (level >= 1000)                yield OVERDRIVE_3;
                if (level >= 500)                yield OVERDRIVE_2;
                yield OVERDRIVE_1;
            }
        };
    }
}