package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.FadeMap;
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
import org.example.ascendrix.core.mode.overdrive.OverdriveGradeTracker;
import org.example.ascendrix.core.mode.overdrive.OverdriveSectionTracker;
import org.example.ascendrix.core.mode.overdrive.OverdriveTables;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;

public class OverdriveRuleset extends BaseModeRuleset {

    public static final int MAX_LEVEL = 2500;
    public static final int SECTION_COUNT = 25;
    public static final long ROLL_DURATION_MS = 60_000L;

    public static final long TORIKAN_500_MS = 180_000L;
    public static final long TORIKAN_1000_MS = 300_000L;
    public static final long TORIKAN_2000_MS = 480_000L;
    private boolean torikan500Checked = false;
    private boolean torikan1000Checked = false;
    private boolean torikan2000Checked = false;
    private boolean timeLimitTriggered = false;
    private long torikanWipeEndNs = -1L;

    public static final long GM_CLEAR_MAX_MS = 600_000L;
    public static final long GOLD_GM_CLEAR_MAX_MS = 540_000L;
    public static final int ROLL_LOCK_RESET_LIMIT = 8;

    private static final int NORMAL_LOCK_RESET_LIMIT = 15;
    private static final long ROLL_DURATION_NS = ROLL_DURATION_MS * 1_000_000L;
    private static final long BANNER_DISPLAY_DURATION_NS = 3_000_000_000L;
    private static final long BANNER_FADE_WINDOW_NS = 500_000_000L;

    private final HandlingConfig config;
    private final OverdriveGradeTracker gradeTracker = new OverdriveGradeTracker();
    private final OverdriveSectionTracker sectionTracker = new OverdriveSectionTracker();
    private final GarbageSpawner garbageSpawner = new GarbageSpawner();
    private final FadeMap fadeMap = new FadeMap();

    private RollPhase rollPhase = RollPhase.NORMAL;
    private int level = 0;
    private int currentSection = 0;
    private long sectionStartTimeNs = -1L;
    private long regretDisplayTime = -1L;


    private long clear2500TimeMs = -1L;
    private boolean rollActive = false;
    private long rollStartTimeNs = -1L;
    private long lastNowNs = 1_000_000_000L;

    private OverdriveRuleset(HandlingConfig config,
                             MovementProcessor handling,
                             GravityModel gravity,
                             LockDelay lockDelay,
                             ARETimer are,
                             RotationSystem rotationSystem) {
        super(GameMode.OVERDRIVE, handling, gravity, lockDelay, are, rotationSystem);
        this.config = config;
        applySectionPhysics(0);
        syncHUDState(0L, 0L);
    }

    public static OverdriveRuleset create() {
        HandlingConfig config = HandlingConfig.defaultConfig();
        ARETimer are = new ARETimer(
                OverdriveTables.framesToNs(12.0),
                OverdriveTables.framesToNs(5.0),
                OverdriveTables.framesToNs(5.0)
        );
        GravityModel gravity = new GravityModel(20.0);
        LockDelayTimer lockDelay = new LockDelayTimer(
                OverdriveTables.getSectionLockDelay(0),
                OverdriveTables.getSectionLockResetLimit(0)
        );

        return new OverdriveRuleset(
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
        if (sectionStartTimeNs < 0L) {
            sectionStartTimeNs = now;
        }

        if (rollPhase != RollPhase.NORMAL) {
            fadeMap.updateFrameTime(now);
        }

        checkRollTimeout(now, session);
        if (!timeLimitTriggered) {
            long garbageInterval = OverdriveTables.getGarbageInterval(level);
            garbageSpawner.update(now, garbageInterval, session);
        }

        long elapsedMs = session.getTimer().getElapsedMs(now);
        syncHUDState(now, elapsedMs);
    }

    @Override
    public void onPieceSpawned(GameSession session) {
        if (rollActive || timeLimitTriggered) return;

        long eventNow = currentNow();
        if (sectionStartTimeNs < 0L) {
            sectionStartTimeNs = eventNow;
        }

        int sectionCap = (level >= 2400) ? 98 : 99;
        if (level < MAX_LEVEL && level % 100 != sectionCap) {
            level++;
        }

        checkSectionTransition(eventNow, session);
        int sectionIdx = OverdriveTables.getSectionIndex(level);
        OverdriveTables.applyGravity(gravity, level);
        OverdriveTables.applySectionARE(are, sectionIdx);
        lockDelay.setLockNs(OverdriveTables.getSectionLockDelay(sectionIdx));
        lockDelay.setLockResetLimit(NORMAL_LOCK_RESET_LIMIT);
        syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
    }

    @Override
    public void onPiecePlaced(GameSession session) {
        long eventNow = currentNow();
        if ((rollPhase == RollPhase.FADING || isInvisible()) && session.getLastLockedBlocks() != null) {
            fadeMap.add(
                    session.getLastLockedBlocks(),
                    session.getLastLockedX(),
                    session.getLastLockedY(),
                    eventNow
            );
        }

        checkSectionTransition(eventNow, session);
        int sectionIdx = OverdriveTables.getSectionIndex(level);
        OverdriveTables.applyGravity(gravity, level);
        OverdriveTables.applySectionARE(are, sectionIdx);
        OverdriveTables.applySectionLockDelay(lockDelay, sectionIdx);
        syncHUDState(eventNow, session.getTimer().getElapsedMs(eventNow));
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

        if (!rollActive && !timeLimitTriggered && lines > 0) {
            int previousLevel = level;
            int increment = switch (lines) {
                case 1 -> 1;
                case 2 -> 2;
                case 3 -> 3;
                case 4 -> 6;
                default -> 0;
            };
            level = Math.min(level + increment, MAX_LEVEL);

            if (checkTorikan(previousLevel, level, elapsedMs, eventNow, session)) {
                syncHUDState(eventNow, elapsedMs);
                return;
            }

            checkSectionTransition(eventNow, session);

            if (level >= MAX_LEVEL) {
                startCreditRoll(eventNow, elapsedMs, session);
            }
        }

        syncHUDState(eventNow, elapsedMs);
    }

    private void triggerTorikanClear(int gateLevel, long now, GameSession session) {
        level = gateLevel;
        timeLimitTriggered = true;
        checkSectionTransition(now, session);

        session.getTimer().pause(now);
        rollPhase = RollPhase.INVISIBLE;
        fadeMap.triggerBoardFade(Board.ROWS, RollPhase.INVISIBLE, now);
        // Match FadeMap's full-board wipe duration (or adjust if FadeMap exposes getWipeDurationNs())
        torikanWipeEndNs = now + 800_000_000L;
    }
    /* ========================== SECTIONS, TORIKAN & ROLL ========================== */

    private void checkSectionTransition(long now, GameSession session) {
        int newSection = OverdriveTables.getSectionIndex(level);
        if (newSection <= currentSection) return;

        for (int sec = currentSection; sec < newSection && sec < SECTION_COUNT; sec++) {
            double sectionTimeSec = (sectionStartTimeNs >= 0L)
                    ? Math.max(0.0, (now - sectionStartTimeNs) / 1_000_000_000.0)
                    : 0.0;
            OverdriveSectionTracker.SectionResult result =
                    sectionTracker.evaluate(sec, sectionTimeSec, gradeTracker);
            boolean isRegret = (result == OverdriveSectionTracker.SectionResult.REGRET);
            if (isRegret) {
                regretDisplayTime = now;
            }
            if (session != null) {
                session.emitSoundCue(isRegret
                        ? GameSession.SoundCue.REGRET
                        : GameSession.SoundCue.SECTION_CLEAR);
            }
            sectionStartTimeNs = now;
        }

        currentSection = newSection;
        applySectionPhysics(currentSection);
        updateVisibilityPhase(now);
    }

    private void applySectionPhysics(int sectionIdx) {
        OverdriveTables.applySectionARE(are, sectionIdx);
        OverdriveTables.applySectionHandling(config, sectionIdx);
        OverdriveTables.applyGravity(gravity, level);
        lockDelay.setLockNs(OverdriveTables.getSectionLockDelay(sectionIdx));
        lockDelay.setLockResetLimit(rollActive ? ROLL_LOCK_RESET_LIMIT : NORMAL_LOCK_RESET_LIMIT);
    }

    private void updateVisibilityPhase(long now) {
        if (rollActive) {
            if (rollPhase != RollPhase.INVISIBLE) {
                rollPhase = RollPhase.INVISIBLE;
                fadeMap.triggerBoardFade(Board.ROWS, RollPhase.INVISIBLE, now);
            }
        } else if (level >= 2400) {
            if (rollPhase != RollPhase.INVISIBLE) {
                rollPhase = RollPhase.INVISIBLE;
                fadeMap.activateInvisible(now);
            }
        } else if (level >= 2000) {
            OverdriveTables.FadeEntry fade = OverdriveTables.getFadeEntry(currentSection);
            if (rollPhase != RollPhase.FADING) {
                rollPhase = RollPhase.FADING;
                fadeMap.activateFading(now, fade.delayNs(), fade.durationNs());
            } else {
                fadeMap.setFadingTimingNs(fade.delayNs(), fade.durationNs());
            }
        } else {
            rollPhase = RollPhase.NORMAL;
        }
    }

    private boolean checkTorikan(int previousLevel, int currentLevel, long elapsedMs, long now, GameSession session) {
        if (!torikan500Checked && previousLevel < 500 && currentLevel >= 500) {
            torikan500Checked = true;
            if (elapsedMs > TORIKAN_500_MS) {
                endAtTorikan(500, now, session);
                return true;
            }
        }
        if (!torikan1000Checked && previousLevel < 1000 && currentLevel >= 1000) {
            torikan1000Checked = true;
            if (elapsedMs > TORIKAN_1000_MS) {
                endAtTorikan(1000, now, session);
                return true;
            }
        }
        if (!torikan2000Checked && previousLevel < 2000 && currentLevel >= 2000) {
            torikan2000Checked = true;
            if (elapsedMs > TORIKAN_2000_MS) {
                endAtTorikan(2000, now, session);
                return true;
            }
        }
        return false;
    }

    private void endAtTorikan(int gateLevel, long now, GameSession session) {
        level = gateLevel;
        timeLimitTriggered = true;
        checkSectionTransition(now, session);
        session.getTimer().pause(now);
        rollPhase = RollPhase.INVISIBLE;
        fadeMap.triggerBoardFade(Board.ROWS, RollPhase.INVISIBLE, now);
        session.clearGame();
    }

    private void startCreditRoll(long now, long clear2500TimeMs, GameSession session) {
        if (rollActive || timeLimitTriggered) return;
        this.rollActive = true;
        this.clear2500TimeMs = clear2500TimeMs;
        this.rollStartTimeNs = now;
        this.rollPhase = RollPhase.INVISIBLE;

        garbageSpawner.reset();
        applySectionPhysics(OverdriveTables.getSectionIndex(MAX_LEVEL));

        session.getTimer().pause(now);
        session.emitSoundCue(GameSession.SoundCue.ROLL_START);
        fadeMap.triggerBoardFade(Board.ROWS, RollPhase.INVISIBLE, now);
    }

    private void checkRollTimeout(long now, GameSession session) {
        if (!rollActive) return;
        if (rollStartTimeNs < 0L) {
            rollStartTimeNs = now;
        }
        if (now - rollStartTimeNs >= ROLL_DURATION_NS) {
            onRollComplete(now, session);
        }
    }

    private void onRollComplete(long now, GameSession session) {
        gradeTracker.onRollCleared(clear2500TimeMs);
        fadeMap.resetFadeStatus();
        syncHUDState(now, session.getTimer().getElapsedMs(now));
        session.clearGame();
    }

    /* ========================== HUD & RESULT ========================== */

    private void syncHUDState(long now, long elapsedMs) {
        int displayLevel = Math.min(level, MAX_LEVEL);
        int sectionStart = (displayLevel / 100) * 100;
        int sectionEnd = (displayLevel == MAX_LEVEL) ? MAX_LEVEL : Math.min(sectionStart + 100, MAX_LEVEL);

        hudState.updateStats(displayLevel, sectionEnd, gradeTracker.getDisplayGrade(), elapsedMs);
        hudState.setRollActive(rollActive);
        hudState.setRollCleared(gradeTracker.isRollCleared());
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
    public boolean isRollActive() {
        return rollActive;
    }

    @Override
    public RollPhase getRollPhase() {
        return rollPhase;
    }

    @Override
    public boolean isDecolorActive() {
        return level >= 1000;
    }

    @Override
    public boolean isInvisible() {
        return rollActive || level >= 2400;
    }

    @Override
    public FadeMap getFadeMap() {
        return (rollPhase != RollPhase.NORMAL) ? fadeMap : null;
    }

    @Override
    public GameResult getResult() {
        long sortValue = (gradeTracker.getSortRank() * 10_000L) + this.level;
        return new GameResult(gradeTracker.getDisplayGrade(), sortValue);
    }

    @Override
    public void debugSetLevel(int targetLevel) {
        long now = currentNow();
        level = Math.clamp(targetLevel, 0, MAX_LEVEL);
        currentSection = OverdriveTables.getSectionIndex(level);
        sectionStartTimeNs = now;
        regretDisplayTime = -1L;

        torikan500Checked = level >= 500;
        torikan1000Checked = level >= 1000;
        torikan2000Checked = level >= 2000;
        timeLimitTriggered = false;
        rollActive = false;
        rollStartTimeNs = -1L;
        clear2500TimeMs = -1L;

        gradeTracker.reset();
        sectionTracker.reset();
        garbageSpawner.reset();
        fadeMap.resetFadeStatus();

        if (level >= MAX_LEVEL) {
            rollActive = true;
            rollStartTimeNs = now;
            clear2500TimeMs = 0L;
        }

        applySectionPhysics(currentSection);
        updateVisibilityPhase(now);
        syncHUDState(now, 0L);
    }

    public int getLevel() {
        return level;
    }

    @Override
    public int getSpeedLevel() {
        return OverdriveTables.getSpeedLevel(level);
    }
}