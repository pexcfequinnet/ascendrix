package org.example.ascendrix.core.mechanics.rotation;

import java.util.Objects;
import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.piece.ActivePiece;
import org.example.ascendrix.core.piece.TetrominoType;

public class SRSSpinDetector implements PieceSpinHandler {

    public enum Rule {
        /** NullpoMino 4-direction immobile check. */
        IMMOBILE,
        /** NullpoMino immobile check + Mini/EZ credit on any wall-kicked rotation. */
        EZ_IMMOBILE,
        /** Guideline 3-corner T-Spin + immobile check for enabled non-T pieces. */
        SRS_3_CORNER,
        /** 3-corner T-Spin (with immobile 2-corner T fallback to Mini) + immobile non-T. */
        ALL_MINI_PLUS
    }

    private final Rule rule;
    private final boolean allSpins;
    private final boolean allowKick;

    /** Defaults to NullpoMino Immobile (All-Spins, no EZ kick inflation). */
    public SRSSpinDetector() {
        this(Rule.IMMOBILE, true, true);
    }

    public SRSSpinDetector(boolean allSpins, boolean enableEZ, boolean allowKick) {
        this(enableEZ ? Rule.EZ_IMMOBILE : Rule.IMMOBILE, allSpins, allowKick);
    }

    public SRSSpinDetector(Rule rule, boolean allSpins, boolean allowKick) {
        this.rule = Objects.requireNonNull(rule, "Rule cannot be null");
        this.allSpins = allSpins;
        this.allowKick = allowKick;
    }

    /* ========================== PRESET FACTORIES ========================== */

    /** NullpoMino Immobile (All-Spins, no EZ wall-kick inflation). */
    public static SRSSpinDetector immobileAll() {
        return new SRSSpinDetector(Rule.IMMOBILE, true, true);
    }

    /** NullpoMino EZ-Immobile (All-Spins + Mini/EZ on any wall-kicked rotation). */
    public static SRSSpinDetector ezImmobileAll() {
        return new SRSSpinDetector(Rule.EZ_IMMOBILE, true, true);
    }

    /** TETR.IO All-Mini+ (3-corner T with immobile fallback + immobile non-T). */
    public static SRSSpinDetector srsAllMiniPlus() {
        return new SRSSpinDetector(Rule.ALL_MINI_PLUS, true, true);
    }

    /** Guideline 3-corner T-Spins only (ignores non-T pieces). */
    public static SRSSpinDetector tSpinOnly() {
        return new SRSSpinDetector(Rule.SRS_3_CORNER, false, true);
    }

    /* ========================== DETECTION ========================== */

    @Override
    public SpinType detect(ActivePiece piece, Board board) {
        if (!isEligible(piece, board)) {
            return SpinType.NONE;
        }

        TetrominoType type = piece.getType();
        boolean kicked = piece.getLastKickIndex() > 0;
        if (!allowKick && kicked) {
            return SpinType.NONE;
        }

        return switch (rule) {
            case IMMOBILE -> detectImmobile(piece, board, type, false, kicked);
            case EZ_IMMOBILE -> detectImmobile(piece, board, type, true, kicked);
            case SRS_3_CORNER -> (type == TetrominoType.T)
                    ? detectTSpin(piece, board, false)
                    : detectImmobile(piece, board, type, false, kicked);
            case ALL_MINI_PLUS -> (type == TetrominoType.T)
                    ? detectTSpin(piece, board, true)
                    : detectImmobile(piece, board, type, false, kicked);
        };
    }

    private boolean isEligible(ActivePiece piece, Board board) {
        if (piece == null || board == null) {
            return false;
        }
        // Must have locked immediately after a rotation with no subsequent shift or drop
        if (!piece.isLastMoveWasRotation() || piece.isMovedAfterRotation()) {
            return false;
        }
        TetrominoType type = piece.getType();
        if (type == null || type == TetrominoType.O) {
            return false;
        }
        return allSpins || type == TetrominoType.T;
    }

    /* ========================== IMMOBILE RULE ========================== */

    private SpinType detectImmobile(ActivePiece piece,
                                    Board board,
                                    TetrominoType type,
                                    boolean ezEnabled,
                                    boolean kicked) {
        if (isImmobile(piece, board)) {
            return toSpin(type, false);
        }
        return (ezEnabled && kicked) ? toSpin(type, true) : SpinType.NONE;
    }

    private boolean isImmobile(ActivePiece piece, Board board) {
        int[][] blocks = piece.getBlocks();
        int x = piece.getX();
        int y = piece.getY();

        return !board.canPlace(blocks, x - 1, y)
                && !board.canPlace(blocks, x + 1, y)
                && !board.canPlace(blocks, x, y + 1)
                && !board.canPlace(blocks, x, y - 1);
    }

    /* ========================== T-SPIN (3-CORNER RULE) ========================== */

    private SpinType detectTSpin(ActivePiece piece, Board board, boolean immobileFallback) {
        // Center of T's 3x3 SRS bounding box is always local offset (1, 1)
        int cx = piece.getX() + 1;
        int cy = piece.getY() + 1;

        boolean tl = isCornerBlocked(board, cx - 1, cy - 1);
        boolean tr = isCornerBlocked(board, cx + 1, cy - 1);
        boolean bl = isCornerBlocked(board, cx - 1, cy + 1);
        boolean br = isCornerBlocked(board, cx + 1, cy + 1);

        int blockedCorners = count(tl, tr, bl, br);
        if (blockedCorners < 3) {
            return (immobileFallback && isImmobile(piece, board))
                    ? SpinType.MINI_T_SPIN
                    : SpinType.NONE;
        }

        // 5th kick test (index 4, e.g., TST / Fin) always upgrades to a full T-Spin
        if (piece.getLastKickIndex() == 4) {
            return SpinType.T_SPIN;
        }

        int frontCorners = switch (Math.floorMod(piece.getRotation(), 4)) {
            case 0 -> count(tl, tr); // Pointing Up
            case 1 -> count(tr, br); // Pointing Right
            case 2 -> count(bl, br); // Pointing Down
            case 3 -> count(tl, bl); // Pointing Left
            default -> 0;
        };

        return (frontCorners == 2) ? SpinType.T_SPIN : SpinType.MINI_T_SPIN;
    }

    /* ========================== HELPERS ========================== */

    private static SpinType toSpin(TetrominoType type, boolean mini) {
        if (type == TetrominoType.T) {
            return mini ? SpinType.MINI_T_SPIN : SpinType.T_SPIN;
        }
        // SpinType currently defines only MINI_* constants for non-T pieces
        return toMiniSpin(type);
    }

    private static SpinType toMiniSpin(TetrominoType type) {
        return switch (type) {
            case L -> SpinType.MINI_L_SPIN;
            case J -> SpinType.MINI_J_SPIN;
            case S -> SpinType.MINI_S_SPIN;
            case Z -> SpinType.MINI_Z_SPIN;
            case I -> SpinType.MINI_I_SPIN;
            default -> SpinType.NONE;
        };
    }

    public static boolean isCornerBlocked(Board board, int x, int y) {
        if (x < 0 || x >= Board.COLS || y >= Board.ROWS) {
            return true;
        }
        if (y < 0) {
            return false;
        }
        return !board.isCellEmpty(y, x);
    }

    private static int count(boolean a, boolean b) {
        return (a ? 1 : 0) + (b ? 1 : 0);
    }

    private static int count(boolean a, boolean b, boolean c, boolean d) {
        return (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
    }
}