package org.example.ascendrix.core.input;

import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.core.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.core.mechanics.rotation.RotationDirection;
import org.example.ascendrix.core.state.GameSession;

import java.util.Arrays;

public class InputController {

    private final KeyBindingConfig bindingConfig;
    private final StorageAdapter storageAdapter;

    private GameSession session;
    private InputBuffer inputBuffer;

    private boolean lastWasLeft = true;
    private RotationDirection lastRotationHeld = RotationDirection.NONE;

    private boolean left;
    private boolean right;
    private boolean softDrop;
    private boolean rotateCW;
    private boolean rotateCCW;
    private boolean rotate180;
    private boolean hardDrop;
    private boolean hold;

    // Tracks active digital GameKey per SDL_GamepadAxis (0..5) to synthesize clean press/release edges
    private final GameKey[] activeAxisKeys = {
            GameKey.UNKNOWN, GameKey.UNKNOWN, GameKey.UNKNOWN,
            GameKey.UNKNOWN, GameKey.UNKNOWN, GameKey.UNKNOWN
    };

    public InputController(KeyBindingConfig bindingConfig, StorageAdapter storageAdapter) {
        this.bindingConfig = bindingConfig;
        this.storageAdapter = storageAdapter;

        if (!storageAdapter.loadKeybinds(bindingConfig)) {
            bindingConfig.resetToDefaults();
            storageAdapter.saveKeybinds(bindingConfig);
        }
    }

    public void attachSession(GameSession session, InputBuffer inputBuffer) {
        this.session = session;
        this.inputBuffer = inputBuffer;
        resetState();
    }

    public void detachSession(GameSession session) {
        resetState();
        this.session = null;
        this.inputBuffer = null;
    }

    public void bindKey(InputAction action, GameKey newKey) {
        if (action == null || newKey == null || newKey == GameKey.UNKNOWN) return;
        bindingConfig.bind(action, newKey);
        storageAdapter.saveKeybinds(bindingConfig);
    }

    public GameKey getKeyForAction(InputAction action) {
        return bindingConfig.getKeyForAction(action);
    }

    public void resetDefaultBindings() {
        bindingConfig.resetToDefaults();
        storageAdapter.saveKeybinds(bindingConfig);
    }

    public void bindKey(InputAction action, int slot, GameKey newKey) {
        if (action == null || newKey == null || newKey == GameKey.UNKNOWN) return;
        bindingConfig.bind(action, slot, newKey);
        storageAdapter.saveKeybinds(bindingConfig);
    }

    public void unbindKey(InputAction action, int slot) {
        if (action == null) return;
        bindingConfig.unbind(action, slot);
        storageAdapter.saveKeybinds(bindingConfig);
    }

    public GameKey getKeyForAction(InputAction action, int slot) {
        return bindingConfig.getKeyForAction(action, slot);
    }

    /* ========================== SDL3 RAW KEY & GAMEPAD EVENTS ========================== */

    public void onKeyDown(GameKey key, boolean isRepeat, long timestampNs) {
        if (isRepeat || key == null || key == GameKey.UNKNOWN) return;
        if (session == null || inputBuffer == null) return;

        handleDebugShortcuts(key);

        InputAction action = bindingConfig.getActionForKey(key);
        if (action != null) {
            onActionDown(action, timestampNs);
        }
    }

    public void onKeyUp(GameKey key) {
        if (key == null || key == GameKey.UNKNOWN || inputBuffer == null) return;

        InputAction action = bindingConfig.getActionForKey(key);
        if (action != null) {
            onActionUp(action);
        }
    }

    public void onGamepadButton(int button, boolean pressed, long timestampNs) {
        GameKey key = GameKey.fromSdlGamepadButton(button);
        if (key == GameKey.UNKNOWN) return;

        if (pressed) {
            onKeyDown(key, false, timestampNs);
        } else {
            onKeyUp(key);
        }
    }

    public void onGamepadAxis(int axis, short value, long timestampNs) {
        if (axis < 0 || axis >= activeAxisKeys.length) return;

        GameKey next = GameKey.fromSdlGamepadAxis(axis, value, GameKey.DEFAULT_AXIS_DEADZONE);
        GameKey prev = activeAxisKeys[axis];

        if (prev != next) {
            if (prev != GameKey.UNKNOWN) {
                onKeyUp(prev);
            }
            activeAxisKeys[axis] = next;
            if (next != GameKey.UNKNOWN) {
                onKeyDown(next, false, timestampNs);
            }
        }
    }

    public void onActionDown(InputAction action, long timestampNs) {
        if (action == null || session == null || inputBuffer == null) return;

        switch (action) {
            case LEFT -> {
                if (!left) {
                    left = true;
                    lastWasLeft = true;
                    inputBuffer.enqueueAction(InputAction.LEFT, timestampNs);
                }
            }
            case RIGHT -> {
                if (!right) {
                    right = true;
                    lastWasLeft = false;
                    inputBuffer.enqueueAction(InputAction.RIGHT, timestampNs);
                }
            }
            case SOFT_DROP -> softDrop = true;

            case ROTATE_CCW -> {
                if (!rotateCCW) {
                    rotateCCW = true;
                    lastRotationHeld = RotationDirection.CCW;
                    inputBuffer.setHeldRotation(getHeldIRS(), timestampNs);
                    inputBuffer.enqueueAction(InputAction.ROTATE_CCW, timestampNs);
                }
            }
            case ROTATE_CW -> {
                if (!rotateCW) {
                    rotateCW = true;
                    lastRotationHeld = RotationDirection.CW;
                    inputBuffer.setHeldRotation(getHeldIRS(), timestampNs);
                    inputBuffer.enqueueAction(InputAction.ROTATE_CW, timestampNs);
                }
            }
            case ROTATE_180 -> {
                if (!rotate180) {
                    rotate180 = true;
                    lastRotationHeld = RotationDirection.FLIP;
                    inputBuffer.setHeldRotation(getHeldIRS(), timestampNs);
                    inputBuffer.enqueueAction(InputAction.ROTATE_180, timestampNs);
                }
            }
            case HOLD -> {
                if (!hold) {
                    hold = true;
                    inputBuffer.bufferHold();
                    inputBuffer.enqueueAction(InputAction.HOLD, timestampNs);
                }
            }
            case HARD_DROP -> {
                if (!hardDrop) {
                    hardDrop = true;
                    inputBuffer.enqueueAction(InputAction.HARD_DROP, timestampNs);
                }
            }
        }
    }

    public void onActionUp(InputAction action) {
        if (action == null || inputBuffer == null) return;

        switch (action) {
            case LEFT -> left = false;
            case RIGHT -> right = false;
            case SOFT_DROP -> softDrop = false;

            case ROTATE_CCW -> {
                rotateCCW = false;
                if (getHeldIRS() == null) inputBuffer.clearRotation();
            }
            case ROTATE_CW -> {
                rotateCW = false;
                if (getHeldIRS() == null) inputBuffer.clearRotation();
            }
            case ROTATE_180 -> {
                rotate180 = false;
                if (getHeldIRS() == null) inputBuffer.clearRotation();
            }
            case HOLD -> {
                hold = false;
                inputBuffer.clearHold();
            }
            case HARD_DROP -> hardDrop = false;
        }
    }

    /* ========================== BUFFER & STATE HELPERS ========================== */

    private void handleDebugShortcuts(GameKey key) {
        if (session == null || session.getRuleset() == null) return;
        switch (key) {
            case F1 -> session.getRuleset().debugSetLevel(199);
            case F2 -> session.getRuleset().debugSetLevel(499);
            case F3 -> session.getRuleset().debugSetLevel(899);
            case F4 -> session.getRuleset().debugSetLevel(995);
            case F5 -> session.getRuleset().debugSetLevel(1495);
            case F6 -> session.getRuleset().debugSetLevel(1980);
            case F7 -> session.getRuleset().debugSetLevel(2495);
            default -> {}
        }
    }

    private boolean isSessionActive() {
        return session != null && (session.getPhase().isPlayable() || session.isSpawning());
    }

    public RotationDirection getHeldIRS() {
        int heldCount = (rotateCW ? 1 : 0) + (rotateCCW ? 1 : 0) + (rotate180 ? 1 : 0);
        if (heldCount == 0) return null;
        if (heldCount > 1 && isRotationHeld(lastRotationHeld)) {
            return lastRotationHeld;
        }
        if (rotate180) return RotationDirection.FLIP;
        if (rotateCW) return RotationDirection.CW;
        if (rotateCCW) return RotationDirection.CCW;
        return null;
    }

    private boolean isRotationHeld(RotationDirection dir) {
        return switch (dir) {
            case CW -> rotateCW;
            case CCW -> rotateCCW;
            case FLIP -> rotate180;
            case NONE -> false;
        };
    }

    public int getHorizontal() {
        if (!isSessionActive()) return 0;
        if (left && right) return lastWasLeft ? -1 : 1;
        if (left) return -1;
        if (right) return 1;
        return 0;
    }

    public boolean isSoftDropHeld() {
        return isSessionActive() && softDrop;
    }

    public void resetState() {
        left = false;
        right = false;
        softDrop = false;
        rotateCW = false;
        rotateCCW = false;
        rotate180 = false;
        hardDrop = false;
        hold = false;
        lastRotationHeld = RotationDirection.NONE;
        Arrays.fill(activeAxisKeys, GameKey.UNKNOWN);
        if (inputBuffer != null) {
            inputBuffer.clearAll();
        }
    }
}