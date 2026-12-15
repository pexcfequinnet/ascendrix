package org.example.ascendrix.core.mode.overdrive;

import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GarbageSpawner;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;

public final class OverdriveTables {

    public static final int SECTION_COUNT = 25;

    public record AREEntry(int sectionIndex, long spawnNs, long lineClearNs, long clearAnimNs) {}
    public record HandlingEntry(int sectionIndex, long dasNs, long arrNs) {}
    public record FadeEntry(int sectionIndex, long delayNs, long durationNs) {}

    private OverdriveTables() {}

    public static long framesToNs(double frames) {
        return Math.round(1_000_000_000.0 * frames / 60.0);
    }

    public static long secondsToNs(double seconds) {
        return Math.round(seconds * 1_000_000_000.0);
    }

    public static int getSectionIndex(int level) {
        return Math.clamp(level / 100, 0, SECTION_COUNT); // 0..24 = sections, 25 = Lv 2500 Roll
    }

    public static int getSpeedLevel(int level) {
        return getSectionIndex(level) + 1; // 1..26
    }

    /* ========================== 25-SECTION + ROLL ARE TABLE ========================== */

    private static final AREEntry[] SECTION_ARE_TABLE = {
            // Tier 1: 0000-0499
            new AREEntry(0,  framesToNs(12.00), framesToNs(5.00), framesToNs(5.00)), // 0000-0099
            new AREEntry(1,  framesToNs(11.75), framesToNs(4.90), framesToNs(4.90)), // 0100-0199
            new AREEntry(2,  framesToNs(11.50), framesToNs(4.80), framesToNs(4.80)), // 0200-0299
            new AREEntry(3,  framesToNs(11.25), framesToNs(4.70), framesToNs(4.70)), // 0300-0399
            new AREEntry(4,  framesToNs(11.00), framesToNs(4.60), framesToNs(4.60)), // 0400-0499

            // Spike 1 (Lv 500 Torikan pass): -1.75F ARE / -0.85F Line ARE / -0.95F Clear
            new AREEntry(5,  framesToNs(9.25),  framesToNs(3.75), framesToNs(3.65)), // 0500-0599
            new AREEntry(6,  framesToNs(9.10),  framesToNs(3.68), framesToNs(3.58)), // 0600-0699
            new AREEntry(7,  framesToNs(8.95),  framesToNs(3.61), framesToNs(3.51)), // 0700-0799
            new AREEntry(8,  framesToNs(8.80),  framesToNs(3.54), framesToNs(3.44)), // 0800-0899
            new AREEntry(9,  framesToNs(8.65),  framesToNs(3.47), framesToNs(3.37)), // 0900-0999

            // Spike 2 (Lv 1000 Torikan pass): -1.65F ARE / -0.77F Line ARE / -0.82F Clear
            new AREEntry(10, framesToNs(7.00),  framesToNs(2.70), framesToNs(2.55)), // 1000-1099
            new AREEntry(11, framesToNs(6.90),  framesToNs(2.65), framesToNs(2.50)), // 1100-1199
            new AREEntry(12, framesToNs(6.80),  framesToNs(2.60), framesToNs(2.45)), // 1200-1299
            new AREEntry(13, framesToNs(6.70),  framesToNs(2.55), framesToNs(2.40)), // 1300-1399
            new AREEntry(14, framesToNs(6.60),  framesToNs(2.50), framesToNs(2.35)), // 1400-1499

            // Spike 3 (Lv 1500 phase): -1.30F ARE / -0.65F Line ARE / -0.65F Clear
            new AREEntry(15, framesToNs(5.30),  framesToNs(1.85), framesToNs(1.70)), // 1500-1599
            new AREEntry(16, framesToNs(5.23),  framesToNs(1.81), framesToNs(1.66)), // 1600-1699
            new AREEntry(17, framesToNs(5.16),  framesToNs(1.77), framesToNs(1.62)), // 1700-1799
            new AREEntry(18, framesToNs(5.09),  framesToNs(1.73), framesToNs(1.58)), // 1800-1899
            new AREEntry(19, framesToNs(5.02),  framesToNs(1.69), framesToNs(1.54)), // 1900-1999

            // Spike 4 (Lv 2000 Torikan pass): -0.82F ARE / -0.49F Line ARE / -0.39F Clear
            new AREEntry(20, framesToNs(4.20),  framesToNs(1.20), framesToNs(1.15)), // 2000-2099
            new AREEntry(21, framesToNs(4.16),  framesToNs(1.16), framesToNs(1.12)), // 2100-2199
            new AREEntry(22, framesToNs(4.12),  framesToNs(1.12), framesToNs(1.09)), // 2200-2299
            new AREEntry(23, framesToNs(4.08),  framesToNs(1.08), framesToNs(1.06)), // 2300-2399
            new AREEntry(24, framesToNs(4.04),  framesToNs(1.04), framesToNs(1.03)), // 2400-2499
            new AREEntry(25, framesToNs(4.00),  framesToNs(1.00), framesToNs(1.00))  // 2500 Roll
    };

    public static void applySectionARE(ARETimer are, int sectionIdx) {
        if (are == null) return;
        AREEntry entry = SECTION_ARE_TABLE[Math.clamp(sectionIdx, 0, SECTION_ARE_TABLE.length - 1)];
        are.setSpawnDelayNs(entry.spawnNs());
        are.setLineClearDelayNs(entry.lineClearNs());
        are.setClearAnimNs(entry.clearAnimNs());
    }

    /* ========================== 25-SECTION + ROLL HANDLING TABLE ========================== */

    private static final HandlingEntry[] SECTION_HANDLING_TABLE = {
            // Tier 1: 0000-0499 (Speed test)
            new HandlingEntry(1,  framesToNs(6.00), framesToNs(1.50)), // 0000-0099
            new HandlingEntry(2,  framesToNs(5.97), framesToNs(1.49)), // 0100-0199
            new HandlingEntry(3,  framesToNs(5.94), framesToNs(1.48)), // 0200-0299
            new HandlingEntry(4,  framesToNs(5.91), framesToNs(1.47)), // 0300-0399
            new HandlingEntry(5,  framesToNs(5.88), framesToNs(1.46)), // 0400-0499

            // Spike 1 (Lv 500 Torikan pass): -0.33F DAS / -0.12F ARR
            new HandlingEntry(6,  framesToNs(5.55), framesToNs(1.34)), // 0500-0599
            new HandlingEntry(7,  framesToNs(5.52), framesToNs(1.33)), // 0600-0699
            new HandlingEntry(8,  framesToNs(5.49), framesToNs(1.32)), // 0700-0799
            new HandlingEntry(9,  framesToNs(5.46), framesToNs(1.31)), // 0800-0899
            new HandlingEntry(10, framesToNs(5.43), framesToNs(1.30)), // 0900-0999

            // Spike 2 (Lv 1000 Torikan pass): -0.33F DAS / -0.12F ARR
            new HandlingEntry(11, framesToNs(5.10), framesToNs(1.18)), // 1000-1099
            new HandlingEntry(12, framesToNs(5.08), framesToNs(1.17)), // 1100-1199
            new HandlingEntry(13, framesToNs(5.06), framesToNs(1.16)), // 1200-1299
            new HandlingEntry(14, framesToNs(5.04), framesToNs(1.15)), // 1300-1399
            new HandlingEntry(15, framesToNs(5.02), framesToNs(1.14)), // 1400-1499

            // Spike 3 (Lv 1500 phase): -0.26F DAS / -0.08F ARR
            new HandlingEntry(16, framesToNs(4.76), framesToNs(1.06)), // 1500-1599
            new HandlingEntry(17, framesToNs(4.74), framesToNs(1.055)), // 1600-1699
            new HandlingEntry(18, framesToNs(4.72), framesToNs(1.05)), // 1700-1799
            new HandlingEntry(19, framesToNs(4.70), framesToNs(1.045)), // 1800-1899
            new HandlingEntry(20, framesToNs(4.68), framesToNs(1.04)), // 1900-1999

            // Spike 4 (Lv 2000 Torikan pass): -0.14F DAS / -0.02F ARR
            new HandlingEntry(21, framesToNs(4.54), framesToNs(1.02)), // 2000-2099
            new HandlingEntry(22, framesToNs(4.53), framesToNs(1.015)), // 2100-2199
            new HandlingEntry(23, framesToNs(4.52), framesToNs(1.01)), // 2200-2299
            new HandlingEntry(24, framesToNs(4.51), framesToNs(1.005)), // 2300-2399
            new HandlingEntry(25, framesToNs(4.50), framesToNs(1.00)), // 2400-2499
            new HandlingEntry(26, framesToNs(4.50), framesToNs(1.00))  // 2500 (Roll)
    };

    public static void applySectionHandling(HandlingConfig config, int sectionIdx) {
        if (config == null) return;
        HandlingEntry entry = SECTION_HANDLING_TABLE[Math.clamp(sectionIdx, 0, SECTION_HANDLING_TABLE.length - 1)];
        config.setDasNs(entry.dasNs());
        config.setArrNs(entry.arrNs());
    }

    /* ========================== GRAVITY, LOCK & REGRET ========================== */
    public static int getSectionLockResetLimit(int sectionIdx) {
        if (sectionIdx >= 25) return 6;  // 2500+ (Roll)
        if (sectionIdx >= 20) return 7;  // 2000-2499
        if (sectionIdx >= 15) return 8;  // 1500-1999
        if (sectionIdx >= 12) return 9;  // 1200-1499
        if (sectionIdx >= 7)  return 10;  // 700-1199
        if (sectionIdx >= 4)  return 12; // 400-699
        return 15;                       // 0-399
    }

    public static void applySectionLockDelay(LockDelay lockDelay, int sectionIdx) {
        if (lockDelay == null) return;
        lockDelay.setLockNs(getSectionLockDelay(sectionIdx));
        lockDelay.setLockResetLimit(getSectionLockResetLimit(sectionIdx));
    }

    public static void applyGravity(GravityModel gravity) {
        if (gravity == null) return;
        gravity.setG(20.0);
    }

    private static final long[] SECTION_LOCK_DELAY = {
            // Tier 1: 0000-0499 (400ms -> 384ms)
            400_000_000L, 396_000_000L, 392_000_000L, 388_000_000L, 384_000_000L, // 0-4

            // Spike 1 (Lv 500 Torikan pass): -24ms (360ms -> 348ms)
            360_000_000L, 357_000_000L, 354_000_000L, 351_000_000L, 348_000_000L, // 5-9

            // Spike 2 (Lv 1000 Torikan pass): -38ms (310ms -> 298ms)
            310_000_000L, 307_000_000L, 304_000_000L, 301_000_000L, 298_000_000L, // 10-14

            // Spike 3 (Lv 1500 phase): -58ms (240ms -> 228ms)
            240_000_000L, 237_000_000L, 234_000_000L, 231_000_000L, 228_000_000L, // 15-19

            // Spike 4 (Lv 2000 Torikan pass): -88ms (140ms -> 132ms)
            140_000_000L, 138_000_000L, 136_000_000L, 134_000_000L, 132_000_000L, // 20-24

            // Level 2500 Credit Roll floor: 125ms
            125_000_000L                                                          // 25 (Roll)
    };

    public static long getSectionLockDelay(int sectionIdx) {
        return SECTION_LOCK_DELAY[Math.clamp(sectionIdx, 0, SECTION_LOCK_DELAY.length - 1)];
    }

    private static final long[] SECTION_REGRET_SECONDS = {
            56, 54, 52, 51, 49, // 0-4   (000-499)   -> sum = 262s (1.75x Torikan pace)
            56, 54, 53, 51, 49, // 5-9   (500-999)   -> sum = 263s (525s cum = exact 1.75x 300s)
            30, 29, 28, 26, 24, // 10-14 (1000-1499) -> sum = 112s (~112.5s = 1.5x 75s pace)
            -1, -1, -1, -1, -1, // 15-19 (1500-1999) -> No regret limit
            -1, -1, -1, -1, -1  // 20-24 (2000-2499) -> No regret limit
    };


    /* ========================== GARBAGE & FADE PHASES ========================== */

    public static long getGarbageInterval(int level, boolean rollActive) {
        // Lv 2500 Roll: Invisible + rising garbage survival (only after board wipe finishes)
        if (rollActive) return secondsToNs(0.75);
        if (level >= 2000) return GarbageSpawner.PAUSED;
        // Lv 1500-1999: Fast rising garbage
        if (level >= 1800) return secondsToNs(1);
        if (level >= 1600) return secondsToNs(1.5);
        if (level >= 1500) return secondsToNs(2);
        // Lv 1000-1499: Monochrome phase (garbage paused)
        if (level >= 1000) return GarbageSpawner.PAUSED;
        if (level >= 900)  return secondsToNs(2.5);
        if (level >= 700)  return secondsToNs(3.0);
        if (level >= 600)  return secondsToNs(3.5);
        if (level >= 500)  return secondsToNs(4);
        // Lv 0-499: Speed test only
        return GarbageSpawner.PAUSED;
    }

    private static final FadeEntry[] FADE_TABLE = {
            new FadeEntry(20, secondsToNs(3.0), secondsToNs(0.6)), // 2000-2099
            new FadeEntry(21, secondsToNs(2.0), secondsToNs(0.5)), // 2100-2199
            new FadeEntry(22, secondsToNs(1.1), secondsToNs(0.4)), // 2200-2299
            new FadeEntry(23, secondsToNs(0.4), secondsToNs(0.2)), // 2300-2399
            new FadeEntry(24, 0L,               0L)                // 2400-2499 (full Invisible)
    };

    public static FadeEntry getFadeEntry(int sectionIdx) {
        FadeEntry result = FADE_TABLE[0];
        for (FadeEntry entry : FADE_TABLE) {
            if (sectionIdx >= entry.sectionIndex()) {
                result = entry;
            }
        }
        return result;
    }
    public static double getRegretLimitSeconds(int sectionIndex) {
        if (sectionIndex < 0 || sectionIndex >= SECTION_REGRET_SECONDS.length) {
            return -1.0;
        }
        return SECTION_REGRET_SECONDS[sectionIndex];
    }
}