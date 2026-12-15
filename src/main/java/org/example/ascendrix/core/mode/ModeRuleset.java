package org.example.ascendrix.core.mode;

import org.example.ascendrix.core.FadeMap;
import org.example.ascendrix.core.mechanics.ARETimer;
import org.example.ascendrix.core.mechanics.GravityModel;
import org.example.ascendrix.core.mechanics.LockDelay;
import org.example.ascendrix.core.mechanics.MovementProcessor;
import org.example.ascendrix.core.mechanics.rotation.RotationSystem;
import org.example.ascendrix.core.mechanics.rotation.SpinType;
import org.example.ascendrix.core.piece.TetrominoQueue.DropType;
import org.example.ascendrix.core.state.GameResult;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.core.state.HUDState;

public interface ModeRuleset {

    // Core components (implemented in BaseModeRuleset)
    GameMode getMode();
    MovementProcessor getHandling();
    GravityModel getGravity();
    LockDelay getLockDelay();
    ARETimer getARE();
    RotationSystem getRotationSystem();
    HUDState getHUDState();

    // Required per-mode methods (the ONLY 3 methods Sprint/Ultra/Marathon must implement)
    void update(long now, GameSession session);
    void onLinesCleared(int lines, SpinType spin, int dropRows, DropType dropType, GameSession session);
    GameResult getResult();

    // Optional lifecycle hooks
    default void onPieceSpawned(GameSession session) {}
    default void onPiecePlaced(GameSession session) {}
    default void setPerfectClearFlag(boolean perfectClear) {}

    // Optional capability & visual flags
    default boolean supportsIHS() { return true; }
    default boolean supportsIRS() { return true; }
    default boolean supportsPerfectClear() { return true; }

    default boolean isRollActive() { return false; }
    default boolean isDecolorActive() { return false; }
    default boolean isInvisible() { return false; }
    default FadeMap getFadeMap() { return null; }

    default boolean isRollIntroAnimating() {
        return false;
    }
    // Optional TGM / audio telemetry
    default int getSpeedLevel() { return 1; }
    default RollPhase getRollPhase() { return RollPhase.NORMAL; }
    default void debugSetLevel(int level) {}
    default boolean isTorikanFailed() {
        return false;
    }
}