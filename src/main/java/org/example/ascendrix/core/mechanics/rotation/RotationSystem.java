package org.example.ascendrix.core.mechanics.rotation;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.piece.ActivePiece;

public interface RotationSystem {
    boolean tryRotate(ActivePiece piece, RotationDirection dir, Board board);
}