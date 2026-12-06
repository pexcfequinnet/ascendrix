package org.example.ascendrix.core.mode.overdrive;

public enum OverdriveGrade {
    G1("1"),
    S1("S1"),
    S2("S2"),
    S3("S3"),
    S4("S4"),
    S5("S5"),
    S6("S6"),
    S7("S7"),
    S8("S8"),
    S9("S9"),
    S10("S10"),
    S11("S11"),
    S12("S12"),
    S13("S13"),
    S14("S14"),
    S15("S15"),
    S16("S16"),
    S17("S17"),
    S18("S18"),
    S19("S19"),
    S20("S20"),
    S21("S21"),
    S22("S22"),
    S23("S23"),
    S24("S24"),
    S25("S25"),
    GM("GM"),
    GM_S("GM+");

    public final String label;

    OverdriveGrade(String label) {
        this.label = label;
    }

    public String label() {
        return this.label;
    }

    public boolean isMax() {
        return this == GM_S;
    }

    public OverdriveGrade next() {
        OverdriveGrade[] values = values();
        int next = ordinal() + 1;
        return next < values.length ? values[next] : this;
    }
}