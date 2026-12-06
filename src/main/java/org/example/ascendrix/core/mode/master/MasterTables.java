package org.example.ascendrix.core.mode.master;

import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;

public final class MasterTables {

    public static final int MAX_SPEED_LEVEL = 10; // 1 (000-099) .. 10 (900-999)
    private static final double SECTION_LEVEL_SPAN = 100.0;
    private static final long INSTANT_20G_FALL_NS  = 1L;

    public record AREEntry(int speedLevel, long spawnNs, long lineClearNs, long clearAnimNs) {}
    public record HandlingEntry(int speedLevel, long dasNs, long arrNs) {}

    private MasterTables() {}

    public static long framesToNs(double frames) {
        return Math.round(1_000_000_000.0 * frames / 60.0);
    }

    public static int getBaseSpeedLevel(int level) {
        return Math.clamp((level / 100) + 1, 1, MAX_SPEED_LEVEL);
    }

    private static int clampIndex(int speedLevel) {
        return Math.clamp(speedLevel - 1, 0, MAX_SPEED_LEVEL - 1);
    }

    /* ========================== ARE TABLES (SPEED LV 1..10) ========================== */

    private static final AREEntry[] STAGE_1_ARE = {
            new AREEntry(1,  framesToNs(22), framesToNs(20), framesToNs(24)), // 000-099
            new AREEntry(2,  framesToNs(20), framesToNs(18), framesToNs(22)), // 100-199
            new AREEntry(3,  framesToNs(18), framesToNs(16), framesToNs(20)), // 200-299
            new AREEntry(4,  framesToNs(16), framesToNs(14), framesToNs(18)), // 300-399
            new AREEntry(5,  framesToNs(14), framesToNs(12), framesToNs(16)), // 400-499
            new AREEntry(6,  framesToNs(13), framesToNs(11), framesToNs(14)), // 500-599
            new AREEntry(7,  framesToNs(11), framesToNs(9),  framesToNs(13)), // 600-699
            new AREEntry(8,  framesToNs(10), framesToNs(8),  framesToNs(12)), // 700-799
            new AREEntry(9,  framesToNs(9),  framesToNs(7),  framesToNs(10)), // 800-899
            new AREEntry(10, framesToNs(8),  framesToNs(6),  framesToNs(8))   // 900-999
    };

    private static final AREEntry[] STAGE_2_ARE = {
            new AREEntry(1,  framesToNs(18),  framesToNs(16),  framesToNs(20)),
            new AREEntry(2,  framesToNs(16),  framesToNs(14),  framesToNs(18)),
            new AREEntry(3,  framesToNs(14),  framesToNs(12),  framesToNs(16)),
            new AREEntry(4,  framesToNs(12),  framesToNs(10),  framesToNs(14)),
            new AREEntry(5,  framesToNs(11),  framesToNs(9),   framesToNs(12)),
            new AREEntry(6,  framesToNs(9.5), framesToNs(7.5), framesToNs(10)),
            new AREEntry(7,  framesToNs(8.5), framesToNs(6.5), framesToNs(9)),
            new AREEntry(8,  framesToNs(7.5), framesToNs(5.5), framesToNs(8)),
            new AREEntry(9,  framesToNs(6.5), framesToNs(4.5), framesToNs(6.5)),
            new AREEntry(10, framesToNs(6),   framesToNs(4),   framesToNs(6))
    };

    public static void applyARE(ARETimer are, int speedLevel, int stage) {
        if (are == null) return;
        int idx = clampIndex(speedLevel);
        AREEntry entry = (stage >= 2) ? STAGE_2_ARE[idx] : STAGE_1_ARE[idx];
        are.setSpawnDelayNs(entry.spawnNs());
        are.setLineClearDelayNs(entry.lineClearNs());
        are.setClearAnimNs(entry.clearAnimNs());
    }

    /* ========================== HANDLING TABLES (SPEED LV 1..10) ========================== */

    private static final HandlingEntry[] STAGE_1_HANDLING = {
            new HandlingEntry(1,  framesToNs(12.5), framesToNs(1.0)),  // 000-099
            new HandlingEntry(2,  framesToNs(12.0), framesToNs(1.0)),  // 100-199
            new HandlingEntry(3,  framesToNs(11.0), framesToNs(0.9)),  // 200-299
            new HandlingEntry(4,  framesToNs(10.0), framesToNs(0.8)),  // 300-399
            new HandlingEntry(5,  framesToNs(9.0),  framesToNs(0.75)), // 400-499
            new HandlingEntry(6,  framesToNs(8.5),  framesToNs(0.65)), // 500-599
            new HandlingEntry(7,  framesToNs(8.0),  framesToNs(0.55)), // 600-699
            new HandlingEntry(8,  framesToNs(7.5),  framesToNs(0.5)),  // 700-799
            new HandlingEntry(9,  framesToNs(6.5),  framesToNs(0.35)), // 800-899
            new HandlingEntry(10, framesToNs(5.5),  framesToNs(0.25))  // 900-999
    };

    private static final HandlingEntry[] STAGE_2_HANDLING = {
            new HandlingEntry(1,  framesToNs(11.0), framesToNs(0.9)),
            new HandlingEntry(2,  framesToNs(10.0), framesToNs(0.8)),
            new HandlingEntry(3,  framesToNs(9.0),  framesToNs(0.75)),
            new HandlingEntry(4,  framesToNs(8.0),  framesToNs(0.6)),
            new HandlingEntry(5,  framesToNs(7.5),  framesToNs(0.5)),
            new HandlingEntry(6,  framesToNs(6.5),  framesToNs(0.4)),
            new HandlingEntry(7,  framesToNs(6.0),  framesToNs(0.35)),
            new HandlingEntry(8,  framesToNs(5.5),  framesToNs(0.25)),
            new HandlingEntry(9,  framesToNs(5.0),  framesToNs(0.2)),
            new HandlingEntry(10, framesToNs(4.5),  framesToNs(0.15))
    };

    public static void applyHandling(HandlingConfig config, int speedLevel, int stage) {
        if (config == null) return;
        int idx = clampIndex(speedLevel);
        HandlingEntry entry = (stage >= 2) ? STAGE_2_HANDLING[idx] : STAGE_1_HANDLING[idx];
        config.setDasNs(entry.dasNs());
        config.setArrNs(entry.arrNs());
    }

    /* ========================== LOCK DELAY (SPEED LV 1..10) ========================== */

    private static final long[] STAGE_1_LOCK_DELAY = {
            1_150_000_000L, // Spd Lv 1 (000-099)
            1_100_000_000L, // Spd Lv 2 (100-199)
            1_000_000_000L, // Spd Lv 3 (200-299)
            950_000_000L, // Spd Lv 4 (300-399)
            900_000_000L, // Spd Lv 5 (400-499)
            800_000_000L, // Spd Lv 6 (500-599)
            700_000_000L, // Spd Lv 7 (600-699)
            600_000_000L, // Spd Lv 8 (700-799)
            475_000_000L, // Spd Lv 9 (800-899)
            350_000_000L  // Spd Lv 10 (900-999)
    };

    private static final long[] STAGE_2_LOCK_DELAY = {
            950_000_000L, // Spd Lv 1
            900_000_000L, // Spd Lv 2
            825_000_000L, // Spd Lv 3
            750_000_000L, // Spd Lv 4
            650_000_000L, // Spd Lv 5
            550_000_000L, // Spd Lv 6
            475_000_000L, // Spd Lv 7
            400_000_000L, // Spd Lv 8
            350_000_000L, // Spd Lv 9
            300_000_000L  // Spd Lv 10
    };

    public static long getLockDelay(int speedLevel, int stage) {
        int idx = clampIndex(speedLevel);
        return (stage >= 2) ? STAGE_2_LOCK_DELAY[idx] : STAGE_1_LOCK_DELAY[idx];
    }

    /* ========================== GRAVITY (SPEED LV 1..10) ========================== */

    private static final long[][] GRAVITY_TABLE = {
            {1_000_000_000L, 165_000_000L}, // Spd Lv 1 (000-099)
            {165_000_000L,    47_000_000L}, // Spd Lv 2 (100-199)
            {47_000_000L,     11_000_000L}, // Spd Lv 3 (200-299)
            {1_000_000L,         833_000L}, // Spd Lv 4 (300-399: near 20G)
            {1L,                       1L}, // Spd Lv 5 (400-499: 20G)
            {1L,                       1L}, // Spd Lv 6 (500-599: 20G)
            {1L,                       1L}, // Spd Lv 7 (600-699: 20G)
            {1L,                       1L}, // Spd Lv 8 (700-799: 20G)
            {1L,                       1L}, // Spd Lv 9 (800-899: 20G)
            {1L,                       1L}  // Spd Lv 10 (900-999: 20G)
    };

    public static long getGravity(int speedLevel, int levelWithinSection, int stage) {
        if (stage >= 2) {
            return INSTANT_20G_FALL_NS;
        }
        long[] entry = GRAVITY_TABLE[clampIndex(speedLevel)];
        double t = Math.clamp(levelWithinSection / SECTION_LEVEL_SPAN, 0.0, 1.0);
        return Math.max((long) (entry[0] + t * (entry[1] - entry[0])), INSTANT_20G_FALL_NS);
    }

    public static void applyGravity(GravityModel gravity, int speedLevel, int levelWithinSection, int stage) {
        if (gravity == null) return;
        long fallNs = getGravity(speedLevel, levelWithinSection, stage);
        if (fallNs <= INSTANT_20G_FALL_NS) {
            gravity.setG(20.0);
        } else {
            gravity.setFallNs(fallNs);
        }
    }
}