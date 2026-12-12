package org.example.ascendrix.core.input;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class KeyBindingConfig {

    public enum InputAction {
        LEFT,
        RIGHT,
        SOFT_DROP,
        HARD_DROP,
        ROTATE_CCW,
        ROTATE_CW,
        ROTATE_180,
        HOLD
    }

    public static final int MAX_SLOTS = 3;

    private final Map<InputAction, String[]> actionToKeys = new EnumMap<>(InputAction.class);
    private final Map<String, InputAction> keyToAction = new HashMap<>();

    public KeyBindingConfig() {
        resetToDefaults();
    }

    public void resetToDefaults() {
        actionToKeys.clear();
        keyToAction.clear();

        // Slot 0: Primary Keyboard (WASD + JKL + Shift)
        bind(InputAction.LEFT, 0, GameKey.A);
        bind(InputAction.RIGHT, 0, GameKey.D);
        bind(InputAction.SOFT_DROP, 0, GameKey.S);
        bind(InputAction.HARD_DROP, 0, GameKey.W);
        bind(InputAction.ROTATE_CCW, 0, GameKey.J);
        bind(InputAction.ROTATE_CW, 0, GameKey.L);
        bind(InputAction.ROTATE_180, 0, GameKey.K);
        bind(InputAction.HOLD, 0, GameKey.SHIFT);

        // Slot 1: Secondary Keyboard (Arrow Keys + Z/X/C)
        bind(InputAction.LEFT, 1, GameKey.LEFT);
        bind(InputAction.RIGHT, 1, GameKey.RIGHT);
        bind(InputAction.SOFT_DROP, 1, GameKey.DOWN);
        bind(InputAction.HARD_DROP, 1, GameKey.SPACE);
        bind(InputAction.ROTATE_CCW, 1, GameKey.Z);
        bind(InputAction.ROTATE_CW, 1, GameKey.UP);
        bind(InputAction.ROTATE_180, 1, GameKey.X);
        bind(InputAction.HOLD, 1, GameKey.C);

        // Slot 2: Gamepad (Standard Xbox Layout)
        bind(InputAction.LEFT, 2, GameKey.GP_DPAD_LEFT);
        bind(InputAction.RIGHT, 2, GameKey.GP_DPAD_RIGHT);
        bind(InputAction.SOFT_DROP, 2, GameKey.GP_DPAD_DOWN);
        bind(InputAction.HARD_DROP, 2, GameKey.GP_DPAD_UP);
        bind(InputAction.ROTATE_CCW, 2, GameKey.GP_A);
        bind(InputAction.ROTATE_CW, 2, GameKey.GP_B);
        bind(InputAction.ROTATE_180, 2, GameKey.GP_Y);
        bind(InputAction.HOLD, 2, GameKey.GP_LB);
    }

    /** Binds to slot 0 (primary) for backward compatibility. */
    public void bind(InputAction action, GameKey key) {
        bind(action, 0, key);
    }

    /** Binds to slot 0 (primary) for backward compatibility. */
    public void bind(InputAction action, String keyName) {
        bind(action, 0, keyName);
    }

    public void bind(InputAction action, int slot, GameKey key) {
        if (action == null || key == null || key == GameKey.UNKNOWN) return;
        bind(action, slot, key.name());
    }

    public void bind(InputAction action, int slot, String keyName) {
        if (action == null || slot < 0 || slot >= MAX_SLOTS) return;
        if (keyName == null || keyName.isBlank()) return;

        String normalizedKey = keyName.trim().toUpperCase();
        String[] slots = actionToKeys.computeIfAbsent(action, k -> new String[MAX_SLOTS]);

        // Clear any existing binding that uses normalizedKey (across all actions & slots)
        removeKeyEverywhere(normalizedKey);

        // Replace whatever key was previously in this action's target slot
        String oldKey = slots[slot];
        if (oldKey != null) {
            keyToAction.remove(oldKey);
        }

        slots[slot] = normalizedKey;
        keyToAction.put(normalizedKey, action);
    }

    public void unbind(InputAction action, int slot) {
        if (action == null || slot < 0 || slot >= MAX_SLOTS) return;
        String[] slots = actionToKeys.get(action);
        if (slots == null) return;

        String oldKey = slots[slot];
        if (oldKey != null) {
            slots[slot] = null;
            keyToAction.remove(oldKey);
        }
    }

    private void removeKeyEverywhere(String normalizedKey) {
        InputAction existingAction = keyToAction.remove(normalizedKey);
        if (existingAction == null) return;

        String[] existingSlots = actionToKeys.get(existingAction);
        if (existingSlots == null) return;

        for (int i = 0; i < MAX_SLOTS; i++) {
            if (normalizedKey.equals(existingSlots[i])) {
                existingSlots[i] = null;
            }
        }
    }

    public void replaceAll(Map<String, String> rawBindings) {
        if (rawBindings == null || rawBindings.isEmpty()) return;

        actionToKeys.clear();
        keyToAction.clear();

        // Check if loading a legacy single-slot config (no ":1" or ":2" keys present)
        boolean hasMultiSlotKeys = rawBindings.keySet().stream().anyMatch(k -> k.contains(":"));
        if (!hasMultiSlotKeys) {
            // Preserve default slot 2 (gamepad) bindings when migrating a legacy keyboard-only config
            bind(InputAction.LEFT, 2, GameKey.GP_DPAD_LEFT);
            bind(InputAction.RIGHT, 2, GameKey.GP_DPAD_RIGHT);
            bind(InputAction.SOFT_DROP, 2, GameKey.GP_DPAD_DOWN);
            bind(InputAction.HARD_DROP, 2, GameKey.GP_DPAD_UP);
            bind(InputAction.ROTATE_CCW, 2, GameKey.GP_A);
            bind(InputAction.ROTATE_CW, 2, GameKey.GP_B);
            bind(InputAction.ROTATE_180, 2, GameKey.GP_Y);
            bind(InputAction.HOLD, 2, GameKey.GP_LB);
        }

        for (Map.Entry<String, String> entry : rawBindings.entrySet()) {
            String rawKey = entry.getKey();
            if (rawKey == null || rawKey.isBlank()) continue;

            String actionPart = rawKey;
            int slot = 0;

            int colonIdx = rawKey.indexOf(':');
            if (colonIdx > 0) {
                actionPart = rawKey.substring(0, colonIdx);
                try {
                    slot = Integer.parseInt(rawKey.substring(colonIdx + 1));
                } catch (NumberFormatException e) {
                    continue;
                }
            }

            if (slot < 0 || slot >= MAX_SLOTS) continue;

            try {
                InputAction action = InputAction.valueOf(actionPart);
                bind(action, slot, entry.getValue());
            } catch (IllegalArgumentException ignored) {
                // Skip unknown action keys from older config files
            }
        }
    }

    public GameKey getKeyForAction(InputAction action) {
        return getKeyForAction(action, 0);
    }

    public GameKey getKeyForAction(InputAction action, int slot) {
        String keyName = getKeyName(action, slot);
        return GameKey.fromName(keyName);
    }

    public String getKeyName(InputAction action) {
        return getKeyName(action, 0);
    }

    public String getKeyName(InputAction action, int slot) {
        if (action == null || slot < 0 || slot >= MAX_SLOTS) return null;
        String[] slots = actionToKeys.get(action);
        return slots != null ? slots[slot] : null;
    }

    public List<GameKey> getKeysForAction(InputAction action) {
        if (action == null) return List.of();
        String[] slots = actionToKeys.get(action);
        if (slots == null) return Arrays.asList(GameKey.UNKNOWN, GameKey.UNKNOWN, GameKey.UNKNOWN);

        return List.of(
                GameKey.fromName(slots[0]),
                GameKey.fromName(slots[1]),
                GameKey.fromName(slots[2])
        );
    }

    public InputAction getActionForKey(GameKey key) {
        if (key == null || key == GameKey.UNKNOWN) return null;
        return keyToAction.get(key.name());
    }

    public InputAction getActionForKey(String keyName) {
        if (keyName == null) return null;
        return keyToAction.get(keyName.trim().toUpperCase());
    }

    public Map<String, String> toSerializableMap() {
        Map<String, String> snapshot = new HashMap<>();
        for (Map.Entry<InputAction, String[]> entry : actionToKeys.entrySet()) {
            String actionName = entry.getKey().name();
            String[] slots = entry.getValue();
            if (slots == null) continue;

            for (int slot = 0; slot < MAX_SLOTS; slot++) {
                if (slots[slot] != null && !slots[slot].isBlank()) {
                    String mapKey = (slot == 0) ? actionName : (actionName + ":" + slot);
                    snapshot.put(mapKey, slots[slot]);
                }
            }
        }
        return Collections.unmodifiableMap(snapshot);
    }
}