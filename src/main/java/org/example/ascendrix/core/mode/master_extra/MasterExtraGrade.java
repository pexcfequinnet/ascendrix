package org.example.ascendrix.core.mode.master_extra;

import org.example.ascendrix.core.mode.RollPhase;

public enum MasterExtraGrade implements RollPhase.GradeScale {
    G1("1",    1.0),
    S1("S1",   1.0),
    S2("S2",   1.0),
    S3("S3",   1.0),
    S4("S4",   1.0),
    S5("S5",   1.0),
    S6("S6",   1.0),
    S7("S7",   1.0),
    S8("S8",   1.0),
    S9("S9",   1.0),
    S10("S10", 1.0),
    S11("S11", 1.0),
    S12("S12", 1.0),
    S13("S13", 1.0),
    S14("S14", 1.0),
    S15("S15", 1.0),
    GM("Grand Master", 0.0),
    GM_S("GM-S", 0.0);

    public final String label;
    public final double threshold;

    MasterExtraGrade(String label, double threshold) {
        this.label = label;
        this.threshold = threshold;
    }

    @Override
    public String label() {
        return this.label;
    }

    @Override
    public double threshold() {
        return this.threshold;
    }

    public boolean isGrandMaster() {
        return this == GM || this == GM_S;
    }

    public MasterExtraGrade nextSectionGrade() {
        int nextIdx = ordinal() + 1;
        // Cap section promotions at S15; GM / GM-S are reserved for surviving the Credit Roll
        if (nextIdx >= GM.ordinal()) {
            return S15;
        }
        return values()[nextIdx];
    }

    public MasterExtraGrade previousGrade() {
        int prevIdx = Math.max(0, ordinal() - 1);
        return values()[prevIdx];
    }

    public static MasterExtraGrade fromLabel(String label) {
        if (label == null || label.isBlank()) return G1;
        String trimmed = label.trim();
        if (trimmed.equalsIgnoreCase("GM-S") || trimmed.equalsIgnoreCase("GM_S")) return GM_S;
        if (trimmed.equalsIgnoreCase("GM")) return GM;
        if (trimmed.equalsIgnoreCase("G1")) return G1;
        for (MasterExtraGrade grade : values()) {
            if (grade.label.equalsIgnoreCase(trimmed)) {
                return grade;
            }
        }
        return G1;
    }
}