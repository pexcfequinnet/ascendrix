package org.example.ascendrix.shell.input;

public enum GameKey {
    // Letters (SDL_SCANCODE_A = 4 .. Z = 29 — keep indices 0..25 contiguous!)
    A, B, C, D, E, F, G, H, I, J, K, L, M,
    N, O, P, Q, R, S, T, U, V, W, X, Y, Z,

    // Top-row digits
    DIGIT0, DIGIT1, DIGIT2, DIGIT3, DIGIT4,
    DIGIT5, DIGIT6, DIGIT7, DIGIT8, DIGIT9,

    // Navigation & Arrows
    UP, DOWN, LEFT, RIGHT,
    SPACE, ENTER, ESCAPE, TAB, BACKSPACE, DELETE, INSERT, HOME, END, PAGE_UP, PAGE_DOWN,

    // Modifiers & Locks
    SHIFT, CONTROL, ALT, SUPER,
    CAPS_LOCK, NUM_LOCK, SCROLL_LOCK, PRINT_SCREEN, PAUSE, MENU,

    // Punctuation & Symbols
    MINUS, EQUALS, LEFT_BRACKET, RIGHT_BRACKET, BACKSLASH, SEMICOLON, QUOTE, GRAVE, COMMA, PERIOD, SLASH,

    // Function Keys (F1–F24)
    F1, F2, F3, F4, F5, F6, F7, F8, F9, F10, F11, F12,
    F13, F14, F15, F16, F17, F18, F19, F20, F21, F22, F23, F24,

    // Numpad
    NUMPAD0, NUMPAD1, NUMPAD2, NUMPAD3, NUMPAD4,
    NUMPAD5, NUMPAD6, NUMPAD7, NUMPAD8, NUMPAD9,
    NUMPAD_DIVIDE, NUMPAD_MULTIPLY, NUMPAD_MINUS, NUMPAD_PLUS, NUMPAD_ENTER, NUMPAD_DECIMAL,

    // SDL3 Gamepad Buttons (Standard Xbox Layout)
    GP_A,
    GP_B,
    GP_X,
    GP_Y,
    GP_VIEW,            // Back / View
    GP_XBOX,            // Guide / Xbox button
    GP_MENU,            // Start / Menu
    GP_LS,              // Left Stick Click
    GP_RS,              // Right Stick Click
    GP_LB,              // Left Bumper
    GP_RB,              // Right Bumper
    GP_DPAD_UP,
    GP_DPAD_DOWN,
    GP_DPAD_LEFT,
    GP_DPAD_RIGHT,
    GP_SHARE,           // Misc1 / Share
    GP_PADDLE1,         // Right Paddle 1
    GP_PADDLE2,         // Left Paddle 1
    GP_PADDLE3,         // Right Paddle 2
    GP_PADDLE4,         // Left Paddle 2
    GP_TOUCHPAD,

    // SDL3 Gamepad Analog Triggers & Stick Directions
    GP_LT,
    GP_RT,
    GP_LS_UP,
    GP_LS_DOWN,
    GP_LS_LEFT,
    GP_LS_RIGHT,
    GP_RS_UP,
    GP_RS_DOWN,
    GP_RS_LEFT,
    GP_RS_RIGHT,

    UNKNOWN;

    public static final short DEFAULT_AXIS_DEADZONE = 16384; // ~50% of 32767

    public boolean isGamepad() {
        return name().startsWith("GP_");
    }

    public String getDisplayLabel() {
        return switch (this) {
            case DIGIT0, DIGIT1, DIGIT2, DIGIT3, DIGIT4,
                 DIGIT5, DIGIT6, DIGIT7, DIGIT8, DIGIT9 -> name().substring(5);
            case NUMPAD0, NUMPAD1, NUMPAD2, NUMPAD3, NUMPAD4,
                 NUMPAD5, NUMPAD6, NUMPAD7, NUMPAD8, NUMPAD9 -> "NUM " + name().substring(6);
            case GP_A -> "PAD A";
            case GP_B -> "PAD B";
            case GP_X -> "PAD X";
            case GP_Y -> "PAD Y";
            case GP_LB -> "LB";
            case GP_RB -> "RB";
            case GP_LT -> "LT";
            case GP_RT -> "RT";
            case GP_LS -> "LS CLICK";
            case GP_RS -> "RS CLICK";
            case GP_VIEW -> "VIEW";
            case GP_MENU -> "MENU";
            case GP_XBOX -> "XBOX";
            case GP_SHARE -> "SHARE";
            case GP_DPAD_UP -> "DPAD UP";
            case GP_DPAD_DOWN -> "DPAD DN";
            case GP_DPAD_LEFT -> "DPAD L";
            case GP_DPAD_RIGHT -> "DPAD R";
            case GP_LS_UP -> "LS UP";
            case GP_LS_DOWN -> "LS DN";
            case GP_LS_LEFT -> "LS LEFT";
            case GP_LS_RIGHT -> "LS RIGHT";
            case GP_RS_UP -> "RS UP";
            case GP_RS_DOWN -> "RS DN";
            case GP_RS_LEFT -> "RS LEFT";
            case GP_RS_RIGHT -> "RS RIGHT";
            default -> name().replace('_', ' ');
        };
    }

    /** Maps SDL_GamepadButton enum constants (SDL3 SDL_gamepad.h) to Xbox button names. */
    public static GameKey fromSdlGamepadButton(int button) {
        return switch (button) {
            case 0 -> GP_A;
            case 1 -> GP_B;
            case 2 -> GP_X;
            case 3 -> GP_Y;
            case 4 -> GP_VIEW;
            case 5 -> GP_XBOX;
            case 6 -> GP_MENU;
            case 7 -> GP_LS;
            case 8 -> GP_RS;
            case 9 -> GP_LB;
            case 10 -> GP_RB;
            case 11 -> GP_DPAD_UP;
            case 12 -> GP_DPAD_DOWN;
            case 13 -> GP_DPAD_LEFT;
            case 14 -> GP_DPAD_RIGHT;
            case 15 -> GP_SHARE;
            case 16 -> GP_PADDLE1;
            case 17 -> GP_PADDLE2;
            case 18 -> GP_PADDLE3;
            case 19 -> GP_PADDLE4;
            case 20 -> GP_TOUCHPAD;
            default -> UNKNOWN;
        };
    }

    /**
     * Maps SDL_GamepadAxis + signed 16-bit value into a digital GameKey when past deadzone.
     * Returns UNKNOWN when inside the deadzone.
     */
    public static GameKey fromSdlGamepadAxis(int axis, short value, short deadzone) {
        return switch (axis) {
            case 0 -> value <= -deadzone ? GP_LS_LEFT  : (value >= deadzone ? GP_LS_RIGHT : UNKNOWN); // LEFTX
            case 1 -> value <= -deadzone ? GP_LS_UP    : (value >= deadzone ? GP_LS_DOWN  : UNKNOWN); // LEFTY
            case 2 -> value <= -deadzone ? GP_RS_LEFT  : (value >= deadzone ? GP_RS_RIGHT : UNKNOWN); // RIGHTX
            case 3 -> value <= -deadzone ? GP_RS_UP    : (value >= deadzone ? GP_RS_DOWN  : UNKNOWN); // RIGHTY
            case 4 -> value >= deadzone  ? GP_LT       : UNKNOWN;                                     // LEFT_TRIGGER
            case 5 -> value >= deadzone  ? GP_RT       : UNKNOWN;                                     // RIGHT_TRIGGER
            default -> UNKNOWN;
        };
    }

    public static GameKey fromName(String name) {
        if (name == null || name.isBlank()) return UNKNOWN;
        String norm = name.trim().toUpperCase();
        return switch (norm) {
            // Backward compatibility with legacy JavaFX KeyCode names
            case "OPEN_BRACKET" -> LEFT_BRACKET;
            case "CLOSE_BRACKET" -> RIGHT_BRACKET;
            case "BACK_SPACE" -> BACKSPACE;
            case "BACK_QUOTE" -> GRAVE;
            case "WINDOWS", "COMMAND", "META" -> SUPER;
            // Backward compatibility with positional gamepad names
            case "GP_SOUTH" -> GP_A;
            case "GP_EAST" -> GP_B;
            case "GP_WEST" -> GP_X;
            case "GP_NORTH" -> GP_Y;
            case "GP_LEFT_SHOULDER" -> GP_LB;
            case "GP_RIGHT_SHOULDER" -> GP_RB;
            case "GP_LEFT_TRIGGER" -> GP_LT;
            case "GP_RIGHT_TRIGGER" -> GP_RT;
            default -> {
                try {
                    yield GameKey.valueOf(norm);
                } catch (IllegalArgumentException e) {
                    yield UNKNOWN;
                }
            }
        };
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
            case 40 -> ENTER;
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
            case 70 -> PRINT_SCREEN;
            case 71 -> SCROLL_LOCK;
            case 72 -> PAUSE;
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
            case 83 -> NUM_LOCK;
            case 84 -> NUMPAD_DIVIDE;
            case 85 -> NUMPAD_MULTIPLY;
            case 86 -> NUMPAD_MINUS;
            case 87 -> NUMPAD_PLUS;
            case 88 -> NUMPAD_ENTER;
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
            case 99 -> NUMPAD_DECIMAL;
            case 101 -> MENU;
            case 104 -> F13;
            case 105 -> F14;
            case 106 -> F15;
            case 107 -> F16;
            case 108 -> F17;
            case 109 -> F18;
            case 110 -> F19;
            case 111 -> F20;
            case 112 -> F21;
            case 113 -> F22;
            case 114 -> F23;
            case 115 -> F24;
            case 224, 228 -> CONTROL;
            case 225, 229 -> SHIFT;
            case 226, 230 -> ALT;
            case 227, 231 -> SUPER;
            default -> UNKNOWN;
        };
    }
}