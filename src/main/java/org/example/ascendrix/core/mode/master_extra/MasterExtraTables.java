package org.example.ascendrix.core.mode.master_extra;

import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GarbageSpawner;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;

public final class MasterExtraTables {

    public static final int SECTION_COUNT = 15;
    public static final long NO_REGRET_LIMIT = -1L;

    public record AREEntry(int sectionIndex, long spawnNs, long lineClearNs, long clearAnimNs) {}
    public record HandlingEntry(int sectionIndex, long dasNs, long arrNs) {}

    private MasterExtraTables() {}

    public static long framesToNs(double frames) {
        return Math.round(1_000_000_000.0 * frames / 60.0);
    }

    public static long secondsToNs(double seconds) {
        return Math.round(seconds * 1_000_000_000.0);
    }

    public static int getSectionIndex(int level) {
        return Math.clamp(level / 100, 0, SECTION_COUNT); // 0..14 = sections, 15 = Lv 1500 Roll
    }

    public static int getSpeedLevel(int level) {
        return getSectionIndex(level) + 1; // 1..16
    }

    /* ========================== 15-SECTION + ROLL ARE TABLE ========================== */

    private static final AREEntry[] ARE_TABLE = {
            new AREEntry(0,  framesToNs(16.0), framesToNs(12.0), framesToNs(14.0)), // 000-099
            new AREEntry(1,  framesToNs(15.5), framesToNs(11.0), framesToNs(13.0)), // 100-199
            new AREEntry(2,  framesToNs(15.0), framesToNs(10.0), framesToNs(12.0)), // 200-299
            new AREEntry(3,  framesToNs(14.0), framesToNs(9.0),  framesToNs(11.0)), // 300-399
            new AREEntry(4,  framesToNs(13.0), framesToNs(7.5),  framesToNs(9.5)),  // 400-499
            new AREEntry(5,  framesToNs(12.0), framesToNs(6.5),  framesToNs(8.5)),  // 500-599
            new AREEntry(6,  framesToNs(11.0), framesToNs(5.5),  framesToNs(7.0)),  // 600-699
            new AREEntry(7,  framesToNs(10.0), framesToNs(4.5),  framesToNs(6.0)),  // 700-799
            new AREEntry(8,  framesToNs(9.5),  framesToNs(4.2),  framesToNs(5.5)),  // 800-899
            new AREEntry(9,  framesToNs(9.0),  framesToNs(4.0),  framesToNs(5.0)),  // 900-999
            new AREEntry(10, framesToNs(8.0),  framesToNs(3.5),  framesToNs(4.5)),  // 1000-1099
            new AREEntry(11, framesToNs(7.0),  framesToNs(3.0),  framesToNs(4.0)),  // 1100-1199
            new AREEntry(12, framesToNs(6.5),  framesToNs(2.5),  framesToNs(3.5)),  // 1200-1299
            new AREEntry(13, framesToNs(6.0),  framesToNs(2.2),  framesToNs(3.0)),  // 1300-1399
            new AREEntry(14, framesToNs(6.0),  framesToNs(2.0),  framesToNs(2.5)),  // 1400-1499
            new AREEntry(15, framesToNs(6.0),  framesToNs(1.5),  framesToNs(2.0))   // 1500 Roll
    };

    public static void applySectionARE(ARETimer are, int sectionIdx) {
        if (are == null) return;
        AREEntry entry = ARE_TABLE[Math.clamp(sectionIdx, 0, ARE_TABLE.length - 1)];
        are.setSpawnDelayNs(entry.spawnNs());
        are.setLineClearDelayNs(entry.lineClearNs());
        are.setClearAnimNs(entry.clearAnimNs());
    }

    /* ========================== 15-SECTION + ROLL HANDLING TABLE ========================== */

    private static final HandlingEntry[] HANDLING_TABLE = {
            new HandlingEntry(0,  framesToNs(10.0), framesToNs(1.00)), // 000-099
            new HandlingEntry(1,  framesToNs(9.5),  framesToNs(0.90)), // 100-199
            new HandlingEntry(2,  framesToNs(9.0),  framesToNs(0.85)), // 200-299
            new HandlingEntry(3,  framesToNs(8.5),  framesToNs(0.75)), // 300-399
            new HandlingEntry(4,  framesToNs(8.0),  framesToNs(0.65)), // 400-499
            new HandlingEntry(5,  framesToNs(7.2),  framesToNs(0.55)), // 500-599
            new HandlingEntry(6,  framesToNs(6.5),  framesToNs(0.50)), // 600-699
            new HandlingEntry(7,  framesToNs(6.0),  framesToNs(0.50)), // 700-799
            new HandlingEntry(8,  framesToNs(5.8),  framesToNs(0.45)), // 800-899
            new HandlingEntry(9,  framesToNs(5.6),  framesToNs(0.40)), // 900-999
            new HandlingEntry(10, framesToNs(5.5),  framesToNs(0.35)), // 1000-1099
            new HandlingEntry(11, framesToNs(5.2),  framesToNs(0.30)), // 1100-1199
            new HandlingEntry(12, framesToNs(5.0),  framesToNs(0.25)), // 1200-1299
            new HandlingEntry(13, framesToNs(4.8),  framesToNs(0.25)), // 1300-1399
            new HandlingEntry(14, framesToNs(4.6),  framesToNs(0.25)), // 1400-1499
            new HandlingEntry(15, framesToNs(4.5),  framesToNs(0.25))  // 1500 Roll
    };

    public static void applySectionHandling(HandlingConfig config, int sectionIdx) {
        if (config == null) return;
        HandlingEntry entry = HANDLING_TABLE[Math.clamp(sectionIdx, 0, HANDLING_TABLE.length - 1)];
        config.setDasNs(entry.dasNs());
        config.setArrNs(entry.arrNs());
    }

    /* ========================== GRAVITY, LOCK, REGRET & GARBAGE ========================== */

    public static void applyGravity(GravityModel gravity, int level) {
        if (gravity == null) return;
        gravity.setG(20.0);
    }

    private static final long[] SECTION_LOCK_DELAY = {
            650_000_000L, // 0
            620_000_000L, // 1
            590_000_000L, // 2
            550_000_000L, // 3
            500_000_000L, // 4
            450_000_000L, // 5
            415_000_000L, // 6
            380_000_000L, // 7
            350_000_000L, // 8
            325_000_000L, // 9
            300_000_000L, // 10
            280_000_000L, // 11
            265_000_000L, // 12
            250_000_000L, // 13
            235_000_000L, // 14
            200_000_000L  // 15 (Roll)
    };

    public static long getSectionLockDelay(int sectionIdx) {
        return SECTION_LOCK_DELAY[Math.clamp(sectionIdx, 0, SECTION_LOCK_DELAY.length - 1)];
    }

    private static final long[] SECTION_REGRET_SECONDS = {
            60, 58, 56, // 000-299
            53, 50,     // 300-499
            46, 43,     // 500-699
            40, 38, 36  // 700-999 (1000+ has NO_REGRET_LIMIT)
    };

    public static long getRegretLimit(int sectionStart) {
        int idx = sectionStart / 100;
        if (idx < 0 || idx >= SECTION_REGRET_SECONDS.length) {
            return NO_REGRET_LIMIT;
        }
        return secondsToNs(SECTION_REGRET_SECONDS[idx]);
    }

    public static long getGarbageInterval(int level) {
        // Rising garbage active during 700-999 per MasterExtraRuleset UML
        if (level >= 700 && level < 1000) {
            return secondsToNs(4.0);
        }
        return GarbageSpawner.PAUSED;
    }
}