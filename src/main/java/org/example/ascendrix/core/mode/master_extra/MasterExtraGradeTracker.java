package org.example.ascendrix.core.mode.master_extra;


public class MasterExtraGradeTracker {

    private MasterExtraGrade currentGrade = MasterExtraGrade.S1;
    private int regretCount = 0;

    public void reset() {
        this.currentGrade = MasterExtraGrade.S1;
        this.regretCount = 0;
    }

    /**
     * Called at every 100-level section boundary (100, 200, ..., 1500).
     *
     * @param sectionStart  Starting level of the completed section (0, 100, ..., 1400)
     * @param sectionTimeNs Elapsed time spent in that section in nanoseconds
     * @return true if a Regret occurred on this section
     */
    public boolean onSectionCompleted(int sectionStart, long sectionTimeNs) {
        long regretLimitNs = MasterExtraTables.getRegretLimit(sectionStart);
        boolean isRegret = (regretLimitNs != MasterExtraTables.NO_REGRET_LIMIT)
                && (sectionTimeNs > regretLimitNs);

        if (isRegret) {
            regretCount++;
            // Regret blocks promotion for this section (stays at current S-rank)
        } else {
            currentGrade = currentGrade.nextSectionGrade();
        }
        return isRegret;
    }

    /**
     * Called when the player survives the full 60-second Credit Roll at Level 1500.
     */
    public void onCreditRollCleared() {
        if (currentGrade == MasterExtraGrade.S15) {
            currentGrade = MasterExtraGrade.GM;
        }
    }

    public MasterExtraGrade getCurrentGrade() {
        return currentGrade;
    }

    public String getDisplayGrade() {
        return currentGrade.label();
    }

    public int getRegretCount() {
        return regretCount;
    }
}