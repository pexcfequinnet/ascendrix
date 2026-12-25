package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.FadeMap;
import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;
import org.example.ascendrix.core.mechanics.LockDelayTimer;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.RotationSystem;
import org.example.ascendrix.core.mechanics.rotation.SRS;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.mode.master.MasterGradeTracker;
import org.example.ascendrix.core.mode.master.MasterSectionTracker;
import org.example.ascendrix.core.mode.master.MasterTables;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;

public class MasterRuleset extends BaseModeRuleset {

    public static final int MAX_LEVEL = 999;
    private static final int SECTION_EVAL_LEVEL = 70;
    private static final int COOL_TRIGGER_LEVEL = 80;
    private static final int LOCK_RESET_LIMIT = 15;
    private static final long ROLL_DURATION_NS = 60_000_000_000L;
    private static final double NORMAL_CLEAR_BONUS = 1.5;
    private static final double FADING_ROLL_CLEAR_BONUS = 1.75;
    private static final double INVISIBLE_ROLL_CLEAR_BONUS = 2.0;

    private final HandlingConfig handlingConfig;
    private final MasterGradeTracker masterGradeTracker = new MasterGradeTracker();
    private final MasterSectionTracker sectionTracker = new MasterSectionTracker();
    private final FadeMap fadeMap = new FadeMap();

    private int speedLevel = 1;
    private int coolOffset = 0;
    private int level = 0;
    private int lastSection = 0;
    private int sectionStartLevel = 0;
    private int quadsInSection = 0;

    private boolean gravityAtFloor = false;
    private boolean gravityAtCeiling = false;

    // Section timer & COOL / REGRET state
    private double sectionStartTimeSeconds = 0.0;
    private int lastEvaluatedSection = -1;
    private int pendingCoolSection = -1;
    private long coolDisplayTime = -1L;
    private long regretDisplayTime = -1L;
    private static final long BORDER_FLASH_DURATION_NS = 650_000_000L;
    // Roll state
    private RollPhase masterRollPhase = RollPhase.NORMAL;
    private long rollStartTime = -1L;
    private boolean rollTriggered = false;
    private boolean rollBoardAnimComplete = false;
    private long lastNowNs = 1_000_000_000L;
    private int lastCueSection = -1; // tracks which section (0..9) already fired its x99 cue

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
        lockDelay.setLockNs(MasterTables.getLockDelay(speedLevel));
        lockDelay.setLockResetLimit(LOCK_RESET_LIMIT);
        MasterTables.applyGravity(gravity, speedLevel, resolveGravityPosition());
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
        MasterTables.applyGravity(gravity, speedLevel, resolveGravityPosition());
    }

    @Override
    public void onLinesCleared(int lines,
                               SpinType spin,
                               int dropRows,
                               TetrominoQueue.DropType dropType,
                               GameSession session) {
        long eventNow = currentNow();
        hudState.recordClear(spin, lines, eventNow);

        if (lines == 4) {
            quadsInSection++;
        }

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
            masterGradeTracker.resetCombo();
            syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
            return;
        }

        int gradeTier = resolveGradeTier(speedLevel);
        masterGradeTracker.decay(gradeTier);
        masterGradeTracker.calculate(lines, spin, gradeTier);

        checkRollTransition(session, elapsedSeconds, eventNow);

        syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
    }
    /* ========================== SECTIONS & SPEED LEVELS ========================== */

    private int resolveGradeTier(int speedLevel) {
        if (speedLevel >= 10) return 4;
        if (speedLevel >= 8) return 3;
        if (speedLevel >= 6) return 2;
        return 1;
    }
    private int resolveGravityPosition() {
        if (gravityAtFloor)   return 100;
        if (gravityAtCeiling) return 0;
        return Math.clamp(level - sectionStartLevel, 0, 99);
    }

    private int computeEffectiveSpeedLevel() {
        int base = MasterTables.getBaseSpeedLevel(level);
        return Math.clamp(base + coolOffset, base, MasterTables.MAX_SPEED_LEVEL);
    }

    private void checkSectionTransition(int prevLevel, double elapsedSeconds, long now, GameSession session) {
        if (sectionStartTimeSeconds < 0.0) {
            sectionStartTimeSeconds = elapsedSeconds;
        }

        int prevSection = prevLevel / 100;
        int currentSection = level / 100;

        // 1. x99 warning cue (fires only if level actually lands on 99, 199, ..., 899, or 998)
        int stopLevel = (prevSection == 9) ? 998 : (prevSection * 100 + 99);
        if (level == stopLevel && lastCueSection < prevSection) {
            lastCueSection = prevSection;
            session.emitSoundCue(GameSession.SoundCue.LEVEL_99);
        }

        // 2a. Safety net: if a jump crosses into the next section before x70/x80 ran,
        //     finish evaluating/triggering the previous section before resetting the timer.
        if (currentSection > lastSection) {
            if (lastEvaluatedSection < lastSection) {
                evaluateSection(lastSection, elapsedSeconds, now, session);
            }
            if (pendingCoolSection == lastSection) {
                triggerCool(now, session);
            }
        }

        // 2b. Evaluate at x70 once per section (queues COOL without firing the effect yet)
        if (level % 100 >= SECTION_EVAL_LEVEL && lastEvaluatedSection < currentSection) {
            evaluateSection(currentSection, elapsedSeconds, now, session);
        }

        // 2c. Fire pending COOL effect at x80
        if (pendingCoolSection == currentSection && level % 100 >= COOL_TRIGGER_LEVEL) {
            triggerCool(now, session);
        }

        // 3. Section boundary transition (000 -> 100 -> ... -> 900)
        if (currentSection > lastSection) {
            lastSection = currentSection;
            sectionStartLevel = currentSection * 100;
            sectionStartTimeSeconds = elapsedSeconds;
            quadsInSection = 0;      // reset for the new section
            pendingCoolSection = -1;
            gravityAtFloor = false;
            gravityAtCeiling = false;

            speedLevel = computeEffectiveSpeedLevel();
            applySpeedLevelPhysics(level - sectionStartLevel);

            session.emitSoundCue(GameSession.SoundCue.SECTION_CLEAR);
        }
    }

    private void evaluateSection(int sectionIndex, double elapsedSeconds, long now, GameSession session) {
        lastEvaluatedSection = sectionIndex;
        double sectionElapsedSeconds = Math.max(0.0, elapsedSeconds - sectionStartTimeSeconds);
        MasterSectionTracker.SectionResult result =
                sectionTracker.evaluateSection(sectionIndex, sectionElapsedSeconds, quadsInSection);

        if (result == MasterSectionTracker.SectionResult.COOL) {
            // Recorded now using x70 timing; visual, audio, and speed boost wait until x80.
            pendingCoolSection = sectionIndex;
        } else if (result == MasterSectionTracker.SectionResult.REGRET) {
            regretDisplayTime = now;
            masterGradeTracker.applyRegret();
            gravityAtFloor = true;
            gravityAtCeiling = false;
            session.emitSoundCue(GameSession.SoundCue.REGRET);

            coolOffset = Math.max(0, coolOffset - 1);
            int updated = computeEffectiveSpeedLevel();
            if (updated != speedLevel) {
                speedLevel = updated;
                applySpeedLevelPhysics(100);
            }
        }
    }

    private void triggerCool(long now, GameSession session) {
        pendingCoolSection = -1;
        coolDisplayTime = now;
        gravityAtFloor = false;
        gravityAtCeiling = true;
        session.emitSoundCue(GameSession.SoundCue.COOL);

        coolOffset++;
        int updated = computeEffectiveSpeedLevel();
        if (updated != speedLevel) {
            speedLevel = updated;
            applySpeedLevelPhysics(0);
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
        session.emitSoundCue(GameSession.SoundCue.MODE_CLEAR);

        // Apply before switching phase so it helps m9 reach M without passing 31.50
        masterGradeTracker.addGradeValue(NORMAL_CLEAR_BONUS);

        RollPhase newPhase = sectionTracker.meetsInvisibleRequirements(
                elapsedSeconds,
                masterGradeTracker.getCurrentGrade()
        ) ? RollPhase.INVISIBLE : RollPhase.FADING;

        session.getTimer().pause(now);
        masterRollPhase = newPhase;
        masterGradeTracker.setPhase(newPhase);
        fadeMap.triggerBoardFade(Board.ROWS, newPhase, now);
    }

    private void checkRollTimeout(long now, GameSession session) {
        if (!isRollActive()) return;
        if (now - rollStartTime >= ROLL_DURATION_NS) {
            onRollComplete(now, session);
        }
    }

    private void onRollComplete(long now, GameSession session) {
        double clearBonus = (masterRollPhase == RollPhase.INVISIBLE)
                ? INVISIBLE_ROLL_CLEAR_BONUS
                : FADING_ROLL_CLEAR_BONUS;

        masterGradeTracker.completeRoll(clearBonus);
        fadeMap.resetFadeStatus();
        syncHUDState(now, session.getTimer().getElapsedMs(now));
        session.clearGame();
    }

    /* ========================== HUD & RESULT ========================== */

    private void syncHUDState(long now, long elapsedMs) {
        int displayLevel = Math.min(level, MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = Math.min(sectionStart + 100, MAX_LEVEL);

        hudState.setGradeValue(masterGradeTracker.getGrade());
        hudState.updateStats(displayLevel, sectionEnd, masterGradeTracker.getDisplayGrade(), elapsedMs);
        hudState.setGradeProgress(masterGradeTracker.getProgressToNextGrade());
        hudState.setCombo(masterGradeTracker.getCombo());
        hudState.setRollActive(masterRollPhase != RollPhase.NORMAL);
        hudState.setCoolAlpha(computeFlashAlpha(coolDisplayTime, now));
        hudState.setRegretAlpha(computeFlashAlpha(regretDisplayTime, now));
    }

    private double computeFlashAlpha(long startTimeNs, long nowNs) {
        if (startTimeNs < 0L || nowNs <= 0L) return 0.0;
        long elapsed = nowNs - startTimeNs;
        if (elapsed < 0L || elapsed >= BORDER_FLASH_DURATION_NS) return 0.0;

        double t = 1.0 - ((double) elapsed / BORDER_FLASH_DURATION_NS);
        return t * t;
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
        return fadeMap.getRollPhase();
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
        long sortValue = (masterGradeTracker.getActiveGrade().ordinal() * 1000L) + this.level;
        return new GameResult(masterGradeTracker.getDisplayGrade(), sortValue);
    }

    @Override
    public void debugSetLevel(int targetLevel) {
        level = Math.clamp(targetLevel, 0, MAX_LEVEL);
        sectionStartLevel = (level / 100) * 100;
        lastSection = level / 100;
        lastCueSection = lastSection - 1;
        lastEvaluatedSection = lastSection - 1;
        pendingCoolSection = -1;     // prevent stale pending COOL after warp
        quadsInSection = 0;          // reset for the warped section
        sectionStartTimeSeconds = -1.0;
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