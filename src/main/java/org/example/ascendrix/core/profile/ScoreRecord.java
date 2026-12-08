package org.example.ascendrix.core.profile;

public record ScoreRecord(
        long sortValue,
        long elapsedMs,
        double pps,
        String grade
) {
    public ScoreRecord {
        if (elapsedMs < 0L) elapsedMs = 0L;
        if (pps < 0.0 || Double.isNaN(pps) || Double.isInfinite(pps)) pps = 0.0;
        if (grade == null) grade = "";
    }

    /** Sprint: ranked by lowest time (tie-broken by highest PPS). */
    public static ScoreRecord forSprint(long elapsedMs, double pps) {
        return new ScoreRecord(elapsedMs, elapsedMs, pps, "");
    }

    /** Marathon & Ultra: ranked by highest score (tie-broken by lowest time). */
    public static ScoreRecord forScoreAttack(long score, long elapsedMs) {
        return new ScoreRecord(score, elapsedMs, 0.0, "");
    }

    /** Master 1.0, Master 1.1 & Overdrive: ranked by highest gradeRank (tie-broken by lowest time). */
    public static ScoreRecord forGradeMode(int gradeRank, String grade, long elapsedMs) {
        return new ScoreRecord(gradeRank, elapsedMs, 0.0, grade);
    }

    public long score() {
        return sortValue;
    }

    public int gradeRank() {
        return (int) sortValue;
    }
}