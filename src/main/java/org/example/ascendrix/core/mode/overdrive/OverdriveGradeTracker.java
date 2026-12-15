package org.example.ascendrix.core.mode.overdrive;

import org.example.ascendrix.core.mode.OverdriveRuleset;

public class OverdriveGradeTracker {

    private OverdriveGrade currentGrade = OverdriveGrade.G1;
    private boolean rollCleared = false;
    private int regretCount = 0;

    public void onSectionPass() {
        OverdriveGrade cap = getMaxAllowedGrade();
        if (currentGrade.ordinal() < cap.ordinal()) {
            currentGrade = currentGrade.next();
        }
        clampToCap();
    }

    public void onRegret() {
        regretCount++;
        clampToCap();
    }

    public void onRollStarted() {
        if (regretCount == 0 && currentGrade == OverdriveGrade.S25) {
            currentGrade = OverdriveGrade.M;
        }
    }

    public void onRollCleared(long clear2500TimeMs) {
        rollCleared = true;

        if (regretCount == 0 && currentGrade.ordinal() >= OverdriveGrade.M.ordinal()) {
            if (clear2500TimeMs >= 0L && clear2500TimeMs <= OverdriveRuleset.GOLD_GM_CLEAR_MAX_MS) {
                currentGrade = OverdriveGrade.GM_S;
            } else if (clear2500TimeMs >= 0L && clear2500TimeMs <= OverdriveRuleset.GM_CLEAR_MAX_MS) {
                currentGrade = OverdriveGrade.GM;
            } else {
                currentGrade = OverdriveGrade.M;
            }
        } else {
            clampToCap();
        }
    }

    private OverdriveGrade getMaxAllowedGrade() {
        boolean hasRegret = regretCount > 0;
        if (hasRegret && !rollCleared) {
            return OverdriveGrade.S25;
        }
        if (hasRegret || !rollCleared) {
            return OverdriveGrade.M;
        }
        return OverdriveGrade.GM_S;
    }

    private void clampToCap() {
        OverdriveGrade cap = getMaxAllowedGrade();
        if (currentGrade.ordinal() > cap.ordinal()) {
            currentGrade = cap;
        }
    }

    public void reset() {
        currentGrade = OverdriveGrade.G1;
        rollCleared = false;
        regretCount = 0;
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