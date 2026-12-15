package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.piece.TetrominoType;

public record BoardRenderContext(TetrominoType[][] board, CellAlphaProvider alphaProvider, boolean invisible) {

    @FunctionalInterface
    public interface CellAlphaProvider {
        double getAlpha(int x, int y);
    }

    public BoardRenderContext(TetrominoType[][] board, CellAlphaProvider alphaProvider, boolean invisible) {
        this.board = board;
        this.alphaProvider = (alphaProvider != null) ? alphaProvider : (x, y) -> 1.0;
        this.invisible = invisible;
    }

    public double getAlpha(int x, int y) {
        return alphaProvider.getAlpha(x, y);
    }
}