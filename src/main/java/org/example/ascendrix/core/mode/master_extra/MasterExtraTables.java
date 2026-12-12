package org.example.ascendrix.core.mode.master_extra;

import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GarbageSpawner;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;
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
            new AREEntry(0,  framesToNs(9.5), framesToNs(5.0), framesToNs(5.25)),    // 000-099
            new AREEntry(1,  framesToNs(9.5), framesToNs(5.0), framesToNs(5.25)), // 100-199
            new AREEntry(2,  framesToNs(9.5), framesToNs(5.0), framesToNs(5.25)), // 200-299
            new AREEntry(3,  framesToNs(9.5), framesToNs(5.0), framesToNs(5.25)), // 300-399
            new AREEntry(4,  framesToNs(9.5), framesToNs(5.0), framesToNs(5.25)), // 400-499
            new AREEntry(5,  framesToNs(9.5), framesToNs(5.0), framesToNs(3.5)),  // 500-599
            new AREEntry(6,  framesToNs(9.5), framesToNs(5.0), framesToNs(2.25)), // 600-699
            new AREEntry(7,  framesToNs(6.5), framesToNs(5.0), framesToNs(1.75)), // 700-799
            new AREEntry(8,  framesToNs(5.0), framesToNs(3.0), framesToNs(1.0)),  // 800-899
            new AREEntry(9,  framesToNs(5.0), framesToNs(3.0), framesToNs(1.0)),  // 900-999
            new AREEntry(10, framesToNs(3.0), framesToNs(3.0), framesToNs(1.0)),  // 1000-1099
            new AREEntry(11, framesToNs(2.5), framesToNs(2.5), framesToNs(1.0)),  // 1100-1199
            new AREEntry(12, framesToNs(2.5), framesToNs(2.5), framesToNs(1.0)),  // 1200-1299
            new AREEntry(13, framesToNs(2.5), framesToNs(2.5), framesToNs(1.0)),  // 1300-1399
            new AREEntry(14, framesToNs(2.5), framesToNs(2.5), framesToNs(1.0)),  // 1400-1499
            new AREEntry(15, framesToNs(1.5), framesToNs(1.5), framesToNs(0.5))   // 1500+ (Roll)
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
            new HandlingEntry(0,  framesToNs(7.50), framesToNs(2.00)), // 000-099
            new HandlingEntry(1,  framesToNs(7.25), framesToNs(1.90)), // 100-199
            new HandlingEntry(2,  framesToNs(7.00), framesToNs(1.80)), // 200-299
            new HandlingEntry(3,  framesToNs(6.75), framesToNs(1.70)), // 300-399
            new HandlingEntry(4,  framesToNs(6.50), framesToNs(1.60)), // 400-499
            new HandlingEntry(5,  framesToNs(6.25), framesToNs(1.50)), // 500-599
            new HandlingEntry(6,  framesToNs(6.00), framesToNs(1.40)), // 600-699
            new HandlingEntry(7,  framesToNs(5.75), framesToNs(1.35)), // 700-799
            new HandlingEntry(8,  framesToNs(5.50), framesToNs(1.30)), // 800-899
            new HandlingEntry(9,  framesToNs(5.25), framesToNs(1.25)), // 900-999
            new HandlingEntry(10, framesToNs(5.00), framesToNs(1.20)), // 1000-1099
            new HandlingEntry(11, framesToNs(4.75), framesToNs(1.15)), // 1100-1199
            new HandlingEntry(12, framesToNs(4.50), framesToNs(1.10)), // 1200-1299
            new HandlingEntry(13, framesToNs(4.25), framesToNs(1.05)), // 1300-1399
            new HandlingEntry(14, framesToNs(4.00), framesToNs(1.00)), // 1400-1499
            new HandlingEntry(15, framesToNs(4.00), framesToNs(1.00))  // 1500+ (Roll)
    };

    public static void applySectionHandling(HandlingConfig config, int sectionIdx) {
        if (config == null) return;
        HandlingEntry entry = HANDLING_TABLE[Math.clamp(sectionIdx, 0, HANDLING_TABLE.length - 1)];
        config.setDasNs(entry.dasNs());
        config.setArrNs(entry.arrNs());
    }

    /* ========================== GRAVITY, LOCK, REGRET & GARBAGE ========================== */
    public static int getSectionLockResetLimit(int sectionIdx) {
        if (sectionIdx >= 12) return 7;  // 1200-1500+
        if (sectionIdx >= 7)  return 9;  // 700-1199
        if (sectionIdx >= 4)  return 11; // 400-699 (use >= 5 if 0-499 should be 15)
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
            400_000_000L, // 0
            400_000_000L, // 1
            375_000_000L, // 2
            375_000_000L, // 3
            350_000_000L, // 4
            350_000_000L, // 5
            300_000_000L, // 6
            250_000_000L, // 7
            250_000_000L, // 8
            250_000_000L, // 9
            200_000_000L, // 10
            200_000_000L, // 11
            175_000_000L, // 12
            175_000_000L, // 13
            175_000_000L, // 14
            150_000_000L  // 15 (Roll)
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
        // Rising garbage active during 500-999
        if (level >= 1000) return GarbageSpawner.PAUSED;
        if (level >= 900)  return secondsToNs(2);
        if (level >= 800)  return secondsToNs(2.5);
        if (level >= 700)  return secondsToNs(3);
        if (level >= 600)  return secondsToNs(4.5);
        if (level >= 500)  return secondsToNs(5);
        return GarbageSpawner.PAUSED;
    }
}