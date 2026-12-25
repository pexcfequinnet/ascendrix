package org.example.ascendrix.core.mode.master;

import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.mode.RollPhase;

public class MasterGradeTracker {

    private static final double EPS = 1e-9;
    private static final MasterGrade MAX_NORMAL_GRADE = MasterGrade.M;

    private static final double[][] LINE_CLEAR_VALUES = {
            {0.1, 0.2, 0.4, 0.6}, // NORMAL
            {0.2, 0.3, 0.6, 0.9}, // FADING roll
            {0.4, 0.6, 0.8, 1.2}  // INVISIBLE roll
    };

    private static final double[] DECAY_LEVEL = {0.0, 1.0 / 7.0, 1.0 / 3.0, 0.04};
    private static final double[] SPEED_LEVEL = {1.0, 1.2, 1.4, 1.6};

    private static final double INITIAL_COMBO_BONUS = 0.002;
    private static final double COMBO_BONUS_STEP    = 0.0005;
    private static final double MAX_COMBO_BONUS     = 0.004;

    private RollPhase rollPhase = RollPhase.NORMAL;
    private double grade = 0.0;
    private double comboBonus = INITIAL_COMBO_BONUS;
    private int combo = 0;

    private MasterGrade currentGrade = MasterGrade.G9;
    private MasterGrade maxGrade = MAX_NORMAL_GRADE;
    private boolean rollCompleted = false;

    /* ========================== PHASE & CAPS ========================== */

    public void setPhase(RollPhase phase) {
        this.rollPhase = (phase != null) ? phase : RollPhase.NORMAL;
        this.maxGrade = getPhaseCap(this.rollPhase);
        if (this.rollPhase == RollPhase.NORMAL) {
            this.rollCompleted = false;
        }
        updateGrade();
    }

    public void completeRoll(double clearBonus) {
        this.rollCompleted = true;
        addGradeValue(clearBonus);
    }

    private MasterGrade getPhaseCap(RollPhase phase) {
        return switch (phase) {
            case NORMAL    -> MAX_NORMAL_GRADE;
            case FADING    -> MasterGrade.MM;
            case INVISIBLE -> MasterGrade.GM_S;
        };
    }

    private void clampGradeToPhase() {
        double maxAllowed = (rollPhase == RollPhase.NORMAL)
                ? getFloor(MAX_NORMAL_GRADE)
                : getFloor(maxGrade) + maxGrade.threshold();

        if (grade > maxAllowed) {
            grade = maxAllowed;
        }
        if (grade < 0.0) {
            grade = 0.0;
        }
    }

    private void updateCurrentGrade() {
        MasterGrade resolved = fromValue(grade);
        MasterGrade displayCap = (rollPhase != RollPhase.NORMAL && !rollCompleted)
                ? MAX_NORMAL_GRADE
                : maxGrade;

        currentGrade = (resolved.ordinal() > displayCap.ordinal())
                ? displayCap
                : resolved;
    }

    /* ========================== GRADE PROGRESSION ========================== */

    public void decay(int tier) {
        int tierIndex = Math.clamp(tier - 1, 0, DECAY_LEVEL.length - 1);
        MasterGrade earnedGrade = fromValue(grade);
        double floor = getFloor(earnedGrade);
        grade = Math.max(floor, grade - DECAY_LEVEL[tierIndex]);
        updateCurrentGrade();
    }

    public void calculate(int lines, SpinType spin, int tier) {
        if (lines <= 0) {
            resetCombo();
            return;
        }

        double earnedCombo = computeComboBonus(lines);
        if (lines >= 2) {
            earnedCombo += comboBonus;
        }

        SpinType effectiveSpin = (spin != null) ? spin : SpinType.NONE;
        double spinBonus = switch (effectiveSpin) {
            case T_SPIN -> (rollPhase == RollPhase.INVISIBLE) ? 0.04 : 0.02;
            case NONE   -> 0.0;
            default     -> (rollPhase == RollPhase.INVISIBLE) ? 0.015 : 0.01;
        };

        int tierIndex = Math.clamp(tier - 1, 0, SPEED_LEVEL.length - 1);
        double multiplier = (rollPhase == RollPhase.NORMAL) ? SPEED_LEVEL[tierIndex] : 1.0;
        int lineIndex = Math.clamp(lines - 1, 0, 3);
        double basePoints = LINE_CLEAR_VALUES[rollPhase.ordinal()][lineIndex] + spinBonus;

        grade += (basePoints * multiplier) + earnedCombo;
        updateGrade();
    }

    private double computeComboBonus(int lines) {
        if (lines < 2 || combo <= 1) {
            combo++;
            comboBonus = Math.min(comboBonus + COMBO_BONUS_STEP, MAX_COMBO_BONUS);
        }
        return comboBonus;
    }

    public void resetCombo() {
        combo = 0;
        comboBonus = INITIAL_COMBO_BONUS;
    }

    public void addGradeValue(double amount) {
        this.grade += amount;
        updateGrade();
    }

    public void applyRegret() {
        MasterGrade previous = (currentGrade.ordinal() > 0)
                ? MasterGrade.values()[currentGrade.ordinal() - 1]
                : MasterGrade.G9;
        grade = getFloor(previous);
        currentGrade = previous;
    }

    private void updateGrade() {
        clampGradeToPhase();
        updateCurrentGrade();
    }

    /* ========================== QUERIES & THRESHOLDS ========================== */

    public String getDisplayGrade() {
        return currentGrade.label();
    }

    public MasterGrade getActiveGrade() {
        return currentGrade;
    }

    public double getProgressToNextGrade() {
        updateGrade();
        double floor = getFloor(currentGrade);
        return Math.clamp((grade - floor) / currentGrade.threshold(), 0.0, 1.0);
    }

    public double getFloor(MasterGrade target) {
        double cumulative = 0.0;
        for (MasterGrade g : MasterGrade.values()) {
            if (g == target) return cumulative;
            cumulative += g.threshold();
        }
        return 0.0;
    }

    private MasterGrade fromValue(double value) {
        double cumulative = 0.0;
        for (MasterGrade g : MasterGrade.values()) {
            cumulative += g.threshold();
            if (value < cumulative - EPS) return g;
        }
        return MasterGrade.values()[MasterGrade.values().length - 1];
    }

    public MasterGrade getCurrentGrade() { return currentGrade; }
    public MasterGrade getMaxGrade()     { return maxGrade; }
    public double getGrade()             { return grade; }
    public int getCombo()                { return combo; }
}