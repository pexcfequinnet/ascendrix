package org.example.ascendrix.core.mechanics;

import org.example.ascendrix.core.state.GameSession;

public interface LockDelay {
    void update(long now, GameSession session);
    void onMoveOrRotate(long now);
    void setLockResetLimit(int lockResetLimit);
    void setLockNs(long delayNs);
}