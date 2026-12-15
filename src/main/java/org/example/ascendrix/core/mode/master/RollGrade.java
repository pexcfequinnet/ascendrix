package org.example.ascendrix.core.mode.master;

import org.example.ascendrix.core.mode.RollPhase;


public enum RollGrade implements RollPhase.GradeScale {
    MK("MasterK", 1.4),
    MV("MasterV", 1.8),
    MO("MasterO", 2.4),
    MM("MasterM", 3.6),
    GM("Grand Master", 4.8),
    GM_S("Grand Master", 5.6);

    public final String label;
    public final double threshold;

    RollGrade(String label, double threshold) {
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
}