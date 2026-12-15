package org.example.ascendrix.core.mode.master_extra;

public class MasterExtraGradeTracker {

    private MasterExtraGrade currentGrade = MasterExtraGrade.G1;
    private int regretCount = 0;
    private boolean allSectionsQuadQualified = true;

    public void reset() {
        this.currentGrade = MasterExtraGrade.G1;
        this.regretCount = 0;
        this.allSectionsQuadQualified = true;
    }

    /**
     * Called at every 100-level section boundary (100, 200, ..., 1500).
     *
     * @param sectionStart   Starting level of the completed section (0, 100, ..., 1400)
     * @param sectionTimeNs  Elapsed time spent in that section in nanoseconds
     * @param quadsInSection Number of 4-line clears (Quads) scored in that section
     * @return true if a Regret occurred on this section
     */
    public boolean onSectionCompleted(int sectionStart, long sectionTimeNs, int quadsInSection) {
        long regretLimitNs = MasterExtraTables.getRegretLimit(sectionStart);
        boolean isRegret = (regretLimitNs != MasterExtraTables.NO_REGRET_LIMIT)
                && (sectionTimeNs > regretLimitNs);

        int requiredQuads = MasterExtraTables.getRequiredQuadsForSection(sectionStart);
        if (quadsInSection < requiredQuads) {
            allSectionsQuadQualified = false;
        }

        if (isRegret) {
            regretCount++;
            // Regret blocks promotion for this section (stays at current rank)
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
            currentGrade = allSectionsQuadQualified
                    ? MasterExtraGrade.GM_S
                    : MasterExtraGrade.GM;
        }
    }

    public MasterExtraGrade getCurrentGrade()      { return currentGrade; }
    public String getDisplayGrade()                { return currentGrade.label(); }
    public int getRegretCount()                    { return regretCount; }
    public boolean isAllSectionsQuadQualified()    { return allSectionsQuadQualified; }
}