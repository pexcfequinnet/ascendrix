package org.example.ascendrix.core.mechanics.rotation;

public enum SpinType {
    MINI_T_SPIN,
    T_SPIN,
    MINI_L_SPIN,
    MINI_S_SPIN,
    MINI_Z_SPIN,
    MINI_I_SPIN,
    MINI_J_SPIN,
    NONE;

    public boolean isSpin() {
        return this != NONE;
    }
}