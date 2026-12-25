package org.example.ascendrix.core.state;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.FadeMap;
import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.core.mechanics.rotation.SRSSpinDetector;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.mode.RollPhase;
import org.example.ascendrix.core.mode.TutorialRuleset;
import org.example.ascendrix.core.piece.ActivePiece;
import org.example.ascendrix.core.piece.HoldSlot;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.piece.TetrominoType;

import java.util.Objects;
import java.util.Random;

public class GameSession {


    public enum SoundCue {
        MOVE, ROTATE, SOFT_DROP, HARD_DROP, LOCK, HOLD, IRS, IHS,
        LINE_CLEAR, LINE_CLEAR_QUAD,
        SPIN, BACK_TO_BACK, PERFECT_CLEAR,
        COMBO_1, COMBO_2, COMBO_3, COMBO_4, COMBO_5,
        COMBO_6, COMBO_7, COMBO_8, COMBO_9, COMBO_10,
        COMBO_11, COMBO_12, COMBO_13, COMBO_14, COMBO_15,
        COMBO_16, COMBO_17, COMBO_18, COMBO_19, COMBO_20,
        LEVEL_UP, LEVEL_99, SECTION_CLEAR, MODE_CLEAR, COOL, REGRET, GARBAGE_RISE, ROLL_START,
        READY, GO,
        NEXT_I, NEXT_J, NEXT_L, NEXT_O, NEXT_S, NEXT_T, NEXT_Z;

        private static final SoundCue[] COMBO_CUES = {
                COMBO_1, COMBO_2, COMBO_3, COMBO_4, COMBO_5,
                COMBO_6, COMBO_7, COMBO_8, COMBO_9, COMBO_10,
                COMBO_11, COMBO_12, COMBO_13, COMBO_14, COMBO_15,
                COMBO_16, COMBO_17, COMBO_18, COMBO_19, COMBO_20
        };

        public static SoundCue forCombo(int comboCount) {
            if (comboCount <= 0) return null;
            return COMBO_CUES[Math.min(comboCount, COMBO_CUES.length) - 1];
        }

        public static SoundCue forLineClear(int lines) {
            if (lines == 4)
                return LINE_CLEAR_QUAD;
            return LINE_CLEAR;
        }

        public static SoundCue forNextPiece(TetrominoType type) {
            if (type == null) return null;
            return switch (type) {
                case I -> NEXT_I;
                case J -> NEXT_J;
                case L -> NEXT_L;
                case O -> NEXT_O;
                case S -> NEXT_S;
                case T -> NEXT_T;
                case Z -> NEXT_Z;
            };
        }
    }

    @FunctionalInterface
    public interface PieceLockListener {
        void onPieceLocked(int pieceIndex,
                           long nowNs,
                           TetrominoType type,
                           int x,
                           int y,
                           int rotation,
                           int[][] localBlocks,
                           int linesCleared);
    }

    private PieceLockListener pieceLockListener;
    private int lockedPieceCount = 0;

    public void setPieceLockListener(PieceLockListener pieceLockListener) {
        this.pieceLockListener = pieceLockListener;
    }

    public interface AudioListener {
        void onSoundCue(SoundCue cue);
        default void onCombo(int comboCount) {}
    }

    private static final int SPAWN_X = 3;
    private static final int MAX_PUSH_UP_ROWS = 2;
    private static final int VISIBLE_TOP_ROW = Board.ROWS - 20; // Row 4 (rows 0..3 are hidden buffer)
    private static final long PERFECT_CLEAR_DURATION_NS = 750_000_000L;
    private static final long COUNTDOWN_STEP_NS = 1_000_000_000L;
    private static final long SOFT_DROP_SE_COOLDOWN_NS = 60_000_000L;

    private final Board board = new Board();
    private final TetrominoQueue queue;
    private final HoldSlot holdSlot = new HoldSlot();
    private final GameTimer timer = new GameTimer();
    private final SRSSpinDetector spinDetector = new SRSSpinDetector();

    private final GameMode mode;
    private final ModeRuleset ruleset;

    private AudioListener audioListener;

    private ActivePiece current;
    private TetrominoType pendingSpawnType = null;
    private TetrominoQueue.DropType pendingDropType = TetrominoQueue.DropType.NONE;
    private int pendingDropRows = 0;
    private int totalLines = 0;
    private int comboCount = 0;
    private boolean backToBackActive = false;

    private RotationDirection heldIRS = RotationDirection.NONE;
    private boolean holdHeld = false;

    private int[][] lastLockedBlocks;
    private int lastLockedX;
    private int lastLockedY;

    private GamePhase phase = GamePhase.COUNTDOWN;
    private GamePhase phaseBeforePause = GamePhase.COUNTDOWN;
    private int countdown = 1;
    private long lastTick = -1L;
    private long lastInputTick = -1L;
    private long lastSoftDropCueTime = -1L;

    private boolean waitingToSpawn = false;
    private boolean waitingForClearAnim = false;
    private long clearEventSeq = 0L;
    private LineClearSnapshot lastClearSnapshot = null;
    private long clearAnimStart = -1L;
    private long clearAnimNs = 0L;
    private long perfectClearDisplayTime = -1L;

    public GameSession(GameMode mode, ModeRuleset ruleset) {
        this(mode, ruleset, new TetrominoQueue());
    }

    public GameSession(GameMode mode, ModeRuleset ruleset, long rngSeed) {
        this(mode, ruleset, new TetrominoQueue(new Random(rngSeed)));
    }

    private GameSession(GameMode mode, ModeRuleset ruleset, TetrominoQueue queue) {
        this.mode = mode;
        this.ruleset = ruleset;
        this.queue = Objects.requireNonNull(queue, "queue");
    }

    public void setAudioListener(AudioListener audioListener) {
        this.audioListener = audioListener;
    }

    public void emitSoundCue(SoundCue cue) {
        if (audioListener != null && cue != null) {
            audioListener.onSoundCue(cue);
        }
    }

    public void emitComboCue(int comboCount) {
        if (audioListener != null && comboCount > 0) {
            audioListener.onCombo(comboCount);
        }
    }

    private void emitCue(SoundCue cue) {
        emitSoundCue(cue);
    }

    /* ========================== LIFECYCLE ========================== */
    public void respawnTutorialPiece() {
        waitingToSpawn = false;
        waitingForClearAnim = false;
        spawnBlock(lastTick, true);
    }
    public void start(long now) {
        phase = GamePhase.COUNTDOWN;
        phaseBeforePause = GamePhase.COUNTDOWN;
        lastClearSnapshot = null;
        lastTick = now;
        lastInputTick = now;
        lastSoftDropCueTime = -1L;
        lockedPieceCount = 0;
        comboCount = 0;
        backToBackActive = false;
        waitingToSpawn = false;
        waitingForClearAnim = false;
        countdown = 1;
        emitCue(SoundCue.READY);
    }

    private void updateCountdown(long now) {
        if (now - lastTick < COUNTDOWN_STEP_NS) return;

        lastTick += COUNTDOWN_STEP_NS;
        countdown--;

        if (countdown == 0) {
            emitCue(SoundCue.GO);
        } else if (countdown < 0) {
            phase = GamePhase.PLAYING;
            timer.reset();
            timer.start(now);
            waitingToSpawn = true;
            ruleset.getARE().trigger(false, now);
        }
    }

    public void pause() {
        pause(currentNow());
    }

    public void resume(long now) {
        if (phase != GamePhase.PAUSED) {
            return;
        }
        phase = phaseBeforePause;
        lastTick = now;
        lastInputTick = now;
        if (phase.isPlayable()) {
            timer.resume(now);
        }
    }

    public void pause(long now) {
        if (phase == GamePhase.COUNTDOWN || phase.isPlayable()) {
            phaseBeforePause = phase;
            phase = GamePhase.PAUSED;
            timer.pause(now);
        }
    }

    /**
     * 1000Hz (1ms) handling tick: updates DAS, ARR, DCD, and SDF at 1ms resolution.
     * Discrete actions from InputBuffer are drained by the outer shell before calling this.
     */
    public void stepInput(long nowNs, int horizontalDir, boolean softDropHeld) {
        if (!phase.isPlayable()) {
            return;
        }
        lastInputTick = nowNs;
        ruleset.getHandling().update(nowNs, horizontalDir, softDropHeld && canControlPiece(), this);
    }

    /**
     * 60Hz (16.67ms) simulation tick: advances countdown, clear wipe, board fade,
     * ruleset timers, roll phase transitions, line-clear animation, ARE spawn delay,
     * gravity, and lock delay.
     */
    public void stepSimulation(long nowNs) {
        if (phase == GamePhase.COUNTDOWN) {
            updateCountdown(nowNs);
            return;
        }
        if (phase == GamePhase.CLEARED) {
            lastTick = nowNs;
            board.updateFade(nowNs);
            return;
        }

        if (phase.isTerminal()) {
            board.updateFade(nowNs);
            return;
        }

        if (!phase.isPlayable()) {
            return;
        }

        lastTick = nowNs;

        FadeMap rulesetFadeMap = ruleset.getFadeMap();
        if (rulesetFadeMap != null) {
            board.setFadeMap(rulesetFadeMap);
        }

        board.updateFade(nowNs);
        ruleset.update(nowNs, this);

        if (ruleset.isRollActive() && phase == GamePhase.PLAYING) {
            phase = GamePhase.ROLL;
        }

        if (board.isFading()) {
            return;
        }

        if (waitingForClearAnim) {
            handleClearAnim(nowNs);
            return;
        }

        handleSpawnDelay(nowNs);

        if (!waitingToSpawn && current != null) {
            ruleset.getGravity().update(nowNs, this);
            ruleset.getLockDelay().update(nowNs, this);
        }
    }

    /** Single-rate fallback when driven outside the dual-rate loop. */
    public void update(long now) {
        update(now, 0, false);
    }

    public void update(long now, int horizontalDir, boolean softDropHeld) {
        stepInput(now, horizontalDir, softDropHeld);
        stepSimulation(now);
    }

    public void clearGame() {
        if (phase.isTerminal()) return;
        long now = currentNow();
        phase = GamePhase.CLEARED;
        current = null;
        waitingToSpawn = false;
        waitingForClearAnim = false;
        timer.pause(now);
        triggerEndBoardWipe(now);
    }

    private void triggerEndBoardWipe(long now) {
        int topRow = findHighestVisibleOccupiedRow();
        if (topRow < 0) return;

        FadeMap fm = board.getFadeMap();
        if (fm == null) {
            fm = new FadeMap();
            board.setFadeMap(fm);
        }
        // topRow - 1 adds one 235ms settle beat for the final row's shards
        // Full 20-row visible board: 21 * 235ms = 4.935s (max <= 5.0s)
        fm.triggerBoardFade(Board.ROWS, topRow - 1, FadeMap.END_WIPE_INTERVAL_NS, RollPhase.NORMAL, now);
    }

    private int findHighestVisibleOccupiedRow() {
        TetrominoType[][] grid = board.getRawGrid();
        for (int y = VISIBLE_TOP_ROW; y < Board.ROWS; y++) {
            for (int x = 0; x < Board.COLS; x++) {
                if (grid[y][x] != null || board.isGarbageCell(y, x)) {
                    return y;
                }
            }
        }
        return -1;
    }

    private int findHighestOccupiedRow() {
        TetrominoType[][] grid = board.getRawGrid();
        for (int y = 0; y < Board.ROWS; y++) {
            for (int x = 0; x < Board.COLS; x++) {
                if (grid[y][x] != null || board.isGarbageCell(y, x)) {
                    return y;
                }
            }
        }
        return -1;
    }

    public boolean isClearWipeAnimating() {
        return phase.isTerminal() && board.isFading();
    }

    public void topOut() {
        if (ruleset.isRollActive()) {
            clearGame();
        } else {
            gameOver();
        }
    }

    public void gameOver() {
        if (phase.isTerminal()) return;
        long now = currentNow();
        phase = GamePhase.GAME_OVER;
        current = null;
        waitingToSpawn = false;
        waitingForClearAnim = false;
        timer.pause(now);
        triggerEndBoardWipe(now);
    }

    public boolean canControlPiece() {
        return phase.isPlayable()
                && !waitingToSpawn
                && !waitingForClearAnim
                && !board.isFading()
                && current != null;
    }

    /* ========================== INITIAL SYSTEM STATE ========================== */

    public void setHeldIRS(RotationDirection dir) {
        this.heldIRS = (dir != null) ? dir : RotationDirection.NONE;
    }

    public void clearIRS() {
        this.heldIRS = RotationDirection.NONE;
    }
    public void setHoldHeld(boolean holdHeld) {
        this.holdHeld = holdHeld;
    }

    public boolean isHoldHeld() {
        return holdHeld;
    }

    /* ========================== SPAWN & HOLD ========================== */

    private int getSpawnYOffset(TetrominoType type) {
        return (type == TetrominoType.I) ? 4 : 5;
    }

    private int resolveSpawnYWithPushUp(int[][] blocks, int spawnX, int baseSpawnY) {
        for (int offset = 0; offset <= MAX_PUSH_UP_ROWS; offset++) {
            int candidateY = baseSpawnY - offset;
            if (isWithinTopBound(blocks, candidateY) && board.canPlace(blocks, spawnX, candidateY)) {
                return candidateY;
            }
        }
        return Integer.MIN_VALUE;
    }

    private boolean isWithinTopBound(int[][] blocks, int targetY) {
        for (int[] p : blocks) {
            if (targetY + p[1] < 0) {
                return false;
            }
        }
        return true;
    }

    private void spawnBlock(long now, boolean isTurnStart) {
        TetrominoType type = (pendingSpawnType != null) ? pendingSpawnType : queue.next();
        pendingSpawnType = null;

        if (isTurnStart) {
            holdSlot.resetTurn();

            // IHS (Initial Hold System -> prehold.wav)
            if (ruleset.supportsIHS() && holdSlot.canHold() && holdHeld) {
                emitCue(SoundCue.IHS);
                if (holdSlot.isEmpty()) {
                    holdSlot.swap(type);
                    type = queue.next();
                } else {
                    type = holdSlot.swap(type);
                }
            }
        }

        int baseSpawnY = getSpawnYOffset(type);
        current = new ActivePiece(type, SPAWN_X, baseSpawnY);

        int resolvedSpawnY = resolveSpawnYWithPushUp(current.getBlocks(), current.getX(), baseSpawnY);
        if (resolvedSpawnY == Integer.MIN_VALUE) {
            topOut();
            return;
        }
        while (current.getY() > resolvedSpawnY) {
            current.pushUp();
        }

        // Optional TGM next-piece cue for the newly revealed NEXT[0]
        emitCue(SoundCue.forNextPiece(queue.peek()));

        // IRS (Initial Rotation System) — applied at turn start before 20G drop
        if (isTurnStart && ruleset.supportsIRS() && heldIRS != RotationDirection.NONE) {
            if (ruleset.getRotationSystem().tryRotate(current, heldIRS, board)) {
                notifyMoveOrRotate(now);
                current.onRotated();
                emitCue(SoundCue.IRS);
            }
        }

        applyInstantGravityIf20G();

        // Charged DAS carry-over into newly spawned piece
        MovementProcessor movement = ruleset.getHandling();
        if (movement.isDasCharged(now)) {
            int dasDir = movement.getDirection();
            if (movement.getConfig().isInstantArr()) {
                while (canMove(current.getX() + dasDir, current.getY())) {
                    move(dasDir, now);
                }
            } else {
                move(dasDir, now);
            }
        }

        current.markSpawnMovementComplete();
    }

    public void hold() {
        hold(currentNow());
    }

    public void hold(long now) {
        if (!canControlPiece() || !holdSlot.canHold()) {
            return;
        }

        emitCue(SoundCue.HOLD);
        TetrominoType currentType = current.getType();
        if (holdSlot.isEmpty()) {
            holdSlot.swap(currentType);
            spawnBlock(now, false);
        } else {
            TetrominoType swapped = holdSlot.swap(currentType);
            if (ruleset instanceof TutorialRuleset tutorial) {
                tutorial.notifyPieceHeld();
            }
            int baseSpawnY = getSpawnYOffset(swapped);
            current = new ActivePiece(swapped, SPAWN_X, baseSpawnY);

            int resolvedSpawnY = resolveSpawnYWithPushUp(current.getBlocks(), current.getX(), baseSpawnY);
            if (resolvedSpawnY == Integer.MIN_VALUE) {
                topOut();
                return;
            }
            while (current.getY() > resolvedSpawnY) {
                current.pushUp();
            }

            applyInstantGravityIf20G();
            current.markSpawnMovementComplete();
        }
    }

    /* ========================== MOVEMENT & ROTATION ========================== */

    public void move(int dir) {
        move(dir, currentNow());
    }

    public void move(int dir, long now) {
        if (waitingToSpawn || waitingForClearAnim || board.isFading() || current == null) return;
        if (canMove(current.getX() + dir, current.getY())) {
            current.moveHorizontal(dir);
            applyInstantGravityIf20G();
            notifyMoveOrRotate(now);
            emitCue(SoundCue.MOVE);
        }
    }

    public void softDrop(long now) {
        if (waitingToSpawn || board.isFading() || current == null) return;
        if (canMove(current.getX(), current.getY() + 1)) {
            current.moveDown(true);
            pendingDropRows++;
            pendingDropType = TetrominoQueue.DropType.SOFT;
            notifyMoveOrRotate(now);

            if (lastSoftDropCueTime < 0L || now - lastSoftDropCueTime >= SOFT_DROP_SE_COOLDOWN_NS) {
                lastSoftDropCueTime = now;
                emitCue(SoundCue.SOFT_DROP);
            }
        }
    }

    public void hardDrop(long now) {
        if (waitingToSpawn || board.isFading() || current == null) return;
        int rows = 0;
        while (canMove(current.getX(), current.getY() + 1)) {
            current.moveDown(true);
            rows++;
        }
        if (rows > 0) {
            pendingDropRows += rows;
        }
        pendingDropType = TetrominoQueue.DropType.HARD;
        notifyMoveOrRotate(now);
        emitCue(SoundCue.HARD_DROP);
        lockBlock(now, ruleset.getFadeMap());
    }

    public void rotate(RotationDirection dir, long now) {
        rotate(dir, now, true);
    }

    private void rotate(RotationDirection dir, long now, boolean playSound) {
        if (waitingToSpawn || waitingForClearAnim || board.isFading() || current == null) return;

        if (ruleset.getRotationSystem().tryRotate(current, dir, board)) {
            applyInstantGravityIf20G();
            notifyMoveOrRotate(now);
            current.onRotated();
            if (ruleset instanceof TutorialRuleset tutorial) {
                tutorial.notifyPieceRotated();
            }
            if (playSound) {
                emitCue(SoundCue.ROTATE);
            }
        }
    }

    public void notifyMoveOrRotate(long now) {
        ruleset.getLockDelay().onMoveOrRotate(now);
    }

    /* ========================== LOCKING & DELAYS ========================== */

    public void lockBlock(long now) {
        lockBlock(now, board.getFadeMap());
    }

    public void lockBlock(long now, FadeMap fadeMap) {
        if (current == null) return;

        SpinType spin = spinDetector.detect(current, board);
        lastLockedBlocks = current.getBlocks();
        lastLockedX = current.getX();
        lastLockedY = current.getY();

        board.lockBlocks(
                lastLockedBlocks,
                lastLockedX,
                lastLockedY,
                current.getType(),
                ruleset.isDecolorActive()
        );

        long clearAnimDuration = ruleset.getARE().getClearAnimNs();
        LineClearSnapshot clearSnap = board.captureLineClearSnapshot(
                clearEventSeq + 1L,
                now,
                clearAnimDuration,
                ruleset.isDecolorActive()
        );
        if (clearSnap != null) {
            clearEventSeq++;
            lastClearSnapshot = clearSnap;
        }

        int cleared = board.clearFullLines();
        int pieceIdx = lockedPieceCount++;

        if (pieceLockListener != null) {
            pieceLockListener.onPieceLocked(
                    pieceIdx,
                    now,
                    current.getType(),
                    lastLockedX,
                    lastLockedY,
                    current.getRotation(),
                    lastLockedBlocks,
                    cleared
            );
        }
        boolean perfectClear = ruleset.supportsPerfectClear() && cleared > 0 && board.isEmpty();

        emitCue(SoundCue.LOCK);

        if (spin != null && spin != SpinType.NONE) {
            emitCue(SoundCue.SPIN);
        }

        if (cleared > 0) {
            emitCue(SoundCue.forLineClear(cleared));

            boolean difficultClear = (cleared == 4) || (spin != null && spin.isSpin());
            if (difficultClear) {
                if (backToBackActive) {
                    emitCue(SoundCue.BACK_TO_BACK);
                }
                backToBackActive = true;
            } else {
                backToBackActive = false;
            }

            comboCount++;
            if (comboCount > 1) {
                int comboStep = comboCount - 1;
                emitCue(SoundCue.forCombo(comboStep));
                emitComboCue(comboStep);
            }
        } else {
            comboCount = 0;
        }

        if (ruleset instanceof TutorialRuleset tutorial) {
            tutorial.notifyDropType(pendingDropType);
        }

        ruleset.onPiecePlaced(this);
        if (perfectClear) {
            triggerPerfectClear(now);
            emitCue(SoundCue.PERFECT_CLEAR);
        }

        totalLines += cleared;
        ruleset.setPerfectClearFlag(perfectClear);
        ruleset.onLinesCleared(cleared, spin, pendingDropRows, pendingDropType, this);

        pendingDropRows = 0;
        pendingDropType = TetrominoQueue.DropType.NONE;
        current = null;

        if (phase.isTerminal()) {
            return;
        }

        if (cleared > 0) {
            triggerLineClearAnim(ruleset.getARE().getClearAnimNs(), now);
        } else {
            waitingToSpawn = true;
            ruleset.getARE().trigger(false, now);
        }
    }
    public void triggerPerfectClear(long now) {
        perfectClearDisplayTime = now;
    }

    public void triggerLineClearAnim(long ns, long now) {
        waitingForClearAnim = true;
        clearAnimStart = now;
        clearAnimNs = ns;
    }

    private void handleClearAnim(long now) {
        if (!waitingForClearAnim) return;
        if (now - clearAnimStart >= clearAnimNs) {
            waitingForClearAnim = false;
            waitingToSpawn = true;
            ruleset.getARE().trigger(true, now);
        }
    }

    private void handleSpawnDelay(long now) {
        if (!waitingToSpawn || board.isFading()) return;
        ARETimer are = ruleset.getARE();
        if (are.isDone(now)) {
            waitingToSpawn = false;
            are.reset();
            spawnBlock(now, true);
            ruleset.onPieceSpawned(this);
        }
    }

    private long currentNow() {
        long latest = Math.max(lastInputTick, lastTick);
        return (latest > 0L) ? latest : System.nanoTime();
    }

    /* ========================== BOARD & PIECE QUERIES ========================== */

    public boolean canMove(int newX, int newY) {
        return current != null && board.canPlace(current.getBlocks(), newX, newY);
    }

    public boolean canMoveHorizontal(int dir) {
        return current != null && canMove(current.getX() + dir, current.getY());
    }

    public boolean tryFall() {
        if (current != null && canMove(current.getX(), current.getY() + 1)) {
            current.moveDown(false);
            return true;
        }
        return false;
    }

    /**
     * Instantly drops the active piece to the lowest unobstructed row directly
     * beneath its current (x, y) position when in 20G, preserving overhangs and SRS kicks.
     */
    public void applyInstantGravityIf20G() {
        if (current == null || !ruleset.getGravity().is20G()) {
            return;
        }
        while (canMove(current.getX(), current.getY() + 1)) {
            current.moveDown(false);
        }
    }

    public boolean isOnGround() {
        return current != null && !canMove(current.getX(), current.getY() + 1);
    }

    public int getGhostY() {
        if (current == null) return 0;
        if (ruleset.getGravity().is20G()) {
            return current.getY();
        }
        int y = current.getY();
        while (canMove(current.getX(), y + 1)) {
            y++;
        }
        return y;
    }

    public boolean pushBoardUp() {
        if (!board.pushUp()) {
            topOut();
            return false;
        }

        if (current != null && !board.canPlace(current.getBlocks(), current.getX(), current.getY())) {
            int minAllowedY = getSpawnYOffset(current.getType()) - MAX_PUSH_UP_ROWS;
            int pushedY = current.getY() - 1;

            if (pushedY < minAllowedY
                    || !isWithinTopBound(current.getBlocks(), pushedY)
                    || !board.canPlace(current.getBlocks(), current.getX(), pushedY)) {
                topOut();
                return false;
            }
            current.pushUp();
        }

        emitCue(SoundCue.GARBAGE_RISE);
        return true;
    }

    public boolean isPerfectClearVisible(long now) {
        if (perfectClearDisplayTime == -1L) return false;
        if (now - perfectClearDisplayTime < PERFECT_CLEAR_DURATION_NS) return true;
        perfectClearDisplayTime = -1L;
        return false;
    }

    public long getCurrentTimeNs() {
        return currentNow();
    }

    public GameResult getResult() {
        long elapsed = timer.getElapsedMs();
        if (ruleset == null) {
            return new GameResult("", 0L, elapsed);
        }
        GameResult base = ruleset.getResult();
        if (base == null) {
            return new GameResult("", 0L, elapsed);
        }
        long finalElapsed = (base.elapsedMs() > 0L) ? base.elapsedMs() : elapsed;
        return new GameResult(base.displayText(), base.rawValue(), finalElapsed);
    }

    /* ========================== GETTERS ========================== */
    public Board getBoard()                { return board; }
    public ActivePiece getCurrentPiece()   { return current; }
    public TetrominoQueue getQueue()       { return queue; }
    public TetrominoType getHoldPiece()    { return holdSlot.getHeldType(); }
    public int getTotalLines()             { return totalLines; }
    public GameMode getMode()              { return mode; }
    public ModeRuleset getRuleset()        { return ruleset; }
    public GameTimer getTimer()            { return timer; }
    public GamePhase getPhase()            { return phase; }
    public HoldSlot getHoldSlot() {

        return holdSlot;
    }
    public int getCountdown()              { return countdown; }
    public boolean isSpawning()            { return waitingToSpawn; }
    public boolean isWaitingForClearAnim() { return waitingForClearAnim; }
    public boolean isPaused()              { return phase == GamePhase.PAUSED; }
    public boolean isCleared()             { return phase == GamePhase.CLEARED; }
    public int[][] getLastLockedBlocks()   { return lastLockedBlocks; }
    public int getLastLockedX()            { return lastLockedX; }
    public int getLastLockedY()            { return lastLockedY; }
    public LineClearSnapshot getLastClearSnapshot() {
        return lastClearSnapshot;
    }
}