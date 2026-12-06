package org.example.ascendrix.core.mode.overdrive;

import org.example.ascendrix.core.mode.OverdriveRuleset;

public class OverdriveGradeTracker {

    private OverdriveGrade currentGrade = OverdriveGrade.G1;
    private boolean rollCleared = false;

    public void onSectionPass() {
        if (currentGrade.ordinal() < OverdriveGrade.S20.ordinal()) {
            currentGrade = currentGrade.next();
        }
    }

    public void onRollCleared(long clear2500TimeMs) {
        rollCleared = true;
        if (currentGrade.ordinal() >= OverdriveGrade.S25.ordinal()) {
            currentGrade = (clear2500TimeMs <= OverdriveRuleset.GOLD_GM_CLEAR_MAX_MS)
                    ? OverdriveGrade.GM_S
                    : (clear2500TimeMs <= OverdriveRuleset.GM_CLEAR_MAX_MS)
                    ? OverdriveGrade.GM
                    : currentGrade;
        }
    }

    public void onRegret() {
        OverdriveGrade[] grades = OverdriveGrade.values();
        currentGrade = (currentGrade.ordinal() > 0)
                ? grades[currentGrade.ordinal() - 1]
                : OverdriveGrade.G1;
    }

    public void reset() {
        currentGrade = OverdriveGrade.G1;
        rollCleared = false;
    }

    public String getDisplayGrade() {
        return currentGrade.label;
    }

    public OverdriveGrade getCurrentGrade() {
        return currentGrade;
    }

    public int getSortRank() {
        return currentGrade.ordinal();
    }

    public boolean isRollCleared() {
        return rollCleared;
    }

    public boolean isMaxGrade() {
        return currentGrade.isMax();
    }
}