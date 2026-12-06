package org.example.ascendrix.core.mode;

public enum RollPhase {
    NORMAL,
    FADING,
    INVISIBLE;

    public interface GradeScale {
        String label();
        double threshold();
    }
}