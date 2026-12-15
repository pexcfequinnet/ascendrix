package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GarbageSpawner;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;
import org.example.ascendrix.core.mechanics.LockDelayTimer;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.SRS;
import org.example.ascendrix.core.mechanics.rotation.RotationSystem;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.mode.master_extra.MasterExtraGrade;
import org.example.ascendrix.core.mode.master_extra.MasterExtraGradeTracker;
import org.example.ascendrix.core.mode.master_extra.MasterExtraTables;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;

public class MasterExtraRuleset extends BaseModeRuleset {

    public static final int MAX_LEVEL = 1500;
    private static final int MONOCHROME_START_LEVEL = 1000;

    private static final int DEFAULT_LOCK_RESET_LIMIT = 15;
    private static final int ROLL_LOCK_RESET_LIMIT    = 8;

    // Torikan checkpoints (500, 1000, 1300)
    private static final int TORIKAN_GATE_1        = 500;
    private static final int TORIKAN_GATE_2        = 1000;
    private static final int TORIKAN_GATE_3        = 1500;
    private static final long TIME_LIMIT_500_MS    = 183_000L; // 3:03
    private static final long TIME_LIMIT_1000_MS   = 330_000L; // 5:30
    private static final long TIME_LIMIT_1500_MS   = 475_000L; // 7:55

    private static final long ROLL_DURATION_NS           = 60_000_000_000L;
    private static final long REGRET_DISPLAY_DURATION_NS = 3_000_000_000L;
    private static final long REGRET_FADE_WINDOW_NS      = 500_000_000L;

    private final HandlingConfig handlingConfig;
    private final MasterExtraGradeTracker gradeTracker = new MasterExtraGradeTracker();
    private final GarbageSpawner garbageSpawner = new GarbageSpawner();

    private int currentSpdLv = MasterExtraTables.getSpeedLevel(0);
    private int level = 0;
    private int lastSection = 0;
    private int currentSectionQuads = 0;
    private long sectionStartTimeNs = 0L;
    private int lastCueSection = -1;
    private boolean timeLimitTriggered = false;
    private boolean rollTriggered = false;
    private long rollStartTime = -1L;
    private long regretDisplayTime = -1L;
    private long lastNowNs = 1_000_000_000L;

    private MasterExtraRuleset(HandlingConfig handlingConfig,
                               MovementProcessor handling,
                               GravityModel gravity,
                               LockDelay lockDelay,
                               ARETimer are,
                               RotationSystem rotationSystem) {
        super(GameMode.MASTER_EXTRA, handling, gravity, lockDelay, are, rotationSystem);
        this.handlingConfig = handlingConfig;
        applySectionPhysics(0);
        syncHUDState(0L, 0L);
    }

    public static MasterExtraRuleset create() {
        HandlingConfig config = HandlingConfig.defaultConfig();
        ARETimer are = new ARETimer(
                MasterExtraTables.framesToNs(16.0),
                MasterExtraTables.framesToNs(12.0),
                MasterExtraTables.framesToNs(14.0)
        );
        GravityModel gravity = new GravityModel(20.0);
        LockDelayTimer lockDelay = new LockDelayTimer(
                MasterExtraTables.getSectionLockDelay(0),
                MasterExtraTables.getSectionLockResetLimit(0)
        );

        return new MasterExtraRuleset(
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
        long elapsedMs = session.getTimer().getElapsedMs(now);

        checkRollTimeout(now, session);
        if (!timeLimitTriggered) {
            long garbageInterval = rollTriggered
                    ? GarbageSpawner.PAUSED
                    : MasterExtraTables.getGarbageInterval(level);
            garbageSpawner.update(now, garbageInterval, session);
        }

        syncHUDState(now, elapsedMs);
    }

    @Override
    public void onPieceSpawned(GameSession session) {
        if (rollTriggered || timeLimitTriggered) return;
        long eventNow = currentNow();
        if (level < MAX_LEVEL - 1 && level % 100 != 99) {
            level++;
        }

        long elapsedNs = session.getTimer().getElapsedNs(eventNow);
        checkSectionTransition(session, elapsedNs, eventNow);
        int sectionIdx = MasterExtraTables.getSectionIndex(level);

        MasterExtraTables.applySectionARE(are, sectionIdx);
        MasterExtraTables.applySectionHandling(handlingConfig, sectionIdx);
        lockDelay.setLockNs(MasterExtraTables.getSectionLockDelay(sectionIdx));
        syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
    }

    @Override
    public void onPiecePlaced(GameSession session) {
        long eventNow = currentNow();
        long elapsedNs = session.getTimer().getElapsedNs(eventNow);
        checkSectionTransition(session, elapsedNs, eventNow);
    }

    @Override
    public void onLinesCleared(int lines,
                               SpinType spin,
                               int dropRows,
                               TetrominoQueue.DropType dropType,
                               GameSession session) {
        long eventNow = currentNow();
        hudState.recordClear(spin, lines, eventNow);

        long elapsedMs = session.getTimer().getElapsedMs(eventNow);

        if (!rollTriggered && !timeLimitTriggered && lines > 0) {
            int previousLevel = level;
            switch (lines) {
                case 1 -> level = Math.min(level + 1, MAX_LEVEL);
                case 2 -> level = Math.min(level + 2, MAX_LEVEL);
                case 3 -> level = Math.min(level + 3, MAX_LEVEL);
                case 4 -> level = Math.min(level + 6, MAX_LEVEL);
                default -> {}
            }

            long elapsedNs = session.getTimer().getElapsedNs(eventNow);
            if (checkTorikanGate(previousLevel, elapsedMs, session)) {
                checkSectionTransition(session, elapsedNs, eventNow);
                syncHUDState(eventNow, elapsedMs);
                return;
            }
            if (!rollTriggered && lines == 4) {
                currentSectionQuads++;
            }
            checkSectionTransition(session, elapsedNs, eventNow);
            checkRollTransition(session, eventNow);
        }

        syncHUDState(eventNow, elapsedMs);
    }

    /* ========================== SECTIONS, CHECKPOINTS & ROLL ========================== */

    private boolean checkTorikanGate(int previousLevel, long elapsedMs, GameSession session) {
        if (previousLevel < TORIKAN_GATE_1 && level >= TORIKAN_GATE_1 && elapsedMs > TIME_LIMIT_500_MS) {
            level = TORIKAN_GATE_1;
            timeLimitTriggered = true;
            session.clearGame();
            return true;
        }
        if (previousLevel < TORIKAN_GATE_2 && level >= TORIKAN_GATE_2 && elapsedMs > TIME_LIMIT_1000_MS) {
            level = TORIKAN_GATE_2;
            timeLimitTriggered = true;
            session.clearGame();
            return true;
        }
        if (previousLevel < TORIKAN_GATE_3 && level >= TORIKAN_GATE_3 && elapsedMs > TIME_LIMIT_1500_MS) {
            level = TORIKAN_GATE_3;
            timeLimitTriggered = true;
            session.clearGame();
            return true;
        }
        return false;
    }

    private void checkSectionTransition(GameSession session, long elapsedNs, long now) {
        // 1. x99 warning cue (fires only if level lands on 099, 199, ..., 1499—skipped if jumped over)
        int currentSection = level / 100;
        if (currentSection < MasterExtraTables.SECTION_COUNT
                && level % 100 == 99
                && lastCueSection < currentSection) {
            lastCueSection = currentSection;
            if (session != null) {
                session.emitSoundCue(GameSession.SoundCue.LEVEL_99);
            }
        }

        if (currentSection <= lastSection) return;

        while (lastSection < currentSection) {
            int completedSectionStart = lastSection * 100;
            long sectionDurationNs = Math.max(0L, elapsedNs - sectionStartTimeNs);

            boolean regret = gradeTracker.onSectionCompleted(
                    completedSectionStart,
                    sectionDurationNs,
                    currentSectionQuads
            );
            currentSectionQuads = 0;

            if (regret) {
                regretDisplayTime = now;
            }
            if (session != null) {
                session.emitSoundCue(regret
                        ? GameSession.SoundCue.REGRET
                        : GameSession.SoundCue.SECTION_CLEAR);
            }

            sectionStartTimeNs = elapsedNs;
            lastSection++;
        }

        int targetSpdLv = MasterExtraTables.getSpeedLevel(level);
        if (targetSpdLv != currentSpdLv) {
            currentSpdLv = targetSpdLv;
            applySectionPhysics(MasterExtraTables.getSectionIndex(level));
        }
    }

    private void checkRollTransition(GameSession session, long now) {
        if (rollTriggered || timeLimitTriggered || level < MAX_LEVEL) return;

        rollTriggered = true;
        rollStartTime = now;
        session.getTimer().pause(now);
        garbageSpawner.reset();
        session.emitSoundCue(GameSession.SoundCue.MODE_CLEAR);

        currentSpdLv = MasterExtraTables.getSpeedLevel(MAX_LEVEL);
        applySectionPhysics(MasterExtraTables.getSectionIndex(MAX_LEVEL));
    }

    private void checkRollTimeout(long now, GameSession session) {
        if (!rollTriggered) return;
        if (rollStartTime < 0L) {
            rollStartTime = now;
        }
        if (now - rollStartTime >= ROLL_DURATION_NS) {
            gradeTracker.onCreditRollCleared();
            syncHUDState(now, session.getTimer().getElapsedMs(now));
            session.clearGame();
        }
    }

    private void applySectionPhysics(int sectionIdx) {
        MasterExtraTables.applyGravity(gravity);
        MasterExtraTables.applySectionARE(are, sectionIdx);
        MasterExtraTables.applySectionHandling(handlingConfig, sectionIdx);
        lockDelay.setLockNs(MasterExtraTables.getSectionLockDelay(sectionIdx));
        lockDelay.setLockResetLimit(rollTriggered ? ROLL_LOCK_RESET_LIMIT : DEFAULT_LOCK_RESET_LIMIT);
    }

    /* ========================== CAPABILITY FLAGS ========================== */

    @Override
    public boolean isRollActive() {
        return rollTriggered;
    }

    @Override
    public boolean isDecolorActive() {
        return level >= MONOCHROME_START_LEVEL && level < MAX_LEVEL;
    }

    /* ========================== HUD & RESULT ========================== */

    private void syncHUDState(long now, long elapsedMs) {
        int displayLevel = Math.min(level, MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = Math.min(sectionStart + 100, MAX_LEVEL);

        hudState.updateStats(displayLevel, sectionEnd, gradeTracker.getDisplayGrade(), elapsedMs);
        hudState.setRollActive(rollTriggered);
        hudState.setRollCleared(gradeTracker.getCurrentGrade().isGrandMaster());
        hudState.setRegretAlpha(computeRegretAlpha(now));
    }

    private double computeRegretAlpha(long nowNs) {
        if (regretDisplayTime < 0L || nowNs <= 0L) return 0.0;
        long elapsed = nowNs - regretDisplayTime;
        if (elapsed < 0L || elapsed >= REGRET_DISPLAY_DURATION_NS) return 0.0;

        long fadeStart = REGRET_DISPLAY_DURATION_NS - REGRET_FADE_WINDOW_NS;
        if (elapsed > fadeStart) {
            return 1.0 - (double) (elapsed - fadeStart) / REGRET_FADE_WINDOW_NS;
        }
        return 1.0;
    }

    private long currentNow() {
        return lastNowNs;
    }
    @Override
    public GameResult getResult() {
        MasterExtraGrade grade = gradeTracker.getCurrentGrade();
        long sortValue = (grade.ordinal() * 10_000L) + this.level;
        return new GameResult(gradeTracker.getDisplayGrade(), sortValue);
    }

    @Override
    public void debugSetLevel(int targetLevel) {
        long now = currentNow();
        level = Math.clamp(targetLevel, 0, MAX_LEVEL);
        lastSection = level / 100;
        sectionStartTimeNs = 0L;
        regretDisplayTime = -1L;

        timeLimitTriggered = false;
        rollTriggered = false;
        rollStartTime = -1L;

        currentSectionQuads = 0;
        gradeTracker.reset();
        garbageSpawner.reset();

        for (int s = 0; s < lastSection; s++) {
            int sectionStart = s * 100;
            gradeTracker.onSectionCompleted(
                    sectionStart,
                    0L,
                    MasterExtraTables.getRequiredQuadsForSection(sectionStart)
            );
        }

        if (level >= MAX_LEVEL) {
            rollTriggered = true;
            rollStartTime = now;
        }

        currentSpdLv = MasterExtraTables.getSpeedLevel(level);
        applySectionPhysics(MasterExtraTables.getSectionIndex(level));
        syncHUDState(now, 0L);
    }

    public int getLevel()                            { return level; }

    @Override
    public int getSpeedLevel() {
        return currentSpdLv;
    }

    @Override
    public boolean isTorikanFailed() {
        return timeLimitTriggered;
    }
}