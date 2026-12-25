package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;
import org.example.ascendrix.shell.ui.render.FractalPreset;

import java.util.List;

public final class MenuScreen implements Screen {
    private static final String APP_VERSION = "0.1.0";

    private static final List<GameKey> KONAMI_SEQUENCE = List.of(
            GameKey.UP, GameKey.UP,
            GameKey.DOWN, GameKey.DOWN,
            GameKey.LEFT, GameKey.RIGHT,
            GameKey.LEFT, GameKey.RIGHT,
            GameKey.B, GameKey.A
    );

    private record MenuItem(String title, String subtitle, int accentRgba, boolean placeholder) {}

    private static final List<MenuItem> MENU_ITEMS = List.of(
            new MenuItem("PLAY", "SELECT GAME MODE & START RUN", Sdl3UiRenderer.ACCENT_CYAN, false),
            new MenuItem("REPLAY", "WATCH & MANAGE SAVED RUNS", 0xF59E0BFF, false),
            new MenuItem("SETTINGS", "CONTROLS, AUDIO & GRAPHIC", Sdl3UiRenderer.ACCENT_BLUE, false),
            new MenuItem("EXIT", "QUIT ASCENDRIX", Sdl3UiRenderer.ACCENT_RED, false)
    );
    private final ScreenRouter router;
    private final PlayerProfile profile;
    private final AudioManager audioManager;

    private int focusedIndex = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;

    private int konamiIndex = 0;
    private long goldFlashRemainingNs = 0L;

    private String statusMessage = "";
    private long statusRemainingNs = 0L;

    // Cached button geometry in 1280x720 virtual space
    private final float[] btnX = new float[MENU_ITEMS.size()];
    private final float[] btnY = new float[MENU_ITEMS.size()];
    private float btnW;
    private float btnH;

    public MenuScreen(ScreenRouter router) {
        this.router = router;
        this.profile = router.getPlayerProfile();
        this.audioManager = router.getAudioManager();
    }

    @Override
    public void onEnter() {
        focusedIndex = 0;
        statusMessage = "";
        statusRemainingNs = 0L;
    }

    @Override
    public void update(long dtNs) {
        if (goldFlashRemainingNs > 0L) {
            goldFlashRemainingNs = Math.max(0L, goldFlashRemainingNs - dtNs);
        }
        if (statusRemainingNs > 0L) {
            statusRemainingNs = Math.max(0L, statusRemainingNs - dtNs);
            if (statusRemainingNs == 0L) {
                statusMessage = "";
            }
        }
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;
        final float cx = vw * 0.5f;

        ui.drawFractalBackdrop(FractalPreset.MENU);

        // 1. Clean Header Branding
        int titleColor = (goldFlashRemainingNs > 0L) ? Sdl3UiRenderer.ACCENT_GOLD : 0x00FFCCFF;
        ui.drawText("ASCENDRIX", cx, 88f, 56f, titleColor, Align.CENTER);
        ui.drawText("HIGH-SPEED STACKING GAME", cx, 152f, 14f, Sdl3UiRenderer.TEXT_SECONDARY, Align.CENTER);

        // Subtle horizontal accent rule under title
        ui.fillRect(cx - 140f, 184f, 280f, 2f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(cx - 48f, 184f, 96f, 2f, titleColor);

        // 2. Centered 4-Item Menu Stack
        btnW = 460f;
        btnH = 72f;
        float gap = 16f;
        float startX = cx - btnW * 0.5f;
        float startY = 228f;

        for (int i = 0; i < MENU_ITEMS.size(); i++) {
            MenuItem item = MENU_ITEMS.get(i);
            float x = startX;
            float y = startY + i * (btnH + gap);
            btnX[i] = x;
            btnY[i] = y;

            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, x, y, btnW, btnH);
            boolean focused = (focusedIndex == i);

            int bg = (hovered || focused) ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG;
            int border = focused
                    ? item.accentRgba()
                    : (hovered ? Sdl3UiRenderer.TEXT_SECONDARY : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.fillRect(x, y, btnW, btnH, bg);
            ui.strokeRect(x, y, btnW, btnH, focused ? 2.0f : 1.0f, border);

            // Left accent strip (dimmed for placeholder)
            int stripColor = item.placeholder() && !focused ? 0x64748BFF : item.accentRgba();
            ui.fillRect(x, y, 7f, btnH, stripColor);

            // Title & Subtitle
            int labelColor = item.placeholder()
                    ? (focused ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.TEXT_SECONDARY)
                    : Sdl3UiRenderer.TEXT_PRIMARY;

            ui.drawText(item.title(), x + 26f, y + 15f, 22f, labelColor, Align.LEFT);
            ui.drawText(item.subtitle(), x + 26f, y + 44f, 12.5f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);

            // Right-side indicator / placeholder badge
            if (item.placeholder()) {
                float badgeW = 64f;
                float badgeH = 24f;
                float badgeX = x + btnW - badgeW - 20f;
                float badgeY = y + (btnH - badgeH) * 0.5f;
                ui.fillRect(badgeX, badgeY, badgeW, badgeH, 0x2B2110FF);
                ui.strokeRect(badgeX, badgeY, badgeW, badgeH, 1.0f, 0x92400EFF);
                ui.drawText("SOON", badgeX + badgeW * 0.5f, badgeY + 5f, 11f, 0xFBBF24FF, Align.CENTER);
            } else if (focused || hovered) {
                ui.drawText(">", x + btnW - 24f, y + 23f, 20f, item.accentRgba(), Align.RIGHT);
            }
        }

        // 3. Transient Status Banner (Replay placeholder or Konami unlock)
        if (!statusMessage.isEmpty()) {
            float bannerY = startY + MENU_ITEMS.size() * (btnH + gap) + 14f;
            int bannerColor = (goldFlashRemainingNs > 0L) ? Sdl3UiRenderer.ACCENT_GOLD : 0xFBBF24FF;
            ui.drawText(statusMessage, cx, bannerY, 14f, bannerColor, Align.CENTER);
        }

        // 4. Footer Keybind Hint
        ui.drawText("UP / DOWN: NAVIGATE   ·   ENTER / CLICK: SELECT   ·   F11: FULLSCREEN",
                cx, vh - 28f, 12f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        ui.drawText(APP_VERSION,
                vw - 16f, vh - 28f, 12f, Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);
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
                goldFlashRemainingNs = 800_000_000L;
                showStatus();
                if (audioManager != null) {
                    audioManager.playSe(SoundEffect.MODE_CLEAR);
                }
            }
        } else {
            konamiIndex = (key == KONAMI_SEQUENCE.getFirst()) ? 1 : 0;
        }

        // 2. Vertical Menu Navigation
        int count = MENU_ITEMS.size();
        switch (key) {
            case UP -> {
                focusedIndex = (focusedIndex - 1 + count) % count;
                playUiClick();
            }
            case DOWN, TAB -> {
                focusedIndex = (focusedIndex + 1) % count;
                playUiClick();
            }
            case ESCAPE -> {
                if (focusedIndex != count - 1) {
                    focusedIndex = count - 1;
                    playUiClick();
                }
            }
            case ENTER, SPACE -> activateSelection(focusedIndex);
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        for (int i = 0; i < MENU_ITEMS.size(); i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, btnX[i], btnY[i], btnW, btnH)) {
                focusedIndex = i;
                return;
            }
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        for (int i = 0; i < MENU_ITEMS.size(); i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, btnX[i], btnY[i], btnW, btnH)) {
                focusedIndex = i;
                activateSelection(i);
                return;
            }
        }
    }

    private void activateSelection(int index) {
        playUiClick();
        switch (index) {
            case 0 -> {
                if (profile != null && profile.isFirstTime()) {
                    router.startGame(GameMode.TUTORIAL); // Drop new players straight into the interactive board
                } else {
                    router.showModeSelect();
                }
            }
            case 1 -> router.showReplay();
            case 2 -> router.showOptions();
            case 3 -> router.quit();
            default -> {}
        }
    }

    private void showStatus() {
        this.statusMessage = "ALL MODES UNLOCKED!";
        this.statusRemainingNs = 2200000000L;
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }
}