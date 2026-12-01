package org.example.ascendrix.model.input;

public enum GameKey {
    A, B, C, D, E, F, G, H, I, J, K, L, M,
    N, O, P, Q, R, S, T, U, V, W, X, Y, Z,
    DIGIT0, DIGIT1, DIGIT2, DIGIT3, DIGIT4,
    DIGIT5, DIGIT6, DIGIT7, DIGIT8, DIGIT9,
    UP, DOWN, LEFT, RIGHT,
    SPACE, ENTER, ESCAPE, TAB, BACKSPACE, DELETE, INSERT, HOME, END, PAGE_UP, PAGE_DOWN,
    SHIFT, CONTROL, ALT, SUPER,
    MINUS, EQUALS, LEFT_BRACKET, RIGHT_BRACKET, BACKSLASH, SEMICOLON, QUOTE, GRAVE, COMMA, PERIOD, SLASH,
    CAPS_LOCK,
    F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12,
    NUMPAD0, NUMPAD1, NUMPAD2, NUMPAD3, NUMPAD4,
    NUMPAD5, NUMPAD6, NUMPAD7, NUMPAD8, NUMPAD9,
    UNKNOWN;

    public static GameKey fromName(String name) {
        if (name == null || name.isBlank()) return UNKNOWN;
        String norm = name.trim().toUpperCase();
        // Backward compatibility with legacy JavaFX KeyCode names
        if (norm.equals("OPEN_BRACKET")) return LEFT_BRACKET;
        if (norm.equals("CLOSE_BRACKET")) return RIGHT_BRACKET;
        if (norm.equals("BACK_SPACE")) return BACKSPACE;
        if (norm.equals("BACK_QUOTE")) return GRAVE;
        if (norm.equals("WINDOWS") || norm.equals("COMMAND") || norm.equals("META")) return SUPER;
        try {
            return GameKey.valueOf(norm);
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }

    /** Maps physical USB HID / SDL_Scancode constants (layout-independent). */
    public static GameKey fromSdlScancode(int scancode) {
        if (scancode >= 4 && scancode <= 29) {
            return values()[scancode - 4]; // SDL_SCANCODE_A (4) .. Z (29)
        }
        return switch (scancode) {
            case 30 -> DIGIT1;
            case 31 -> DIGIT2;
            case 32 -> DIGIT3;
            case 33 -> DIGIT4;
            case 34 -> DIGIT5;
            case 35 -> DIGIT6;
            case 36 -> DIGIT7;
            case 37 -> DIGIT8;
            case 38 -> DIGIT9;
            case 39 -> DIGIT0;
            case 40, 88 -> ENTER;
            case 41 -> ESCAPE;
            case 42 -> BACKSPACE;
            case 43 -> TAB;
            case 44 -> SPACE;
            case 45 -> MINUS;
            case 46 -> EQUALS;
            case 47 -> LEFT_BRACKET;
            case 48 -> RIGHT_BRACKET;
            case 49 -> BACKSLASH;
            case 51 -> SEMICOLON;
            case 52 -> QUOTE;
            case 53 -> GRAVE;
            case 54 -> COMMA;
            case 55 -> PERIOD;
            case 56 -> SLASH;
            case 57 -> CAPS_LOCK;
            case 58 -> F1;
            case 59 -> F2;
            case 60 -> F3;
            case 61 -> F4;
            case 62 -> F5;
            case 63 -> F6;
            case 64 -> F7;
            case 65 -> F8;
            case 66 -> F9;
            case 67 -> F10;
            case 68 -> F11;
            case 69 -> F12;
            case 73 -> INSERT;
            case 74 -> HOME;
            case 75 -> PAGE_UP;
            case 76 -> DELETE;
            case 77 -> END;
            case 78 -> PAGE_DOWN;
            case 79 -> RIGHT;
            case 80 -> LEFT;
            case 81 -> DOWN;
            case 82 -> UP;
            case 89 -> NUMPAD1;
            case 90 -> NUMPAD2;
            case 91 -> NUMPAD3;
            case 92 -> NUMPAD4;
            case 93 -> NUMPAD5;
            case 94 -> NUMPAD6;
            case 95 -> NUMPAD7;
            case 96 -> NUMPAD8;
            case 97 -> NUMPAD9;
            case 98 -> NUMPAD0;
            case 224, 228 -> CONTROL;
            case 225, 229 -> SHIFT;
            case 226, 230 -> ALT;
            case 227, 231 -> SUPER;
            default -> UNKNOWN;
        };
    }
}