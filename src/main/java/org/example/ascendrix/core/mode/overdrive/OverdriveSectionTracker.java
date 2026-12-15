package org.example.ascendrix.core.mode.overdrive;

import java.util.Arrays;

public class OverdriveSectionTracker {

    public enum SectionResult {
        PASS,
        COOL,
        REGRET
    }

    public static final int SECTION_COUNT = 25;
    private static final int COOL_SECTION_START = 10; // 1000-1099
    private static final int COOL_SECTION_END   = 15; // 1500-1599 (use 14 for 1000-1499)

    private final boolean[] cools = new boolean[SECTION_COUNT];
    private final boolean[] regrets = new boolean[SECTION_COUNT];

    public SectionResult evaluate(int sectionIndex, double sectionTime, OverdriveGradeTracker gradeTracker) {
        if (sectionIndex < 0 || sectionIndex >= SECTION_COUNT) {
            return SectionResult.PASS;
        }

        double limitSeconds = OverdriveTables.getRegretLimitSeconds(sectionIndex);
        if (limitSeconds >= 0.0 && sectionTime > limitSeconds) {
            regrets[sectionIndex] = true;
            gradeTracker.onRegret();
            return SectionResult.REGRET;
        }

        gradeTracker.onSectionPass();

        if (sectionIndex >= COOL_SECTION_START
                && sectionIndex <= COOL_SECTION_END
                && limitSeconds >= 0.0) {
            cools[sectionIndex] = true;
            return SectionResult.COOL;
        }

        return SectionResult.PASS;
    }

    public boolean hasCool(int idx) {
        return idx >= 0 && idx < cools.length && cools[idx];
    }

    public int getCoolCount() {
        int count = 0;
        for (boolean c : cools) {
            if (c) count++;
        }
        return count;
    }

    public boolean hasRegret(int idx) {
        return idx >= 0 && idx < regrets.length && regrets[idx];
    }

    public int getRegretCount() {
        int count = 0;
        for (boolean r : regrets) {
            if (r) count++;
        }
        return count;
    }

    public void reset() {
        Arrays.fill(cools, false);
        Arrays.fill(regrets, false);
    }
}