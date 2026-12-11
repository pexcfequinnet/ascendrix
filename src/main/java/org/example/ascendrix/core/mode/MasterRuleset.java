package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.FadeMap;
import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;
import org.example.ascendrix.core.mechanics.LockDelayTimer;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.SRS;
import org.example.ascendrix.core.mechanics.rotation.RotationSystem;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.mode.master.GradeTracker;
import org.example.ascendrix.core.mode.master.MasterClassicGrade;
import org.example.ascendrix.core.mode.master.MasterSectionTracker;
import org.example.ascendrix.core.mode.master.MasterTables;
import org.example.ascendrix.core.mode.master.RollGrade;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;

public class MasterRuleset extends BaseModeRuleset {

    public static final int MAX_LEVEL = 999;
    private static final int LOCK_RESET_LIMIT = 15;
    private static final long ROLL_DURATION_NS = 60_000_000_000L;
    private static final long BANNER_DISPLAY_DURATION_NS = 3_000_000_000L;
    private static final long BANNER_FADE_WINDOW_NS = 500_000_000L;
    private static final double NORMAL_CLEAR_BONUS = 1.0;

    private final HandlingConfig handlingConfig;
    private final GradeTracker gradeTracker = new GradeTracker();
    private final MasterSectionTracker sectionTracker = new MasterSectionTracker();
    private final FadeMap fadeMap = new FadeMap();

    private int speedLevel = 1;
    private int coolOffset = 0;
    private int level = 0;
    private int lastSection = 0;
    private int sectionStartLevel = 0;

    private boolean gravityAtFloor = false;
    private boolean gravityAtCeiling = false;

    // COOL / REGRET banner timers
    private int lastEvaluatedSection = -1;
    private long coolDisplayTime = -1L;
    private long regretDisplayTime = -1L;

    // Roll state
    private RollPhase masterRollPhase = RollPhase.NORMAL;
    private long rollStartTime = -1L;
    private boolean rollTriggered = false;
    private boolean rollBoardAnimComplete = false;
    private long lastNowNs = 1_000_000_000L;
    private int lastCueSection = -1; // tracks which section (0..9) already fired its x99 cue
    private int completedSections = 0; // increments on every 100-level section clear (1..9)
    private MasterRuleset(HandlingConfig handlingConfig,
                          MovementProcessor handling,
                          GravityModel gravity,
                          LockDelay lockDelay,
                          ARETimer are,
                          RotationSystem rotationSystem) {
        super(GameMode.MASTER, handling, gravity, lockDelay, are, rotationSystem);
        this.handlingConfig = handlingConfig;
        applySpeedLevelPhysics(0);
        syncHUDState(0L, 0L);
    }

    public static MasterRuleset create() {
        HandlingConfig config = HandlingConfig.defaultConfig();
        ARETimer are = new ARETimer(
                MasterTables.framesToNs(22),
                MasterTables.framesToNs(20),
                MasterTables.framesToNs(24)
        );
        GravityModel gravity = new GravityModel(1.0 / 60.0);
        LockDelayTimer lockDelay = new LockDelayTimer(
                MasterTables.getLockDelay(1),
                LOCK_RESET_LIMIT
        );

        return new MasterRuleset(
                config,
                new MovementProcessor(config),
                gravity,
                lockDelay,
                are,
                new SRS()
        );
    }

    /* ========================== LIFECYCLE HOOKS ========================== */

    @Override
    public void update(long now, GameSession session) {
        this.lastNowNs = now;

        if (rollTriggered && !rollBoardAnimComplete && !fadeMap.isFadingBoard()) {
            rollBoardAnimComplete = true;
            rollStartTime = now;
            session.emitSoundCue(GameSession.SoundCue.ROLL_START);
        }

        checkRollTimeout(now, session);

        long elapsedMs = session.getTimer().getElapsedMs(now);
        syncHUDState(now, elapsedMs);
    }

    @Override
    public void onPieceSpawned(GameSession session) {
        long eventNow = currentNow();
        int prevLevel = level;
        int sectionCap = (level >= 900) ? 98 : 99;
        if (level < MAX_LEVEL && level % 100 != sectionCap) {
            level++;
        }

        double elapsedSeconds = session.getTimer().getElapsedSeconds(eventNow);
        checkSectionTransition(prevLevel, elapsedSeconds, eventNow, session);
        MasterTables.applyGravity(gravity, speedLevel, level - sectionStartLevel);
        lockDelay.setLockNs(MasterTables.getLockDelay(speedLevel));
        lockDelay.setLockResetLimit(LOCK_RESET_LIMIT);
    }
    @Override
    public void onPiecePlaced(GameSession session) {
        long eventNow = currentNow();
        if (masterRollPhase == RollPhase.FADING && session.getLastLockedBlocks() != null) {
            fadeMap.add(
                    session.getLastLockedBlocks(),
                    session.getLastLockedX(),
                    session.getLastLockedY(),
                    eventNow
            );
        }

        double elapsedSeconds = session.getTimer().getElapsedSeconds(eventNow);
        checkSectionTransition(level, elapsedSeconds, eventNow, session);
        lockDelay.setLockNs(MasterTables.getLockDelay(speedLevel));
        lockDelay.setLockResetLimit(LOCK_RESET_LIMIT);

        int pos;
        if (gravityAtFloor)        pos = 100;
        else if (gravityAtCeiling) pos = 0;
        else                       pos = Math.clamp(level - sectionStartLevel, 0, 99);

        MasterTables.applyGravity(gravity, speedLevel, pos);
    }

    @Override
    public void onLinesCleared(int lines,
                               SpinType spin,
                               int dropRows,
                               TetrominoQueue.DropType dropType,
                               GameSession session) {
        long eventNow = currentNow();
        hudState.recordClear(spin, lines, eventNow);

        int prevLevel = level;
        switch (lines) {
            case 1 -> level = Math.min(level + 1, MAX_LEVEL);
            case 2 -> level = Math.min(level + 2, MAX_LEVEL);
            case 3 -> level = Math.min(level + 3, MAX_LEVEL);
            case 4 -> level = Math.min(level + 6, MAX_LEVEL);
            default -> {}
        }

        double elapsedSeconds = session.getTimer().getElapsedSeconds(eventNow);
        checkSectionTransition(prevLevel, elapsedSeconds, eventNow, session);

        if (lines <= 0) {
            gradeTracker.resetCombo();
            syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
            return;
        }

        checkRollTransition(session, elapsedSeconds, eventNow);

        int gradeTier = Math.clamp((speedLevel + 2) / 3, 1, 4);
        gradeTracker.decay(gradeTier, masterRollPhase);
        gradeTracker.calculate(lines, spin, gradeTier, masterRollPhase);

        syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
    }

    /* ========================== SECTIONS & SPEED LEVELS ========================== */


    private int computeEffectiveSpeedLevel() {
        int base = MasterTables.getBaseSpeedLevel(level);
        return Math.clamp(base + coolOffset, base, MasterTables.MAX_SPEED_LEVEL);
    }

    private void checkSectionTransition(int prevLevel, double elapsedSeconds, long now, GameSession session) {
        int prevSection = prevLevel / 100;
        int currentSection = level / 100;

        // 1. x99 warning cue (fires at 99, 199, ..., 899, and 998 before 999)
        int stopLevel = (prevSection == 9) ? 998 : (prevSection * 100 + 99);
        if (level >= stopLevel && lastCueSection < prevSection) {
            lastCueSection = prevSection;
            session.emitSoundCue(GameSession.SoundCue.LEVEL_99);
        }

        // 2. Evaluate COOL / REGRET at x80 mark once per section
        if (level % 100 >= 80 && lastEvaluatedSection < currentSection) {
            lastEvaluatedSection = currentSection;
            MasterSectionTracker.SectionResult result =
                    sectionTracker.evaluateSection(currentSection, elapsedSeconds);

            if (result == MasterSectionTracker.SectionResult.COOL) {
                coolDisplayTime = now;
                gravityAtFloor = false;
                gravityAtCeiling = true;

                coolOffset++;
                int updated = computeEffectiveSpeedLevel();
                if (updated != speedLevel) {
                    speedLevel = updated;
                    applySpeedLevelPhysics(0);
                }
            } else if (result == MasterSectionTracker.SectionResult.REGRET) {
                regretDisplayTime = now;
                gradeTracker.applyRegret();
                gravityAtFloor = true;
                gravityAtCeiling = false;

                coolOffset = Math.max(0, coolOffset - 1);
                int updated = computeEffectiveSpeedLevel();
                if (updated != speedLevel) {
                    speedLevel = updated;
                    applySpeedLevelPhysics(100);
                }
            }
        }

        // 3. Section boundary transition (000 -> 100 -> ... -> 900)
        if (currentSection > lastSection) {
            lastSection = currentSection;
            completedSections++;
            sectionStartLevel = currentSection * 100;
            gravityAtFloor = false;
            gravityAtCeiling = false;

            speedLevel = computeEffectiveSpeedLevel();
            applySpeedLevelPhysics(level - sectionStartLevel);

            session.emitSoundCue(GameSession.SoundCue.SECTION_CLEAR);
        }
    }

    private void applySpeedLevelPhysics(int levelWithinSection) {
        lockDelay.setLockNs(MasterTables.getLockDelay(speedLevel));
        lockDelay.setLockResetLimit(LOCK_RESET_LIMIT);

        are.clearOverrides();
        MasterTables.applyARE(are, speedLevel);
        MasterTables.applyHandling(handlingConfig, speedLevel);
        MasterTables.applyGravity(gravity, speedLevel, levelWithinSection);
    }

    /* ========================== ROLL PHASE ========================== */

    private void checkRollTransition(GameSession session, double elapsedSeconds, long now) {
        if (rollTriggered || level < MAX_LEVEL) return;

        rollTriggered = true;
        rollBoardAnimComplete = false;
        rollStartTime = now;
        session.emitSoundCue(GameSession.SoundCue.SECTION_CLEAR);

        gradeTracker.addGradeValue(NORMAL_CLEAR_BONUS);

        RollPhase newPhase = sectionTracker.meetsInvisibleRequirements(
                elapsedSeconds,
                gradeTracker.getCurrentGrade()
        ) ? RollPhase.INVISIBLE : RollPhase.FADING;

        double overflow = gradeTracker.getGradeOverflow();

        session.getTimer().pause(now);
        masterRollPhase = newPhase;
        gradeTracker.setPhase(newPhase, overflow);
        fadeMap.triggerBoardFade(Board.ROWS, newPhase, now);
    }

    private void checkRollTimeout(long now, GameSession session) {
        if (!rollTriggered || masterRollPhase == RollPhase.NORMAL) return;
        if (now - rollStartTime >= ROLL_DURATION_NS) {
            onRollComplete(session);
        }
    }

    private void onRollComplete(GameSession session) {
        double overflow = gradeTracker.getGradeOverflow();
        if (masterRollPhase == RollPhase.INVISIBLE) {
            gradeTracker.addGradeValue(1.5 + overflow);
        } else {
            gradeTracker.addGradeValue(0.75 + overflow);
        }
        fadeMap.resetFadeStatus();
        session.clearGame();
    }

    /* ========================== HUD & RESULT ========================== */

    private void syncHUDState(long now, long elapsedMs) {
        int displayLevel = Math.min(level, MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = Math.min(sectionStart + 100, MAX_LEVEL);

        hudState.updateStats(displayLevel, sectionEnd, gradeTracker.getDisplayGrade(), elapsedMs);
        hudState.setGradeProgress(gradeTracker.getProgressToNextGrade());
        hudState.setCombo(gradeTracker.getCombo());
        hudState.setRollActive(masterRollPhase != RollPhase.NORMAL);
        hudState.setCoolAlpha(computeBannerAlpha(coolDisplayTime, now));
        hudState.setRegretAlpha(computeBannerAlpha(regretDisplayTime, now));
    }

    private double computeBannerAlpha(long startTimeNs, long nowNs) {
        if (startTimeNs < 0L || nowNs <= 0L) return 0.0;
        long elapsed = nowNs - startTimeNs;
        if (elapsed < 0L || elapsed >= BANNER_DISPLAY_DURATION_NS) return 0.0;

        long fadeStart = BANNER_DISPLAY_DURATION_NS - BANNER_FADE_WINDOW_NS;
        if (elapsed > fadeStart) {
            return 1.0 - (double) (elapsed - fadeStart) / BANNER_FADE_WINDOW_NS;
        }
        return 1.0;
    }

    private long currentNow() {
        return lastNowNs;
    }

    @Override
    public boolean isRollIntroAnimating() {
        return rollTriggered && !rollBoardAnimComplete;
    }
    @Override
    public boolean isRollActive() {
        return rollTriggered && rollBoardAnimComplete;
    }

    @Override
    public RollPhase getRollPhase() {
        return fadeMap != null ? fadeMap.getRollPhase() : RollPhase.NORMAL;
    }

    @Override
    public boolean isInvisible() {
        return masterRollPhase == RollPhase.INVISIBLE;
    }

    @Override
    public FadeMap getFadeMap() {
        return (masterRollPhase != RollPhase.NORMAL) ? fadeMap : null;
    }

    @Override
    public GameResult getResult() {
        RollPhase.GradeScale active = gradeTracker.getActiveGrade();
        long baseSortValue = 0L;

        if (active instanceof MasterClassicGrade mg) {
            baseSortValue = mg.ordinal();
        } else if (active instanceof RollGrade rg) {
            baseSortValue = MasterClassicGrade.values().length + rg.ordinal();
        }

        long sortValue = (baseSortValue * 1000L) + this.level;
        return new GameResult(gradeTracker.getDisplayGrade(), sortValue);
    }

    @Override
    public void debugSetLevel(int targetLevel) {
        level = Math.clamp(targetLevel, 0, MAX_LEVEL);
        sectionStartLevel = (level / 100) * 100;
        lastSection = level / 100;
        completedSections = lastSection;
        lastCueSection = lastSection - 1;
        lastEvaluatedSection = lastSection - 1;
        coolOffset = 0;
        speedLevel = computeEffectiveSpeedLevel();
        applySpeedLevelPhysics(level - sectionStartLevel);
        syncHUDState(currentNow(), 0L);
    }

    public int getLevel() {
        return level;
    }

    @Override
    public int getSpeedLevel() {
        return speedLevel;
    }
}