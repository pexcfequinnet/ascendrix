package org.example.ascendrix.shell.audio;

import org.example.ascendrix.core.piece.TetrominoType;

public enum SoundEffect {
    // Movement & Piece Handling
    MOVE("move"),
    ROTATE("rotate"),
    SOFT_DROP("soft_drop"),
    HARD_DROP("hard_drop"),
    LOCK("lock"),
    HOLD("hold"),
    IRS("prerotate"),
    IHS("prehold"),

    // Line Clears & Bonuses
    LINE_CLEAR("line_clear"),
    LINE_CLEAR_QUAD("line_clear_quad"),
    SPIN("spin"),
    BACK_TO_BACK("back_to_back"),
    PERFECT_CLEAR("perfect_clear"),

    // Combos (1 - 20)
    COMBO_1("combo_1"),
    COMBO_2("combo_2"),
    COMBO_3("combo_3"),
    COMBO_4("combo_4"),
    COMBO_5("combo_5"),
    COMBO_6("combo_6"),
    COMBO_7("combo_7"),
    COMBO_8("combo_8"),
    COMBO_9("combo_9"),
    COMBO_10("combo_10"),
    COMBO_11("combo_11"),
    COMBO_12("combo_12"),
    COMBO_13("combo_13"),
    COMBO_14("combo_14"),
    COMBO_15("combo_15"),
    COMBO_16("combo_16"),
    COMBO_17("combo_17"),
    COMBO_18("combo_18"),
    COMBO_19("combo_19"),
    COMBO_20("combo_20"),

    // Mode Progression & Alerts
    LEVEL_99("level_99"),
    LEVEL_UP("level_up"),
    SECTION_CLEAR("section_clear"),
    COOL("cool"),
    REGRET("regret"),
    GARBAGE_RISE("garbage_rise"),
    ROLL_START("roll_start"),

    // Countdown & Match End
    READY("ready"),
    GO("go"),
    MODE_CLEAR("mode_clear"),
    GAME_OVER("game_over"),
    STAT_REVEAL("stat_reveal"),
    // UI Navigation
    UI_HOVER("ui_hover"),
    UI_CLICK("ui_click"),
    UI_BACK("ui_back"),

    // TGM Next-Piece Spawn Cues
    NEXT_I("next_i"),
    NEXT_J("next_j"),
    NEXT_L("next_l"),
    NEXT_O("next_o"),
    NEXT_S("next_s"),
    NEXT_T("next_t"),
    NEXT_Z("next_z");

    private static final SoundEffect[] COMBO_EFFECTS = {
            COMBO_1, COMBO_2, COMBO_3, COMBO_4, COMBO_5,
            COMBO_6, COMBO_7, COMBO_8, COMBO_9, COMBO_10,
            COMBO_11, COMBO_12, COMBO_13, COMBO_14, COMBO_15,
            COMBO_16, COMBO_17, COMBO_18, COMBO_19, COMBO_20
    };

    private final String fileStem;

    SoundEffect(String fileStem) {
        this.fileStem = fileStem;
    }

    public String getFileStem() {
        return fileStem;
    }

    public static SoundEffect forCombo(int comboCount) {
        if (comboCount <= 0) return null;
        int index = Math.min(comboCount, COMBO_EFFECTS.length) - 1;
        return COMBO_EFFECTS[index];
    }

    public static SoundEffect forLineClear(int lines) {
        if (lines == 4)
            return LINE_CLEAR_QUAD;
        return LINE_CLEAR;
    }

    public static SoundEffect forNextPiece(TetrominoType type) {
        if (type == null) return null;
        return switch (type) {
            case I -> NEXT_I;
            case J -> NEXT_J;
            case L -> NEXT_L;
            case O -> NEXT_O;
            case S -> NEXT_S;
            case T -> NEXT_T;
            case Z -> NEXT_Z;
        };
    }
}