package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.FadeMap;
import org.example.ascendrix.core.mode.ModeRuleset;
import org.example.ascendrix.core.piece.ActivePiece;
import org.example.ascendrix.core.state.GameSession;

public class GameRenderer implements GameplayRenderer {

    public static final float OFFSET_X     = PlayfieldRenderer.OFFSET_X;
    public static final float RIGHT_X      = PlayfieldRenderer.RIGHT_X;
    public static final float TOP_PANEL    = PlayfieldRenderer.TOP_PANEL;
    public static final float BOARD_W      = PlayfieldRenderer.BOARD_W;
    public static final float BOARD_H      = PlayfieldRenderer.BOARD_H;

    private final PlayfieldRenderer playfieldRenderer = new PlayfieldRenderer();
    private final GameOverlayRenderer overlayRenderer = new GameOverlayRenderer();
    private final HUDRenderDispatcher hudDispatcher     = new HUDRenderDispatcher();

    @Override
    public void render(Sdl3UiRenderer ui, GameSession session, long nowNs) {
        render(ui, session, nowNs, false);
    }

    @Override
    public void render(Sdl3UiRenderer ui, GameSession session, long nowNs, boolean isReplay) {
        if (session == null) return;

        Board board = session.getBoard();
        ModeRuleset ruleset = session.getRuleset();
        boolean decolor = ruleset != null && ruleset.isDecolorActive();

        BoardRenderContext ctx = buildBoardContext(board, ruleset, session.isCleared());
        playfieldRenderer.renderBoard(ui, board, ctx);

        ActivePiece current = session.getCurrentPiece();
        if (!session.isSpawning() && !session.isWaitingForClearAnim() && current != null) {
            playfieldRenderer.renderGhostPiece(ui, current, session.getGhostY(), decolor);
            playfieldRenderer.renderCurrentPiece(ui, current, decolor);
        }

        if (session.isPerfectClearVisible(nowNs)) {
            overlayRenderer.renderPerfectClear(ui);
        }

        overlayRenderer.renderNext(ui, session.getQueue().getPreview(), decolor);
        overlayRenderer.renderHold(ui, session.getHoldPiece(), decolor);

        if (ruleset != null) {
            hudDispatcher.render(ui, ruleset, session.getTimer(), nowNs, isReplay);
        }

        overlayRenderer.renderBanner(ui, session.getPhase(), session.getCountdown());
    }

    private BoardRenderContext buildBoardContext(Board board, ModeRuleset ruleset, boolean cleared) {
        FadeMap fadeMap = (ruleset != null && ruleset.getFadeMap() != null)
                ? ruleset.getFadeMap()
                : board.getFadeMap();
        BoardRenderContext.CellAlphaProvider alphaProvider =
                (fadeMap != null) ? fadeMap::getAlpha : null;
        boolean invisible = !cleared && (ruleset != null) && ruleset.isInvisible();
        return new BoardRenderContext(board.getRawGrid(), alphaProvider, invisible);
    }
}