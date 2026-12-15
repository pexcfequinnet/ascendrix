package org.example.ascendrix.core.mode.overdrive;

import java.util.Arrays;

public class OverdriveSectionTracker {

    public enum SectionResult {
        PASS,
        REGRET
    }

    public static final int SECTION_COUNT = 25; // Sections 0-99 through 2400-2499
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
        return SectionResult.PASS;
    }

    public void reset() {
        Arrays.fill(regrets, false);
    }
}