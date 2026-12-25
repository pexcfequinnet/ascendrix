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

    // Master Extra (4 section tracks, continues through credits)
    MASTER_EXTRA_1("master_extra_1"),
    MASTER_EXTRA_2("master_extra_2"),
    MASTER_EXTRA_3("master_extra_3"),
    MASTER_EXTRA_4("master_extra_4"),

    // Overdrive (5 section tracks, continues through credits)
    OVERDRIVE_1("overdrive_1"),
    OVERDRIVE_2("overdrive_2"),
    OVERDRIVE_3("overdrive_3"),
    OVERDRIVE_4("overdrive_4"),
    OVERDRIVE_5("overdrive_5");

    private final String fileStem;

    BgmTrack(String fileStem) {
        this.fileStem = fileStem;
    }

    public String getFileStem() {
        return fileStem;
    }

    /**
     * Returns true when the current BGM should fade out over 1.0s ahead of an upcoming track change:
     * - Marathon: halfway through the goal before the next track
     * - Master / Master Extra / Overdrive: at x70 when the next 100-level section enters a new major BGM tier
     */
    public static boolean shouldFadeOutBeforeTransition(GameMode mode,
                                                        int level,
                                                        int lines,
                                                        int bgmSpeedLevel,
                                                        boolean rollActive,
                                                        RollPhase rollPhase) {
        return shouldFadeOutBeforeTransition(mode, level, lines, bgmSpeedLevel, bgmSpeedLevel, rollActive, rollPhase);
    }

    /**
     * Overload that accepts both section-locked bgmSpeedLevel (for the currently playing track)
     * and live speedLevel (so a COOL jump of +2 at x80 still triggers the fade-out before x00).
     */
    public static boolean shouldFadeOutBeforeTransition(GameMode mode,
                                                        int level,
                                                        int lines,
                                                        int bgmSpeedLevel,
                                                        int liveSpeedLevel,
                                                        boolean rollActive,
                                                        RollPhase rollPhase) {
        if (mode == null || rollActive) return false;

        BgmTrack current = resolve(mode, level, bgmSpeedLevel, false, rollPhase);

        if (mode == GameMode.MARATHON) {
            if (current == MARATHON_1 && lines >= 73) return true;
            return current == MARATHON_2 && lines >= 143;
        }

        if (mode == GameMode.MASTER || mode == GameMode.MASTER_EXTRA || mode == GameMode.OVERDRIVE) {
            if (level % 100 < 70) return false;

            int nextSectionLevel = ((level / 100) + 1) * 100;
            int nextBgmSpeedLevel = Math.min(Math.max(bgmSpeedLevel + 1, liveSpeedLevel), 10);
            boolean nextIsRoll = (mode == GameMode.MASTER && nextSectionLevel >= 1000);

            BgmTrack upcoming = resolve(
                    mode,
                    nextSectionLevel,
                    nextBgmSpeedLevel,
                    nextIsRoll,
                    nextIsRoll ? RollPhase.FADING : rollPhase
            );
            return upcoming != current;
        }

        return false;
    }

    public static BgmTrack resolve(GameMode mode,
                                   int level,
                                   int bgmSpeedLevel,
                                   boolean rollActive,
                                   RollPhase rollPhase) {
        if (mode == null) return MENU;

        return switch (mode) {
            case TUTORIAL -> MENU;
            case SPRINT   -> SPRINT;
            case ULTRA    -> ULTRA;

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
                if (bgmSpeedLevel >= 8 || level >= 700) yield MASTER_3;
                if (bgmSpeedLevel >= 6 || level >= 500) yield MASTER_2;
                yield MASTER_1;
            }

            case MASTER_EXTRA -> {
                if (level >= 1000) yield MASTER_EXTRA_4;
                if (level >= 700)  yield MASTER_EXTRA_3;
                if (level >= 500)  yield MASTER_EXTRA_2;
                yield MASTER_EXTRA_1;
            }

            case OVERDRIVE -> {
                if (level >= 2000) yield OVERDRIVE_5;
                if (level >= 1500) yield OVERDRIVE_4;
                if (level >= 1000) yield OVERDRIVE_3;
                if (level >= 500)  yield OVERDRIVE_2;
                yield OVERDRIVE_1;
            }
        };
    }

    public boolean isLooping() {
        return this != MASTER_ROLL_FADING && this != MASTER_ROLL_INVISIBLE;
    }
}