package org.example.ascendrix.core.mode.master;

import org.example.ascendrix.core.mode.RollPhase;

public enum MasterGrade implements RollPhase.GradeScale {
    // Normal phase (G9 .. M) — 35.80 total to enter M (+4.30 from spikes)
    G9("9",  0.40),
    G8("8",  0.45),
    G7("7",  0.50),
    G6("6",  0.55),
    G5("5",  0.60),
    G4("4",  0.65),
    G3("3",  0.70),
    G2("2",  0.75),
    G1("1",  1.60),      // SPIKE #1: gate into S1 (was 0.80)
    S1("S1", 0.90),
    S2("S2", 0.95),
    S3("S3", 1.00),
    S4("S4", 1.05),
    S5("S5", 1.10),
    S6("S6", 1.15),
    S7("S7", 1.20),
    S8("S8", 1.25),
    S9("S9", 2.60),      // SPIKE #2: gate into m1 (was 1.30)
    m1("m1", 1.40),
    m2("m2", 1.50),
    m3("m3", 1.60),
    m4("m4", 1.70),
    m5("m5", 1.80),
    m6("m6", 1.90),
    m7("m7", 2.00),
    m8("m8", 2.10),
    m9("m9", 4.40),      // SPIKE #3: gate into M (was 2.20)
    // Master / Roll tiers
    M("Master", 4.50),
    MK("MasterK", 5.00),
    MV("MasterV", 5.50),
    MO("MasterO", 6.00),
    MM("MasterM", 13.00), // SPIKE #4: gate into GM (was 6.50)
    GM("Grand Master", 7.00),
    GM_S("Grand Master", 7.50);

    public final String label;
    public final double threshold;

    MasterGrade(String label, double threshold) {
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

    public boolean isMaster() {
        return this.ordinal() >= M.ordinal();
    }

    public boolean isGrandMaster() {
        return this == GM || this == GM_S;
    }

    public static MasterGrade fromLabel(String label) {
        if (label == null || label.isBlank()) return G9;
        String trimmed = label.trim();
        for (MasterGrade grade : values()) {
            if (grade.label.equalsIgnoreCase(trimmed)) {
                return grade;
            }
        }
        return G9;
    }
}