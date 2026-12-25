package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.RollPhase;
import org.example.ascendrix.core.state.GamePhase;
import org.example.ascendrix.core.state.HUDState;

public record FractalPreset(
        int patternId,
        float r, float g, float b,
        float zoom,
        float speed,
        float intensity,
        float decolor
) {
    // Pattern IDs (shared identically between GPU shader & CpuFractalWorker)
    public static final int PAT_JULIA      = 0;  // Group A: Sprint, Marathon 1
    public static final int PAT_PHOENIX    = 1;  // Group A: Ultra
    public static final int PAT_MULTIBROT3 = 2;  // Group A: Marathon 2
    public static final int PAT_BURNING    = 3;  // Group A: Marathon 3
    public static final int PAT_NEWTON3    = 4;  // Group B: Master 1, Master Extra 1
    public static final int PAT_NOVA4      = 5;  // Group B: Master 2, Master Extra 2
    public static final int PAT_STALKS     = 6;  // Group B: Master 3, Master Extra 3
    public static final int PAT_RINGS      = 7;  // Group B: Master Roll, Master Extra 4/Roll
    public static final int PAT_IFS_HEX    = 8;  // Group C: Overdrive 1
    public static final int PAT_APOLLONIAN = 9;  // Group C: Overdrive 2
    public static final int PAT_KALISET    = 10; // Group C: Overdrive 3
    public static final int PAT_HYPERKALI  = 11; // Group C: Overdrive 4
    public static final int PAT_FBM        = 12; // Group C: Overdrive 5/Roll, Tutorial, Menu

    public static final FractalPreset MENU = rgb(PAT_FBM, 0x06B6D4, 1.0f, 0.25f, 0.48f, 0.0f);

    public static FractalPreset resolve(GameMode mode, ModeRuleset ruleset, GamePhase phase) {
        int speedLevel = (ruleset != null) ? ruleset.getSpeedLevel() : 1;
        return resolve(mode, ruleset, phase, speedLevel);
    }

    public static FractalPreset resolve(GameMode mode,
                                        ModeRuleset ruleset,
                                        GamePhase phase,
                                        int latchedSpeedLevel) {
        if (mode == null) {
            return MENU;
        }
        if (ruleset == null) {
            return forModePreview(mode);
        }

        HUDState hud = ruleset.getHUDState();
        int level = (hud != null) ? hud.getLevel() : 0;
        int linesCleared = (hud != null) ? hud.getLinesCleared() : 0;
        long timeMs = (hud != null) ? hud.getTimeMs() : 0L; // Ultra stores remainingMs here
        int speedLevel = (mode == GameMode.MASTER) ? latchedSpeedLevel : ruleset.getSpeedLevel();
        boolean decolorActive = ruleset.isDecolorActive();
        boolean rollActive = (phase == GamePhase.ROLL) || ruleset.isRollActive();
        boolean invisible = ruleset.isInvisible() || ruleset.getRollPhase() == RollPhase.INVISIBLE;

        return resolve(mode, level, linesCleared, timeMs, speedLevel, decolorActive, rollActive, invisible);
    }

    /** Signature backdrop for ModeSelectScreen / ModeDetailScreen / GameEndScreen. */
    public static FractalPreset forModePreview(GameMode mode) {
        if (mode == null) {
            return MENU;
        }
        FractalPreset base = resolve(mode, 0, 0, 0L, 1, false, false, false);
        // Slightly calmer behind menu cards so text stays crisp
        return new FractalPreset(
                base.patternId(),
                base.r(), base.g(), base.b(),
                base.zoom(),
                base.speed() * 0.72f,
                Math.min(base.intensity(), 0.62f),
                0.0f
        );
    }

    public static FractalPreset resolve(GameMode mode,
                                        int level,
                                        int linesCleared,
                                        long remainingMs,
                                        int speedLevel,
                                        boolean decolorActive,
                                        boolean rollActive,
                                        boolean invisible) {
        if (mode == null) {
            return MENU;
        }

        return switch (mode.name()) {
            case "SPRINT" -> {
                int sprintLines = Math.max(linesCleared, level);
                float boost = (sprintLines >= 30) ? 1.45f : 1.0f;
                yield rgb(PAT_JULIA, 0x00C8C8, 1.45f, 0.42f * boost, 0.85f, 0.0f);
            }
            case "ULTRA" -> {
                float urgency = (remainingMs > 0L && remainingMs <= 30_000L) ? 1.65f : 1.0f;
                yield rgb(PAT_PHOENIX, 0xFFA726, 1.35f, 0.35f * urgency, 0.85f, 0.0f);
            }
            case "MARATHON" -> {
                if (level >= 15) yield rgb(PAT_BURNING,    0xFF1A1A, 1.60f, 0.58f, 1.25f, 0.0f); // Sharp crimson
                if (level >= 8)  yield rgb(PAT_MULTIBROT3, 0xFFD600, 1.42f, 0.42f, 0.78f, 0.0f); // Vivid gold
                yield rgb(PAT_JULIA, 0x22C55E, 1.45f, 0.26f, 0.62f, 0.0f);                       // Clean emerald
            }
            case "MASTER" -> {
                if (rollActive) {
                    yield invisible
                            ? rgb(PAT_FBM,   0x64748B, 1.05f, 0.20f, 0.28f, 1.00f)  // Section 6: Invisible Roll (dark monochrome mist)
                            : rgb(PAT_RINGS, 0x90A4AE, 1.20f, 0.28f, 0.42f, 0.65f); // Section 5: Fading Roll (dim cool steel-silver)
                }
                if (level >= 900)                    yield rgb(PAT_RINGS,   0xC2E0FF, 1.22f, 0.62f, 0.82f, 0.0f); // Section 4: Glacial climax (900-999)
                if (speedLevel >= 8 || level >= 700) yield rgb(PAT_STALKS,  0x5B2EFF, 1.30f, 0.54f, 1.40f, 0.0f); // Section 3: Electric indigo
                if (speedLevel >= 6 || level >= 500) yield rgb(PAT_NOVA4,   0x2962FF, 1.35f, 0.42f, 1.12f, 0.0f); // Section 2: Deep cobalt
                yield rgb(PAT_NEWTON3, 0x2196F3, 1.40f, 0.30f, 0.72f, 0.0f);                                      // Section 1: Clean azure
            }
            case "MASTER_EXTRA" -> {
                if (rollActive || level >= 1000) {
                    float dec = decolorActive ? 1.0f : (rollActive ? 0.15f : 0.0f);
                    float dim = rollActive ? 0.48f : 0.72f;
                    yield rgb(PAT_RINGS, 0xAB47BC, 1.15f, 0.48f, dim, dec);
                }
                if (level >= 700) yield rgb(PAT_STALKS,  0xEC407A, 1.25f, 0.58f, 0.92f, 0.0f);
                if (level >= 500) yield rgb(PAT_NOVA4,   0xBA68C8, 1.35f, 0.45f, 0.88f, 0.0f);
                yield rgb(PAT_NEWTON3, 0xAB47BC, 1.40f, 0.34f, 0.85f, 0.0f);
            }
            case "OVERDRIVE" -> {
                if (rollActive || level >= 2500) {
                    float dim = invisible ? 0.32f : 0.42f;
                    yield rgb(PAT_FBM, 0xEF5350, 1.25f, 0.58f, dim, decolorActive ? 1.0f : 0.25f);
                }
                if (level >= 2000) {
                    float dim = invisible ? 0.34f : 0.48f;
                    yield rgb(PAT_FBM, 0xEF5350, 1.25f, 0.52f, dim, decolorActive ? 1.0f : 0.0f);
                }
                if (level >= 1500) {
                    int hex = decolorActive ? 0xB0BEC5 : 0xEF5350;
                    yield rgb(PAT_HYPERKALI, hex, 1.30f, 0.60f, 0.70f, decolorActive ? 1.0f : 0.0f);
                }
                if (level >= 1000) {
                    yield rgb(PAT_KALISET, 0xCFD8DC, 1.25f, 0.52f, 0.75f, 1.0f);
                }
                if (level >= 500) {
                    yield rgb(PAT_APOLLONIAN, 0xFF3D00, 1.30f, 0.55f, 0.90f, 0.0f);
                }
                yield rgb(PAT_IFS_HEX, 0xEF5350, 1.40f, 0.46f, 0.90f, 0.0f);
            }
            case "TUTORIAL" -> rgb(PAT_FBM, 0x26C6DA, 1.0f, 0.22f, 0.52f, 0.0f);
            default -> MENU;
        };
    }

    private static FractalPreset rgb(int patternId, int hex, float zoom, float speed, float intensity, float decolor) {
        return new FractalPreset(
                patternId,
                ((hex >>> 16) & 0xFF) / 255f,
                ((hex >>> 8) & 0xFF) / 255f,
                (hex & 0xFF) / 255f,
                zoom,
                speed,
                intensity,
                decolor
        );
    }
}