package org.example.ascendrix.view.scene;

import org.example.ascendrix.model.input.GameKey;
import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.progression.PlayerProfile;
import org.example.ascendrix.view.audio.AudioManager;
import org.example.ascendrix.view.audio.SoundEffect;
import org.example.ascendrix.view.render.Sdl3UiRenderer;
import org.example.ascendrix.view.render.Sdl3UiRenderer.Align;

import java.util.ArrayList;
import java.util.List;

public final class MenuScreen implements Screen {

    private static final String[] ASCII_LOGO = {
            "                                                       ,--.                                               ",
            "   ,---,       .--.--.     ,----..      ,---,.       ,--.'|    ,---,    ,-.----.     ,---, ,--,     ,--,  ",
            "  '  .' \\     /  /    '.  /   /   \\   ,'  .' |   ,--,:  : |  .'  .' `\\  \\    /  \\ ,`--.' | |'. \\   / .`|  ",
            " /  ;    '.  |  :  /`. / |   :     :,---.'   |,`--.'`|  ' :,---.'     \\ ;   :    \\|   :  : ; \\ `\\ /' / ;  ",
            ":  :       \\ ;  |  |--`  .   |  ;. /|   |   .'|   :  :  | ||   |  .`\\  ||   | .\\ ::   |  ' `. \\  /  / .'  ",
            ":  |   /\\   \\|  :  ;_    .   ; /--` :   :  |-,:   |   \\ | ::   : |  '  |.   : |: ||   :  |  \\  \\/  / ./   ",
            "|  :  ' ;.   :\\  \\    `. ;   | ;    :   |  ;/||   : '  '; ||   ' '  ;  :|   |  \\ :'   '  ;   \\  \\.'  /    ",
            "|  |  ;/  \\   \\`----.   \\|   : |    |   :   .''   ' ;.    ;'   | ;  .  ||   : .  /|   |  |    \\  ;  ;     ",
            "'  :  | \\  \\ ,'__ \\  \\  |.   | '___ |   |  |-,|   | | \\   ||   | :  |  ';   | |  \\'   :  ;   / \\  \\  \\    ",
            "|  |  '  '--' /  /`--'  /'   ; : .'|'   :  ;/|'   : |  ; .''   : | /  ; |   | ;\\  \\   |  '  ;  /\\  \\  \\   ",
            "|  :  :      '--'.     / '   | '/  :|   |    \\|   | '`--'  |   | '` ,/  :   ' | \\.'   :  |./__;  \\  ;  \\  ",
            "|  | ,'        `--'---'  |   :    / |   :   .''   : |      ;   :  .'    :   : :-' ;   |.' |   : / \\  \\  ; ",
            "`--''                     \\   \\ .'  |   | ,'  ;   |.'      |   ,.'      |   |.'   '---'   ;   |/   \\  ' | ",
            "                           `---`    `----'    '---'        '---'        `---'             `---'     `--`  "
    };

    private static final List<GameKey> KONAMI_SEQUENCE = List.of(
            GameKey.UP, GameKey.UP,
            GameKey.DOWN, GameKey.DOWN,
            GameKey.LEFT, GameKey.RIGHT,
            GameKey.LEFT, GameKey.RIGHT,
            GameKey.B, GameKey.A
    );

    private record ModeEntry(GameMode mode, String title, String subtitle, int accentRgba) {}

    private static final List<ModeEntry> ALL_MODES = List.of(
            new ModeEntry(GameMode.SPRINT, "SPRINT", "40 LINES  ·  TIME ATTACK", 0x06B6D4FF),
            new ModeEntry(GameMode.MARATHON, "MARATHON", "150 LINES  ·  ENDURANCE", 0x4ADE80FF),
            new ModeEntry(GameMode.ULTRA, "ULTRA", "2 MINUTES  ·  SCORE RUSH", 0xFB923CFF),
            new ModeEntry(GameMode.MASTER, "MASTER", "GM GRADE  ·  HIGH GRAVITY", 0x3B82F6FF),
            new ModeEntry(GameMode.MASTER_11, "MASTER 1.1", "EXPERT TIER  ·  20G+", 0xC084FCFF),
            new ModeEntry(GameMode.OVERDRIVE, "OVERDRIVE", "LIMIT BREAK  ·  SURVIVAL", 0xF87171FF)
    );

    private final ScreenRouter router;
    private final PlayerProfile profile;
    private final AudioManager audioManager;

    private final List<ModeEntry> visibleModes = new ArrayList<>();
    private int konamiIndex = 0;
    private long goldFlashRemainingNs = 0L;

    // Navigation: 0 .. visibleModes.size()-1 = mode cards, visibleModes.size() = SETTINGS, +1 = QUIT
    private int focusedIndex = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;

    // Cached layout rects in virtual 1280x720 space
    private final float[] cardX = new float[ALL_MODES.size()];
    private final float[] cardY = new float[ALL_MODES.size()];
    private float cardW, cardH;
    private float settingsBtnX, settingsBtnY, settingsBtnW, settingsBtnH;
    private float quitBtnX, quitBtnY, quitBtnW, quitBtnH;

    public MenuScreen(ScreenRouter router) {
        this.router = router;
        this.profile = router.getPlayerProfile();
        this.audioManager = router.getAudioManager();
        rebuildVisibleModes();
    }

    @Override
    public void onEnter() {
        rebuildVisibleModes();
        if (focusedIndex >= visibleModes.size() + 2) {
            focusedIndex = 0;
        }
    }

    private void rebuildVisibleModes() {
        visibleModes.clear();
        for (ModeEntry entry : ALL_MODES) {
            if (profile == null || profile.isModeUnlocked(entry.mode())) {
                visibleModes.add(entry);
            }
        }
    }

    @Override
    public void update(long dtNs) {
        if (goldFlashRemainingNs > 0L) {
            goldFlashRemainingNs = Math.max(0L, goldFlashRemainingNs - dtNs);
        }
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;
        final float cx = vw * 0.5f;

        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        // 1. ASCII Art Banner
        int logoColor = (goldFlashRemainingNs > 0L) ? Sdl3UiRenderer.ACCENT_GOLD : 0x00FFCCFF;
        float logoFontSize = 11.5f;
        float lineHeight = 13.0f;
        float logoStartY = 34f;

        for (int i = 0; i < ASCII_LOGO.length; i++) {
            ui.drawText(ASCII_LOGO[i], cx, logoStartY + i * lineHeight, logoFontSize, logoColor, Align.CENTER);
        }

        if (goldFlashRemainingNs > 0L) {
            ui.drawText("ALL MODES UNLOCKED!", cx, logoStartY + ASCII_LOGO.length * lineHeight + 6f,
                    14f, Sdl3UiRenderer.ACCENT_GOLD, Align.CENTER);
        }

        // 2. Two-Column Mode Card Grid
        int count = visibleModes.size();
        int cols = 2;
        int rows = (int) Math.ceil(count / 2.0);

        cardW = 390f;
        cardH = 74f;
        float colGap = 24f;
        float rowGap = 16f;
        float totalGridW = cols * cardW + (cols - 1) * colGap;
        float gridStartX = cx - totalGridW * 0.5f;
        float gridStartY = 256f;

        for (int i = 0; i < count; i++) {
            int col = i % cols;
            int row = i / cols;

            float x = gridStartX + col * (cardW + colGap);
            float y = gridStartY + row * (cardH + rowGap);
            cardX[i] = x;
            cardY[i] = y;

            ModeEntry entry = visibleModes.get(i);
            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, x, y, cardW, cardH);
            boolean focused = (focusedIndex == i);

            int bg = (hovered || focused) ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG;
            int border = focused ? entry.accentRgba() : (hovered ? Sdl3UiRenderer.TEXT_SECONDARY : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.fillRect(x, y, cardW, cardH, bg);
            ui.strokeRect(x, y, cardW, cardH, focused ? 2.0f : 1.0f, border);

            // Left colored mode bar
            ui.fillRect(x, y, 7f, cardH, entry.accentRgba());

            // Mode Name & Subtitle
            ui.drawText(entry.title(), x + 24f, y + 16f, 21f, Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
            ui.drawText(entry.subtitle(), x + 24f, y + 46f, 13f, Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);

            if (focused || hovered) {
                ui.drawText("PLAY >", x + cardW - 20f, y + 27f, 15f, entry.accentRgba(), Align.RIGHT);
            }
        }

        // 3. Bottom Utility Bar (SETTINGS + QUIT)
        float footerY = Math.max(gridStartY + rows * (cardH + rowGap) + 24f, vh - 104f);
        settingsBtnW = 230f;
        settingsBtnH = 46f;
        quitBtnW = 160f;
        quitBtnH = 46f;
        float footerGap = 20f;
        float totalFooterW = settingsBtnW + footerGap + quitBtnW;

        settingsBtnX = cx - totalFooterW * 0.5f;
        settingsBtnY = footerY;
        quitBtnX = settingsBtnX + settingsBtnW + footerGap;
        quitBtnY = footerY;

        int settingsIdx = count;
        int quitIdx = count + 1;

        boolean hoverSettings = Sdl3UiRenderer.hitTest(mouseX, mouseY, settingsBtnX, settingsBtnY, settingsBtnW, settingsBtnH);
        boolean hoverQuit = Sdl3UiRenderer.hitTest(mouseX, mouseY, quitBtnX, quitBtnY, quitBtnW, quitBtnH);

        ui.drawButton("SETTINGS", settingsBtnX, settingsBtnY, settingsBtnW, settingsBtnH,
                0x283244FF, hoverSettings, focusedIndex == settingsIdx);
        ui.drawButton("QUIT", quitBtnX, quitBtnY, quitBtnW, quitBtnH,
                0x3F1D24FF, hoverQuit, focusedIndex == quitIdx);

        // Subtle Footer Keybind Hint
        ui.drawText("ARROWS / MOUSE: SELECT   ·   ENTER: CONFIRM   ·   F11: FULLSCREEN",
                cx, vh - 28f, 12f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
    }

    /* ========================== INPUT & KONAMI CODE ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == GameKey.UNKNOWN) return;

        // 1. Konami Cheat Code check
        if (key == KONAMI_SEQUENCE.get(konamiIndex)) {
            konamiIndex++;
            if (konamiIndex == KONAMI_SEQUENCE.size()) {
                konamiIndex = 0;
                if (profile != null && profile.unlockAll()) {
                    if (router.getStorageController() != null) {
                        router.getStorageController().saveProfile(profile);
                    }
                }
                rebuildVisibleModes();
                goldFlashRemainingNs = 600_000_000L;
                if (audioManager != null) {
                    audioManager.playSe(SoundEffect.MODE_CLEAR);
                }
            }
        } else {
            konamiIndex = (key == KONAMI_SEQUENCE.get(0)) ? 1 : 0;
        }

        // 2. Grid & Footer Navigation
        int count = visibleModes.size();
        int settingsIdx = count;
        int quitIdx = count + 1;

        switch (key) {
            case LEFT -> {
                if (focusedIndex == quitIdx) {
                    focusedIndex = settingsIdx;
                } else if (focusedIndex < count && (focusedIndex % 2 == 1)) {
                    focusedIndex -= 1;
                }
                playUiClick();
            }
            case RIGHT -> {
                if (focusedIndex == settingsIdx) {
                    focusedIndex = quitIdx;
                } else if (focusedIndex < count && (focusedIndex % 2 == 0) && (focusedIndex + 1 < count)) {
                    focusedIndex += 1;
                }
                playUiClick();
            }
            case UP -> {
                if (focusedIndex == settingsIdx || focusedIndex == quitIdx) {
                    focusedIndex = Math.max(0, count - 1);
                } else if (focusedIndex >= 2) {
                    focusedIndex -= 2;
                }
                playUiClick();
            }
            case DOWN -> {
                if (focusedIndex < count) {
                    if (focusedIndex + 2 < count) {
                        focusedIndex += 2;
                    } else {
                        focusedIndex = (focusedIndex % 2 == 0) ? settingsIdx : quitIdx;
                    }
                }
                playUiClick();
            }
            case TAB -> {
                focusedIndex = (focusedIndex + 1) % (count + 2);
                playUiClick();
            }
            case ENTER, SPACE -> activateSelection(focusedIndex);
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        int count = visibleModes.size();
        for (int i = 0; i < count; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, cardX[i], cardY[i], cardW, cardH)) {
                focusedIndex = i;
                return;
            }
        }
        if (Sdl3UiRenderer.hitTest(vx, vy, settingsBtnX, settingsBtnY, settingsBtnW, settingsBtnH)) {
            focusedIndex = count;
        } else if (Sdl3UiRenderer.hitTest(vx, vy, quitBtnX, quitBtnY, quitBtnW, quitBtnH)) {
            focusedIndex = count + 1;
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        int count = visibleModes.size();
        for (int i = 0; i < count; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, cardX[i], cardY[i], cardW, cardH)) {
                activateSelection(i);
                return;
            }
        }
        if (Sdl3UiRenderer.hitTest(vx, vy, settingsBtnX, settingsBtnY, settingsBtnW, settingsBtnH)) {
            activateSelection(count);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, quitBtnX, quitBtnY, quitBtnW, quitBtnH)) {
            activateSelection(count + 1);
        }
    }

    private void activateSelection(int index) {
        playUiClick();
        int count = visibleModes.size();
        if (index < count) {
            router.showModeDetail(visibleModes.get(index).mode());
        } else if (index == count) {
            router.showOptions();
        } else {
            router.quit();
        }
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }
}