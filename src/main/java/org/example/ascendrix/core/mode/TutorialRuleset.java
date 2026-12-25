package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mechanics.LockDelay;
import org.example.ascendrix.core.mechanics.LockDelayTimer;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.RotationSystem;
import org.example.ascendrix.core.mechanics.rotation.SRS;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.piece.ActivePiece;
import org.example.ascendrix.core.piece.TetrominoQueue;
import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;

import java.util.ArrayList;
import java.util.List;

public class TutorialRuleset extends BaseModeRuleset {

    public enum Step {
        MOVE_AND_HARD_DROP(
                "1. MOVE & HARD DROP",
                "Move the O-piece over the glowing gap, then slam it down with {HARD_DROP}.",
                "{RIGHT}: Move over gap | {HARD_DROP}: Instant lock",
                2,
                new String[]{
                        "######..##",
                        "######..##"
                },
                "OO",
                null
        ),
        SOFT_DROP(
                "2. MOVE & SOFT DROP",
                "Slide left over the glowing gap, then hold {SOFT_DROP} to guide it down.",
                "{LEFT}: Move over gap | {SOFT_DROP}: Fast drop",
                2,
                new String[]{
                        "##..######",
                        "##..######"
                },
                "OO",
                null
        ),
        ROTATE_AND_CLEAR(
                "3. ROTATE TO CLEAR",
                "Press {ROTATE_CW} to stand the I-piece upright and clear all 4 lines.",
                "{ROTATE_CW}: Rotate vertical | {HARD_DROP}: Drop into well",
                4,
                new String[]{
                        "#####.####",
                        "#####.####",
                        "#####.####",
                        "#####.####"
                },
                "II",
                null
        ),
        HOLD_AND_TETRIS(
                "4. HOLD & TETRIS",
                "Swap the S-piece with {HOLD} for the saved I-piece, then clear the right well.",
                "{HOLD}: Grab I-piece | {ROTATE_CW}: Turn vertical | {RIGHT}: To right well",
                4,
                new String[]{
                        "#########.",
                        "#########.",
                        "#########.",
                        "#########."
                },
                "S",
                "I"
        ),
        T_SPIN_DOUBLE(
                "5. T-SPIN DOUBLE",
                "Hold {SOFT_DROP} to the overhang, rotate upright, soft-drop into the notch, then tuck.",
                "{SOFT_DROP}: Drop to overhang | {ROTATE_CW}: Stand upright | {SOFT_DROP}: Drop into notch | {ROTATE_CW}: Tuck & clear 2",
                1,
                new String[]{
                        "####.#####",
                        "###...####",
                        "####..####"
                },
                "T",
                null
        ),
        GRADUATION(
                "6. FREE PRACTICE",
                "Put everything together and clear 3 lines on an open board.",
                "{LEFT}, {RIGHT}: Move | {ROTATE_CW}, {ROTATE_CCW}: Rotate | {HOLD}: Swap | {HARD_DROP}: Drop",
                3,
                new String[]{},
                "",
                null
        );

        public final String title;
        public final String instruction;
        public final String controlHint;
        public final int targetCount;
        public final String[] stagedRowsBottomUp;
        public final String forcedQueue;
        public final String initialHoldPiece;

        Step(String title,
             String instruction,
             String controlHint,
             int targetCount,
             String[] stagedRowsBottomUp,
             String forcedQueue,
             String initialHoldPiece) {
            this.title = title;
            this.instruction = instruction;
            this.controlHint = controlHint;
            this.targetCount = targetCount;
            this.stagedRowsBottomUp = stagedRowsBottomUp;
            this.forcedQueue = forcedQueue;
            this.initialHoldPiece = initialHoldPiece;
        }
    }

    public record HighlightCell(int rowFromBottom, int col) {}

    private static final long TUTORIAL_GRAVITY_NS    = 1_000_000_000L; // 1.0s per row (1/60G)
    private static final long TUTORIAL_LOCK_DELAY_NS = 750_000_000L;   // 750ms forgiving lock delay
    private static final int  TUTORIAL_LOCK_RESETS   = 15;
    private static final long FEEDBACK_DURATION_NS   = 2_500_000_000L;
    private static final int  DANGER_ROW_THRESHOLD   = 6;

    private static final List<Step> STEPS = List.of(Step.values());

    private static final List<HighlightCell> HARD_DROP_HIGHLIGHT = List.of(
            new HighlightCell(0, 6),
            new HighlightCell(0, 7),
            new HighlightCell(1, 6),
            new HighlightCell(1, 7)
    );
    private static final List<HighlightCell> SOFT_DROP_HIGHLIGHT = List.of(
            new HighlightCell(0, 2),
            new HighlightCell(0, 3),
            new HighlightCell(1, 2),
            new HighlightCell(1, 3)
    );
    private static final List<HighlightCell> ROTATE_WELL_HIGHLIGHT = List.of(
            new HighlightCell(0, 5),
            new HighlightCell(1, 5),
            new HighlightCell(2, 5),
            new HighlightCell(3, 5)
    );
    private static final List<HighlightCell> HOLD_WELL_HIGHLIGHT = List.of(
            new HighlightCell(0, 9),
            new HighlightCell(1, 9),
            new HighlightCell(2, 9),
            new HighlightCell(3, 9)
    );
    private static final List<HighlightCell> TSPIN_HIGHLIGHT = List.of(
            new HighlightCell(0, 4),
            new HighlightCell(1, 3),
            new HighlightCell(1, 4),
            new HighlightCell(1, 5)
    );

    private int stepIndex = 0;
    private int stepProgress = 0;
    private boolean usedHoldThisStep = false;
    private boolean initialSetupApplied = false;
    private boolean pendingBoardReset = false;
    private boolean pendingMissCheck = false;
    private boolean lineClearHandled = false;
    private boolean usedSoftDropThisPiece = false;
    private boolean completed = false;

    private TetrominoQueue.DropType lastDropType = TetrominoQueue.DropType.NONE;
    private List<HighlightCell> highlightCells = List.of();
    private String highlightLabel = "";
    private String feedbackMessage = "";
    private long feedbackExpireNs = 0L;
    private long lastNowNs = 0L;

    private TutorialRuleset(MovementProcessor handling,
                            GravityModel gravity,
                            LockDelay lockDelay,
                            ARETimer are,
                            RotationSystem rotationSystem) {
        super(GameMode.TUTORIAL, handling, gravity, lockDelay, are, rotationSystem);
    }

    public static TutorialRuleset create() {
        return create(null);
    }

    public static TutorialRuleset create(HandlingConfig playerHandling) {
        HandlingConfig config = (playerHandling != null)
                ? playerHandling.copy()
                : new HandlingConfig();
        return new TutorialRuleset(
                new MovementProcessor(config),
                GravityModel.fromFallNs(TUTORIAL_GRAVITY_NS),
                new LockDelayTimer(TUTORIAL_LOCK_DELAY_NS, TUTORIAL_LOCK_RESETS),
                new ARETimer(0L, 0L, 0L),
                new SRS()
        );
    }

    /* ========================== LIFECYCLE HOOKS ========================== */

    @Override
    public void update(long now, GameSession session) {
        lastNowNs = now;

        if (feedbackExpireNs > 0L && now >= feedbackExpireNs) {
            feedbackMessage = "";
            feedbackExpireNs = 0L;
        }

        if (!completed && !pendingBoardReset && pendingMissCheck) {
            pendingMissCheck = false;
            if (!lineClearHandled) {
                handleMissedPiece();
            }
        }

        if (!initialSetupApplied && session != null && session.getCurrentPiece() != null) {
            applyCurrentStepSetup(session);
        } else if (pendingBoardReset && session != null) {
            pendingBoardReset = false;
            applyCurrentStepSetup(session);
        }

        refreshHighlights(session);

        hudState.updateStats(stepIndex + 1, STEPS.size(), "", 0L);
        hudState.setLinesCleared(stepProgress);
    }

    private void refreshHighlights(GameSession session) {
        if (completed || pendingBoardReset || session == null || session.getBoard() == null) {
            highlightCells = List.of();
            highlightLabel = "";
            return;
        }

        Board board = session.getBoard();
        ActivePiece piece = session.getCurrentPiece();
        List<HighlightCell> desired;
        String label;

        switch (getCurrentStep()) {
            case MOVE_AND_HARD_DROP -> {
                desired = HARD_DROP_HIGHLIGHT;
                label = computeHorizontalPrompt(piece, 6, 7, "PRESS {HARD_DROP}");
            }
            case SOFT_DROP -> {
                desired = SOFT_DROP_HIGHLIGHT;
                label = computeHorizontalPrompt(piece, 2, 3, "HOLD {SOFT_DROP}");
            }
            case ROTATE_AND_CLEAR -> {
                desired = ROTATE_WELL_HIGHLIGHT;
                label = computeWellPrompt(piece, 5, "{HARD_DROP}!");
            }
            case HOLD_AND_TETRIS -> {
                desired = HOLD_WELL_HIGHLIGHT;
                label = usedHoldThisStep
                        ? computeWellPrompt(piece, 9, "{HARD_DROP}!")
                        : "PRESS {HOLD}";
            }
            case T_SPIN_DOUBLE -> {
                desired = TSPIN_HIGHLIGHT;
                label = computeTSpinPrompt(piece);
            }
            default -> {
                desired = List.of();
                label = "";
            }
        }

        if (desired.isEmpty()) {
            highlightCells = List.of();
            highlightLabel = "";
            return;
        }

        List<HighlightCell> visible = new ArrayList<>(desired.size());
        for (HighlightCell cell : desired) {
            int boardRow = Board.ROWS - 1 - cell.rowFromBottom();
            if (boardRow >= 0 && boardRow < Board.ROWS
                    && cell.col() >= 0 && cell.col() < Board.COLS
                    && board.isCellEmpty(boardRow, cell.col())) {
                visible.add(cell);
            }
        }
        highlightCells = visible;
        highlightLabel = visible.isEmpty() ? "" : label;
    }

    private String computeHorizontalPrompt(ActivePiece piece,
                                           int targetMinCol,
                                           int targetMaxCol,
                                           String alignedPrompt) {
        if (piece == null) return alignedPrompt;
        int minCol = getMinCol(piece);
        int maxCol = getMaxCol(piece);
        if (minCol < targetMinCol) return "MOVE {RIGHT}";
        if (maxCol > targetMaxCol) return "MOVE {LEFT}";
        return alignedPrompt;
    }

    private String computeWellPrompt(ActivePiece piece, int targetCol, String readyPrompt) {
        if (piece == null) return "ROTATE {ROTATE_CW}";
        int minCol = getMinCol(piece);
        int maxCol = getMaxCol(piece);
        if (minCol != maxCol) return "ROTATE {ROTATE_CW}";
        if (minCol < targetCol) return "MOVE {RIGHT}";
        if (minCol > targetCol) return "MOVE {LEFT}";
        return readyPrompt;
    }

    private String computeTSpinPrompt(ActivePiece piece) {
        if (piece == null) return "HOLD {SOFT_DROP}";
        int rot = piece.getRotation();
        int x = piece.getX();
        int pivotRfb = Board.ROWS - 1 - (piece.getY() + 1); // Center pivot of the 3x3 T bounding box

        if (rot == 0) {
            if (x < 3) return "MOVE {RIGHT}";
            if (x > 3) return "MOVE {LEFT}";
            return (pivotRfb > 3) ? "HOLD {SOFT_DROP}" : "TAP {ROTATE_CW}";
        }
        if (rot == 1) {
            if (x < 3) return "MOVE {RIGHT}";
            if (x > 3) return "MOVE {LEFT}";
            return (pivotRfb > 1) ? "HOLD {SOFT_DROP}" : "TUCK: {ROTATE_CW}";
        }
        if (rot == 2) {
            if (x == 3 && pivotRfb <= 1) return "PRESS {HARD_DROP}";
            if (x < 3) return "MOVE {RIGHT}";
            if (x > 3) return "MOVE {LEFT}";
            return "TAP {ROTATE_CCW}";
        }
        // State 3: send back to state 0 cleanly
        return "TAP {ROTATE_CW}";
    }

    @Override
    public void onPieceSpawned(GameSession session) {
        // Only clear per-piece tracking once any prior lock has been resolved.
        if (!pendingMissCheck) {
            lineClearHandled = false;
            lastDropType = TetrominoQueue.DropType.NONE;
            usedSoftDropThisPiece = false;
        }
    }

    @Override
    public void onPiecePlaced(GameSession session) {
        if (completed || pendingBoardReset || session == null) return;

        if (getCurrentStep() == Step.GRADUATION) {
            if (isStackTooHigh(session.getBoard())) {
                setFeedback("STACK TOO HIGH - BOARD RESET, KEEP GOING!");
                pendingBoardReset = true;
            }
            return;
        }

        // Steps 1-5 are resolved in onLinesCleared; defer miss handling until update()
        // so board.clearFullLines() and call ordering can never suppress a valid clear.
        if (!lineClearHandled) {
            pendingMissCheck = true;
        }
    }

    @Override
    public void onLinesCleared(int lines,
                               SpinType spin,
                               int dropRows,
                               TetrominoQueue.DropType dropType,
                               GameSession session) {
        if (completed || pendingBoardReset || lines <= 0) return;

        lineClearHandled = true;
        pendingMissCheck = false;
        hudState.recordClear(spin, lines, lastNowNs);

        TetrominoQueue.DropType effectiveDrop =
                (dropType != null && dropType != TetrominoQueue.DropType.NONE)
                        ? dropType
                        : lastDropType;
        boolean wasSoft = (effectiveDrop == TetrominoQueue.DropType.SOFT) || usedSoftDropThisPiece;

        lastDropType = TetrominoQueue.DropType.NONE;
        usedSoftDropThisPiece = false;

        Step current = getCurrentStep();
        boolean wasTSpin = (spin == SpinType.T_SPIN || spin == SpinType.MINI_T_SPIN);

        switch (current) {
            case MOVE_AND_HARD_DROP -> {
                if (lines >= 2 && effectiveDrop == TetrominoQueue.DropType.HARD) {
                    stepProgress = current.targetCount;
                    setFeedback("HARD DROP CLEAR!");
                } else {
                    setFeedback("TRY AGAIN - USE {HARD_DROP} TO SLAM IT DOWN!");
                    pendingBoardReset = true;
                    return;
                }
            }
            case SOFT_DROP -> {
                if (lines >= 2 && wasSoft && effectiveDrop != TetrominoQueue.DropType.HARD) {
                    stepProgress = current.targetCount;
                    setFeedback("SOFT DROP CLEAR!");
                } else if (effectiveDrop == TetrominoQueue.DropType.HARD) {
                    setFeedback("USE {SOFT_DROP}, NOT {HARD_DROP}!");
                    pendingBoardReset = true;
                    return;
                } else {
                    setFeedback("HOLD {SOFT_DROP} TO GUIDE IT DOWN!");
                    pendingBoardReset = true;
                    return;
                }
            }
            case ROTATE_AND_CLEAR -> {
                if (lines >= 4) {
                    stepProgress = current.targetCount;
                    setFeedback("TETRIS! 4 LINES CLEARED");
                } else {
                    setFeedback("ROTATE {ROTATE_CW} INTO THE CENTER WELL");
                    pendingBoardReset = true;
                    return;
                }
            }
            case HOLD_AND_TETRIS -> {
                if (usedHoldThisStep && lines >= 4) {
                    stepProgress = current.targetCount;
                    setFeedback("TETRIS! 4 LINES CLEARED");
                } else {
                    setFeedback(usedHoldThisStep
                            ? "CLEAR ALL 4 LINES WITH THE I-PIECE"
                            : "PRESS {HOLD} FIRST TO GRAB THE I-PIECE");
                    pendingBoardReset = true;
                    return;
                }
            }
            case T_SPIN_DOUBLE -> {
                if (wasTSpin && lines >= 2) {
                    stepProgress = current.targetCount;
                    setFeedback("T-SPIN DOUBLE!");
                } else if (wasTSpin && lines == 1) {
                    setFeedback("T-SPIN SINGLE - AIM TO CLEAR BOTH LINES!");
                    pendingBoardReset = true;
                    return;
                } else {
                    setFeedback("HOLD {SOFT_DROP}, {ROTATE_CW}, {SOFT_DROP}, THEN {ROTATE_CW}");
                    pendingBoardReset = true;
                    return;
                }
            }
            case GRADUATION -> {
                stepProgress = Math.min(current.targetCount, stepProgress + lines);
                setFeedback("LINES CLEARED: " + stepProgress + "/" + current.targetCount);
            }
        }

        checkStepCompletion(session);
    }

    private void handleMissedPiece() {
        switch (getCurrentStep()) {
            case MOVE_AND_HARD_DROP -> setFeedback("ALIGN OVER THE GLOW, THEN PRESS {HARD_DROP}");
            case SOFT_DROP -> setFeedback("ALIGN OVER THE GLOW, THEN HOLD {SOFT_DROP}");
            case ROTATE_AND_CLEAR -> setFeedback("PRESS {ROTATE_CW} TO FIT VERTICALLY INTO THE WELL");
            case HOLD_AND_TETRIS -> setFeedback(usedHoldThisStep
                    ? "ROTATE {ROTATE_CW} & SLIDE TO THE RIGHT WALL"
                    : "PRESS {HOLD} FIRST TO GRAB THE I-PIECE");
            case T_SPIN_DOUBLE -> setFeedback("HOLD {SOFT_DROP}, {ROTATE_CW}, {SOFT_DROP}, THEN {ROTATE_CW}");
            default -> {
                return;
            }
        }
        pendingBoardReset = true;
    }

    /* ========================== INPUT & SESSION NOTIFIERS ========================== */

    public void notifyPieceRotated() {
        // Retained for compatibility with GameSession hooks.
    }

    public void notifyPieceHeld() {
        usedHoldThisStep = true;
        if (getCurrentStep() == Step.HOLD_AND_TETRIS) {
            setFeedback("I-PIECE READY - ROTATE {ROTATE_CW} & SLIDE {RIGHT}!");
        }
    }

    public void notifyDropType(TetrominoQueue.DropType dropType) {
        this.lastDropType = (dropType != null) ? dropType : TetrominoQueue.DropType.NONE;
        if (this.lastDropType == TetrominoQueue.DropType.SOFT) {
            this.usedSoftDropThisPiece = true;
        }
    }

    /* ========================== STEP PROGRESSION & STAGING ========================== */

    private void checkStepCompletion(GameSession session) {
        Step current = getCurrentStep();
        if (stepProgress < current.targetCount) {
            return;
        }

        stepIndex++;
        stepProgress = 0;
        usedHoldThisStep = false;
        pendingMissCheck = false;
        lineClearHandled = false;
        usedSoftDropThisPiece = false;
        lastDropType = TetrominoQueue.DropType.NONE;

        if (stepIndex >= STEPS.size()) {
            stepIndex = STEPS.size() - 1;
            completed = true;
            setFeedback("TUTORIAL COMPLETE!");
            if (session != null) {
                session.clearGame();
            }
            return;
        }

        setFeedback("STEP COMPLETE -> " + getCurrentStep().title);
        pendingBoardReset = true;
    }

    public void applyCurrentStepSetup(GameSession session) {
        if (session == null) return;

        initialSetupApplied = true;
        usedHoldThisStep = false;
        pendingMissCheck = false;
        lineClearHandled = false;
        usedSoftDropThisPiece = false;
        lastDropType = TetrominoQueue.DropType.NONE;

        Step step = getCurrentStep();
        Board board = session.getBoard();
        board.clear();

        // stagedRowsBottomUp[0] maps to the bottom-most row (Board.ROWS - 1)
        for (int r = 0; r < step.stagedRowsBottomUp.length; r++) {
            int boardRow = Board.ROWS - 1 - r;
            if (boardRow < 0) break;

            String pattern = step.stagedRowsBottomUp[r];
            int cols = Math.min(pattern.length(), Board.COLS);
            for (int c = 0; c < cols; c++) {
                if (pattern.charAt(c) == '#') {
                    board.setGarbageCell(boardRow, c);
                }
            }
        }

        TetrominoType holdType = null;
        if (step.initialHoldPiece != null && !step.initialHoldPiece.isBlank()) {
            holdType = TetrominoType.valueOf(step.initialHoldPiece.trim().toUpperCase());
        }

        session.getHoldSlot().setHeldType(holdType);
        session.getQueue().loadSequence(step.forcedQueue);
        session.respawnTutorialPiece();
    }

    /* ========================== BOARD & PIECE HELPERS ========================== */

    private boolean isStackTooHigh(Board board) {
        if (board == null) return false;
        for (int row = 0; row <= DANGER_ROW_THRESHOLD; row++) {
            for (int col = 0; col < Board.COLS; col++) {
                if (!board.isCellEmpty(row, col)) {
                    return true;
                }
            }
        }
        return false;
    }

    private int getMinCol(ActivePiece piece) {
        int min = Integer.MAX_VALUE;
        for (int[] b : piece.getBlocks()) {
            int col = piece.getX() + b[0];
            if (col < min) min = col;
        }
        return min;
    }

    private int getMaxCol(ActivePiece piece) {
        int max = Integer.MIN_VALUE;
        for (int[] b : piece.getBlocks()) {
            int col = piece.getX() + b[0];
            if (col > max) max = col;
        }
        return max;
    }

    private void setFeedback(String message) {
        this.feedbackMessage = message;
        long baseNow = (lastNowNs > 0L) ? lastNowNs : System.nanoTime();
        this.feedbackExpireNs = baseNow + FEEDBACK_DURATION_NS;
    }

    /* ========================== HUD & RESULT GETTERS ========================== */

    public Step getCurrentStep() {
        return STEPS.get(stepIndex);
    }

    public int getStepNumber() {
        return stepIndex + 1;
    }

    public int getTotalSteps() {
        return STEPS.size();
    }

    public int getStepProgress() {
        return stepProgress;
    }

    public boolean isCompleted() {
        return completed;
    }

    public String getFeedbackMessage() {
        return feedbackMessage;
    }

    public List<HighlightCell> getHighlightCells() {
        return highlightCells;
    }

    public String getHighlightLabel() {
        return highlightLabel;
    }

    public boolean isWaitingForHold() {
        return !completed && getCurrentStep() == Step.HOLD_AND_TETRIS && !usedHoldThisStep;
    }

    @Override
    public GameResult getResult() {
        return new GameResult(completed ? "COMPLETE" : "SKIPPED", stepIndex + 1L);
    }
}