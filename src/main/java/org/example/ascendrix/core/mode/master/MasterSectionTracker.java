package org.example.ascendrix.core.mode.master;

public class MasterSectionTracker {

    public enum SectionResult {
        COOL,
        NEUTRAL,
        REGRET
    }

    public record SectionData(int start, int end, double timeLimit, int minQuads) {}

    private static final SectionData[] SECTIONS = {
            new SectionData(0,   70,  50.00, 1),
            new SectionData(100, 170, 50.00, 1),
            new SectionData(200, 270, 48.00, 2),
            new SectionData(300, 370, 45.00, 3),
            new SectionData(400, 470, 42.00, 3),
            new SectionData(500, 570, 39.00, 4),
            new SectionData(600, 670, 37.00, 4),
            new SectionData(700, 770, 36.00, 5),
            new SectionData(800, 870, 35.00, 5),
            new SectionData(900, 999, 33.00,  6)
    };

    private static final double[] REGRET_LIMITS = {
            80.0, 65.0, 65.0, 58.0, 50.0, 50.0, 40.0, 40.0, 40.0, 40.0 // in seconds
    };

    private static final double INVISIBLE_MAX_TOTAL_SEC = 510.0;

    private final boolean[] evaluated = new boolean[SECTIONS.length];
    private final boolean[] cools     = new boolean[SECTIONS.length];
    private final boolean[] regrets   = new boolean[SECTIONS.length];

    public SectionResult evaluateSection(int sectionIndex, double sectionTime, int quadsInSection) {
        if (sectionIndex < 0 || sectionIndex >= SECTIONS.length) {
            return SectionResult.NEUTRAL;
        }

        evaluated[sectionIndex] = true;
        SectionData section = SECTIONS[sectionIndex];
        double coolThreshold = section.timeLimit;
        double regretThreshold = REGRET_LIMITS[sectionIndex];

        boolean timeOk = coolThreshold >= 0.0 && sectionTime <= coolThreshold;
        boolean quadsOk = quadsInSection >= section.minQuads;

        if (timeOk && quadsOk) {
            cools[sectionIndex] = true;
            return SectionResult.COOL;
        } else if (sectionTime > regretThreshold) {
            regrets[sectionIndex] = true;
            return SectionResult.REGRET;
        }
        return SectionResult.NEUTRAL;
    }

    public boolean allCools() {
        for (boolean c : cools) {
            if (!c) return false;
        }
        return true;
    }

    public boolean hasCool(int idx) {
        return idx >= 0 && idx < cools.length && cools[idx];
    }

    public boolean meetsInvisibleRequirements(double totalTime, MasterGrade currentGrade) {
        return allCools()
                && hasCool(9)
                && totalTime < INVISIBLE_MAX_TOTAL_SEC
                && currentGrade == MasterGrade.M;
    }

    private int getSectionIndex(int level) {
        for (int i = 0; i < SECTIONS.length; i++) {
            if (level >= SECTIONS[i].start && level <= SECTIONS[i].end) {
                return i;
            }
        }
        return -1;
    }
}