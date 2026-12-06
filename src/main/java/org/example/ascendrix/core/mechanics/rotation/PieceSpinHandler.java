package org.example.ascendrix.core.mechanics.rotation;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.piece.ActivePiece;

public interface PieceSpinHandler {
    SpinType detect(ActivePiece piece, Board board);
}