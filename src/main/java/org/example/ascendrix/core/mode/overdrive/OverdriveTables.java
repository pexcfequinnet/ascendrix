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
            new AREEntry(0,  framesToNs(12.0), framesToNs(5.00), framesToNs(5.00)), // 000-099
            new AREEntry(1,  framesToNs(11.0), framesToNs(4.50), framesToNs(4.50)), // 100-199
            new AREEntry(2,  framesToNs(9.0),  framesToNs(3.50), framesToNs(3.50)), // 200-299
            new AREEntry(3,  framesToNs(7.0),  framesToNs(3.25), framesToNs(3.25)), // 300-399
            new AREEntry(4,  framesToNs(6.5),  framesToNs(3.00), framesToNs(3.00)), // 400-499
            new AREEntry(5,  framesToNs(6.0),  framesToNs(2.75), framesToNs(2.50)), // 500-599
            new AREEntry(6,  framesToNs(6.0),  framesToNs(2.60), framesToNs(2.30)), // 600-699
            new AREEntry(7,  framesToNs(6.0),  framesToNs(2.50), framesToNs(2.10)), // 700-799
            new AREEntry(8,  framesToNs(5.8),  framesToNs(2.40), framesToNs(2.00)), // 800-899
            new AREEntry(9,  framesToNs(5.6),  framesToNs(2.25), framesToNs(1.90)), // 900-999
            new AREEntry(10, framesToNs(5.5),  framesToNs(2.10), framesToNs(1.80)), // 1000-1099
            new AREEntry(11, framesToNs(5.4),  framesToNs(2.00), framesToNs(1.70)), // 1100-1199
            new AREEntry(12, framesToNs(5.3),  framesToNs(1.90), framesToNs(1.60)), // 1200-1299
            new AREEntry(13, framesToNs(5.2),  framesToNs(1.80), framesToNs(1.50)), // 1300-1399
            new AREEntry(14, framesToNs(5.1),  framesToNs(1.70), framesToNs(1.40)), // 1400-1499
            new AREEntry(15, framesToNs(5.0),  framesToNs(1.60), framesToNs(1.30)), // 1500-1599
            new AREEntry(16, framesToNs(4.9),  framesToNs(1.50), framesToNs(1.25)), // 1600-1699
            new AREEntry(17, framesToNs(4.8),  framesToNs(1.45), framesToNs(1.20)), // 1700-1799
            new AREEntry(18, framesToNs(4.7),  framesToNs(1.40), framesToNs(1.15)), // 1800-1899
            new AREEntry(19, framesToNs(4.6),  framesToNs(1.35), framesToNs(1.10)), // 1900-1999
            new AREEntry(20, framesToNs(4.5),  framesToNs(1.30), framesToNs(1.05)), // 2000-2099
            new AREEntry(21, framesToNs(4.4),  framesToNs(1.25), framesToNs(1.00)), // 2100-2199
            new AREEntry(22, framesToNs(4.3),  framesToNs(1.20), framesToNs(1.00)), // 2200-2299
            new AREEntry(23, framesToNs(4.2),  framesToNs(1.15), framesToNs(1.00)), // 2300-2399
            new AREEntry(24, framesToNs(4.1),  framesToNs(1.10), framesToNs(1.00)), // 2400-2499
            new AREEntry(25, framesToNs(4.0),  framesToNs(1.00), framesToNs(1.00))  // 2500 Roll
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
            new HandlingEntry(0,  framesToNs(7.00), framesToNs(0.75)), // 000-099
            new HandlingEntry(1,  framesToNs(6.80), framesToNs(0.75)), // 100-199
            new HandlingEntry(2,  framesToNs(6.50), framesToNs(0.70)), // 200-299
            new HandlingEntry(3,  framesToNs(6.30), framesToNs(0.65)), // 300-399
            new HandlingEntry(4,  framesToNs(6.00), framesToNs(0.60)), // 400-499
            new HandlingEntry(5,  framesToNs(5.80), framesToNs(0.55)), // 500-599
            new HandlingEntry(6,  framesToNs(5.70), framesToNs(0.55)), // 600-699
            new HandlingEntry(7,  framesToNs(5.60), framesToNs(0.50)), // 700-799
            new HandlingEntry(8,  framesToNs(5.55), framesToNs(0.50)), // 800-899
            new HandlingEntry(9,  framesToNs(5.50), framesToNs(0.50)), // 900-999
            new HandlingEntry(10, framesToNs(5.30), framesToNs(0.45)), // 1000-1099
            new HandlingEntry(11, framesToNs(5.20), framesToNs(0.45)), // 1100-1199
            new HandlingEntry(12, framesToNs(5.10), framesToNs(0.40)), // 1200-1299
            new HandlingEntry(13, framesToNs(5.05), framesToNs(0.40)), // 1300-1399
            new HandlingEntry(14, framesToNs(5.00), framesToNs(0.35)), // 1400-1499
            new HandlingEntry(15, framesToNs(4.90), framesToNs(0.35)), // 1500-1599
            new HandlingEntry(16, framesToNs(4.80), framesToNs(0.30)), // 1600-1699
            new HandlingEntry(17, framesToNs(4.70), framesToNs(0.30)), // 1700-1799
            new HandlingEntry(18, framesToNs(4.60), framesToNs(0.25)), // 1800-1899
            new HandlingEntry(19, framesToNs(4.50), framesToNs(0.25)), // 1900-1999
            new HandlingEntry(20, framesToNs(4.40), framesToNs(0.25)), // 2000-2099
            new HandlingEntry(21, framesToNs(4.30), framesToNs(0.20)), // 2100-2199
            new HandlingEntry(22, framesToNs(4.20), framesToNs(0.20)), // 2200-2299
            new HandlingEntry(23, framesToNs(4.10), framesToNs(0.15)), // 2300-2399
            new HandlingEntry(24, framesToNs(4.00), framesToNs(0.15)), // 2400-2499
            new HandlingEntry(25, framesToNs(3.80), framesToNs(0.10))  // 2500 Roll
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

    public static void applyGravity(GravityModel gravity, int level) {
        if (gravity == null) return;
        gravity.setG(20.0);
    }

    private static final long[] SECTION_LOCK_DELAY = {
            600_000_000L, 580_000_000L, 550_000_000L, 520_000_000L, 480_000_000L, // 0-4
            420_000_000L, 400_000_000L, 380_000_000L, 360_000_000L, 340_000_000L, // 5-9
            300_000_000L, 285_000_000L, 270_000_000L, 255_000_000L, 240_000_000L, // 10-14
            225_000_000L, 215_000_000L, 205_000_000L, 195_000_000L, 185_000_000L, // 15-19
            180_000_000L, 175_000_000L, 170_000_000L, 165_000_000L, 160_000_000L, // 20-24
            150_000_000L                                                          // 25 (Roll)
    };

    public static long getSectionLockDelay(int sectionIdx) {
        return SECTION_LOCK_DELAY[Math.clamp(sectionIdx, 0, SECTION_LOCK_DELAY.length - 1)];
    }

    private static final long[] SECTION_REGRET_SECONDS = {
            60, 58, 56, 53, 50, // 0-4   (000-499)
            45, 42, 38, 35, 32, // 5-9   (500-999)
            30, 29, 28, 27, 26, // 10-14 (1000-1499)
            25, 25, 24, 24, 23, // 15-19 (1500-1999)
            23, 22, 22, 21, 20  // 20-24 (2000-2499)
    };


    /* ========================== GARBAGE & FADE PHASES ========================== */

    public static long getGarbageInterval(int level) {
        // Lv 2500 Roll: Invisible + rising garbage survival
        if (level >= 2500) return secondsToNs(0.75);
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

    public static long getFadeDelayNs(int sectionIdx) {
        return getFadeEntry(sectionIdx).delayNs();
    }
}