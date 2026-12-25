package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.core.profile.GraphicsBackend;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.Locale;

public final class OptionScreen implements Screen {

    private static final int ACCENT_ORANGE = 0xFB923CFF;
    private static final int STEP_PCT      = 5;
    private static final int CONTROL_COUNT = 10;

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("win");

    private final ScreenRouter router;
    private final AudioManager audioManager;
    private final PlayerProfile playerProfile;
    private final StorageAdapter storageAdapter;

    private int masterPct;
    private int bgmPct;
    private int sePct;
    private boolean muted;
    private boolean vsyncEnabled;

    private GraphicsBackend startupBackend;
    private GraphicsBackend selectedBackend;

    // Focus indices:
    // 0 = MUTE TOGGLE, 1 = MASTER SLIDER, 2 = BGM SLIDER, 3 = SFX SLIDER,
    // 4 = CONFIGURE KEYBINDS, 5 = TOGGLE FULLSCREEN, 6 = VSYNC TOGGLE,
    // 7 = GRAPHICS BACKEND, 8 = RESET AUDIO, 9 = SAVE & RETURN
    private int focusedControl = 1;
    private int draggingSlider = -1;
    private float mouseX = -1f;
    private float mouseY = -1f;

    // Cached layout rects in virtual 1280x720 space
    private float muteBtnX, muteBtnY, muteBtnW, muteBtnH;
    private final float[] sliderRowX = new float[3];
    private final float[] sliderRowY = new float[3];
    private float sliderRowW, sliderRowH;
    private final float[] minusBtnX  = new float[3];
    private final float[] minusBtnY  = new float[3];
    private final float[] plusBtnX   = new float[3];
    private final float[] plusBtnY   = new float[3];
    private float stepBtnW, stepBtnH;
    private final float[] trackX     = new float[3];
    private final float[] trackY     = new float[3];
    private float trackW, trackH;

    private float keybindBtnX, keybindBtnY, keybindBtnW, keybindBtnH;
    private float fullscreenBtnX, fullscreenBtnY, fullscreenBtnW, fullscreenBtnH;
    private float vsyncBtnX, vsyncBtnY, vsyncBtnW, vsyncBtnH;
    private float backendBtnX, backendBtnY, backendBtnW, backendBtnH;
    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private float backBtnX, backBtnY, backBtnW, backBtnH;

    public OptionScreen(ScreenRouter router) {
        this.router = router;
        this.audioManager = (router != null) ? router.getAudioManager() : null;
        this.playerProfile = (router != null) ? router.getPlayerProfile() : null;
        this.storageAdapter = (router != null) ? router.getStorageController() : null;

        double initMaster = (audioManager != null) ? audioManager.getMasterVolume() : PlayerProfile.DEFAULT_MASTER_VOLUME;
        double initBgm    = (audioManager != null) ? audioManager.getBgmVolume()    : PlayerProfile.DEFAULT_BGM_VOLUME;
        double initSe     = (audioManager != null) ? audioManager.getSeVolume()     : PlayerProfile.DEFAULT_SE_VOLUME;

        this.masterPct    = (int) Math.round(initMaster * 100.0);
        this.bgmPct       = (int) Math.round(initBgm * 100.0);
        this.sePct        = (int) Math.round(initSe * 100.0);
        this.muted        = (audioManager != null) && audioManager.isMuted();
        this.vsyncEnabled = (playerProfile == null) || playerProfile.isVsyncEnabled();

        GraphicsBackend loaded = (storageAdapter != null)
                ? storageAdapter.loadGraphicsBackend()
                : GraphicsBackend.defaultForOs(IS_WINDOWS);
        this.startupBackend = loaded.normalizeForOs(IS_WINDOWS);
        this.selectedBackend = this.startupBackend;
    }

    @Override
    public void onEnter() {
        GraphicsBackend loaded = (storageAdapter != null)
                ? storageAdapter.loadGraphicsBackend()
                : GraphicsBackend.defaultForOs(IS_WINDOWS);
        this.startupBackend = loaded.normalizeForOs(IS_WINDOWS);
        this.selectedBackend = this.startupBackend;

        if (playerProfile != null) {
            this.vsyncEnabled = playerProfile.isVsyncEnabled();
        }
        if (audioManager != null) {
            this.masterPct = (int) Math.round(audioManager.getMasterVolume() * 100.0);
            this.bgmPct    = (int) Math.round(audioManager.getBgmVolume() * 100.0);
            this.sePct     = (int) Math.round(audioManager.getSeVolume() * 100.0);
            this.muted     = audioManager.isMuted();
        }
    }

    @Override
    public void update(long dtNs) {
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float cx = vw * 0.5f;

        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        float panelW = 860f;
        float panelX = (vw - panelW) * 0.5f;
        float innerPad = 32f;
        float innerX = panelX + innerPad;
        float innerW = panelW - innerPad * 2f;
        float curY = 18f;

        // 1. Page Title
        ui.drawText("OPTIONS", cx, curY, 30f, ACCENT_ORANGE, Align.CENTER);
        curY += 40f;

        // 2. Audio Volume Card
        float audioCardH = 264f;
        ui.fillRect(panelX, curY, panelW, audioCardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, curY, panelW, audioCardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);
        ui.fillRect(panelX, curY, panelW, 4f, ACCENT_ORANGE);

        ui.drawText("AUDIO VOLUME", innerX, curY + 18f, 17f, ACCENT_ORANGE, Align.LEFT);

        muteBtnW = 168f;
        muteBtnH = 32f;
        muteBtnX = panelX + panelW - innerPad - muteBtnW;
        muteBtnY = curY + 10f;

        boolean hoverMute = Sdl3UiRenderer.hitTest(mouseX, mouseY, muteBtnX, muteBtnY, muteBtnW, muteBtnH);
        int muteFill = muted ? 0x991B1BFF : 0x166534FF;
        String muteText = muted ? "MUTED" : "SOUND: ON";
        drawFittedButton(ui, muteText, muteBtnX, muteBtnY, muteBtnW, muteBtnH,
                muteFill, hoverMute, focusedControl == 0, 15f);

        String[] labels = {"MASTER", "MUSIC (BGM)", "SFX"};
        int[] values = {masterPct, bgmPct, sePct};
        sliderRowW = innerW;
        sliderRowH = 54f;
        stepBtnW = 32f;
        stepBtnH = 28f;

        float rowY = curY + 52f;
        for (int i = 0; i < 3; i++) {
            sliderRowX[i] = innerX;
            sliderRowY[i] = rowY;

            boolean focused = (focusedControl == i + 1);
            ui.fillRect(innerX, rowY, sliderRowW, sliderRowH,
                    focused ? Sdl3UiRenderer.CARD_ELEVATED : 0x0F131CFF);
            ui.strokeRect(innerX, rowY, sliderRowW, sliderRowH,
                    focused ? 1.5f : 1.0f,
                    focused ? ACCENT_ORANGE : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.drawText(labels[i], innerX + 18f, rowY + 18f, 15f,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);

            ui.drawText(values[i] + "%", innerX + sliderRowW - 18f, rowY + 18f, 15f,
                    muted ? Sdl3UiRenderer.TEXT_MUTED : ACCENT_ORANGE, Align.RIGHT);

            float barY = rowY + (sliderRowH - stepBtnH) * 0.5f;
            minusBtnX[i] = innerX + 216f;
            minusBtnY[i] = barY;
            plusBtnX[i]  = innerX + sliderRowW - 92f - stepBtnW;
            plusBtnY[i]  = barY;

            boolean hoverMinus = Sdl3UiRenderer.hitTest(mouseX, mouseY, minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH);
            boolean hoverPlus  = Sdl3UiRenderer.hitTest(mouseX, mouseY, plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH);

            drawMiniStepButton(ui, "-", minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH, hoverMinus);
            drawMiniStepButton(ui, "+", plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH, hoverPlus);

            trackX[i] = minusBtnX[i] + stepBtnW + 14f;
            trackW = plusBtnX[i] - 14f - trackX[i];
            trackH = 8f;
            trackY[i] = barY + (stepBtnH - trackH) * 0.5f;

            ui.fillRect(trackX[i], trackY[i], trackW, trackH, 0x1E293BFF);

            float ratio = Math.clamp(values[i] / 100f, 0f, 1f);
            float fillW = trackW * ratio;
            int barColor = muted ? Sdl3UiRenderer.TEXT_MUTED : ACCENT_ORANGE;
            if (fillW > 0f) {
                ui.fillRect(trackX[i], trackY[i], fillW, trackH, barColor);
            }

            float knobW = 12f;
            float knobH = 18f;
            float knobX = trackX[i] + fillW - knobW * 0.5f;
            float knobY = trackY[i] + (trackH - knobH) * 0.5f;
            ui.fillRect(knobX, knobY, knobW, knobH, Sdl3UiRenderer.TEXT_PRIMARY);
            ui.strokeRect(knobX, knobY, knobW, knobH, 1.0f, 0x090C10FF);

            rowY += sliderRowH + 10f;
        }

        curY += audioCardH + 14f;

        // 3. Controls Card
        float controlsCardH = 96f;
        ui.fillRect(panelX, curY, panelW, controlsCardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, curY, panelW, controlsCardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        ui.drawText("CONTROLS", innerX, curY + 16f, 17f, ACCENT_ORANGE, Align.LEFT);

        keybindBtnW = innerW;
        keybindBtnH = 40f;
        keybindBtnX = innerX;
        keybindBtnY = curY + 42f;

        boolean hoverKeybinds = Sdl3UiRenderer.hitTest(mouseX, mouseY, keybindBtnX, keybindBtnY, keybindBtnW, keybindBtnH);
        drawFittedButton(ui, "CONFIGURE KEYBINDS", keybindBtnX, keybindBtnY, keybindBtnW, keybindBtnH,
                0x1E293BFF, hoverKeybinds, focusedControl == 4, 16f);

        curY += controlsCardH + 14f;

        // 4. Graphics & Display Card
        float graphicsCardH = 148f;
        ui.fillRect(panelX, curY, panelW, graphicsCardH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(panelX, curY, panelW, graphicsCardH, 1.5f, Sdl3UiRenderer.BORDER_SUBTLE);

        ui.drawText("GRAPHICS & DISPLAY", innerX, curY + 16f, 17f, ACCENT_ORANGE, Align.LEFT);

        if (selectedBackend != startupBackend) {
            ui.drawText("RESTART REQUIRED FOR BACKEND CHANGE", panelX + panelW - innerPad, curY + 18f,
                    11f, 0xFBBF24FF, Align.RIGHT);
        }

        float subBtnGap = 20f;
        fullscreenBtnW = (innerW - subBtnGap) * 0.5f;
        fullscreenBtnH = 40f;
        fullscreenBtnX = innerX;
        fullscreenBtnY = curY + 42f;

        vsyncBtnW = fullscreenBtnW;
        vsyncBtnH = 40f;
        vsyncBtnX = fullscreenBtnX + fullscreenBtnW + subBtnGap;
        vsyncBtnY = fullscreenBtnY;

        boolean hoverFullscreen = Sdl3UiRenderer.hitTest(mouseX, mouseY, fullscreenBtnX, fullscreenBtnY, fullscreenBtnW, fullscreenBtnH);
        boolean hoverVsync      = Sdl3UiRenderer.hitTest(mouseX, mouseY, vsyncBtnX, vsyncBtnY, vsyncBtnW, vsyncBtnH);

        drawFittedButton(ui, "FULLSCREEN  [F11]", fullscreenBtnX, fullscreenBtnY, fullscreenBtnW, fullscreenBtnH,
                0x1E293BFF, hoverFullscreen, focusedControl == 5, 16f);

        int vsyncFill = vsyncEnabled ? 0x166534FF : 0x334155FF;
        String vsyncLabel = vsyncEnabled ? "VSYNC:  ON" : "VSYNC:  OFF";
        drawFittedButton(ui, vsyncLabel, vsyncBtnX, vsyncBtnY, vsyncBtnW, vsyncBtnH,
                vsyncFill, hoverVsync, focusedControl == 6, 16f);

        backendBtnW = innerW;
        backendBtnH = 40f;
        backendBtnX = innerX;
        backendBtnY = fullscreenBtnY + fullscreenBtnH + 10f;

        boolean hoverBackend = Sdl3UiRenderer.hitTest(mouseX, mouseY, backendBtnX, backendBtnY, backendBtnW, backendBtnH);
        drawFittedButton(ui, "GRAPHICS BACKEND:  " + selectedBackend.getDisplayName(IS_WINDOWS),
                backendBtnX, backendBtnY, backendBtnW, backendBtnH,
                0x164E63FF, hoverBackend, focusedControl == 7, 15f);

        curY += graphicsCardH + 18f;

        // 5. Bottom Action Bar
        resetBtnW = 240f;
        resetBtnH = 44f;
        backBtnW  = 270f;
        backBtnH  = 44f;
        float actionGap = 24f;
        float totalActionW = resetBtnW + actionGap + backBtnW;

        resetBtnX = cx - totalActionW * 0.5f;
        resetBtnY = curY;
        backBtnX  = resetBtnX + resetBtnW + actionGap;
        backBtnY  = curY;

        boolean hoverReset = Sdl3UiRenderer.hitTest(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH);
        boolean hoverBack  = Sdl3UiRenderer.hitTest(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);

        drawFittedButton(ui, "RESET AUDIO", resetBtnX, resetBtnY, resetBtnW, resetBtnH,
                0x334155FF, hoverReset, focusedControl == 8, 16f);
        drawFittedButton(ui, "SAVE & RETURN", backBtnX, backBtnY, backBtnW, backBtnH,
                0xC2410CFF, hoverBack, focusedControl == 9, 16f);
    }

    private static void drawFittedButton(Sdl3UiRenderer ui,
                                         String label,
                                         float vx,
                                         float vy,
                                         float vw,
                                         float vh,
                                         int fillRgba,
                                         boolean hovered,
                                         boolean focused,
                                         float maxFontPx) {
        int bg = hovered ? Sdl3UiRenderer.brighten(fillRgba, 0.14f) : fillRgba;
        ui.fillRect(vx, vy, vw, vh, bg);
        int border = (focused || hovered) ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE;
        ui.strokeRect(vx, vy, vw, vh, focused ? 2.0f : 1.0f, border);

        float maxTextW = Math.max(10f, vw - 24f);
        float rawW = ui.measureTextWidth(label, maxFontPx);
        float fontPx = (rawW <= maxTextW) ? maxFontPx : Math.max(10f, maxFontPx * (maxTextW / rawW));
        ui.drawText(label, vx + vw * 0.5f, vy + (vh - fontPx) * 0.5f, fontPx,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    private void drawMiniStepButton(Sdl3UiRenderer ui, String text, float x, float y, float w, float h, boolean hovered) {
        ui.fillRect(x, y, w, h, hovered ? 0x334155FF : 0x1E293BFF);
        ui.strokeRect(x, y, w, h, 1.0f, hovered ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.BORDER_SUBTLE);
        ui.drawText(text, x + w * 0.5f, y + 6f, 15f, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }

    /* ========================== INPUT & SYNC ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        switch (key) {
            case ESCAPE -> exitToMenu();
            case UP, W -> {
                focusedControl = (focusedControl - 1 + CONTROL_COUNT) % CONTROL_COUNT;
                playUiClick();
            }
            case DOWN, S, TAB -> {
                focusedControl = (focusedControl + 1) % CONTROL_COUNT;
                playUiClick();
            }
            case LEFT, A -> {
                if (focusedControl >= 1 && focusedControl <= 3) {
                    adjustChannel(focusedControl - 1, -STEP_PCT, true);
                } else if (focusedControl == 6) {
                    focusedControl = 5;
                    playUiClick();
                } else if (focusedControl == 7) {
                    cycleGraphicsBackend();
                } else if (focusedControl == 9) {
                    focusedControl = 8;
                    playUiClick();
                }
            }
            case RIGHT, D -> {
                if (focusedControl >= 1 && focusedControl <= 3) {
                    adjustChannel(focusedControl - 1, STEP_PCT, true);
                } else if (focusedControl == 5) {
                    focusedControl = 6;
                    playUiClick();
                } else if (focusedControl == 7) {
                    cycleGraphicsBackend();
                } else if (focusedControl == 8) {
                    focusedControl = 9;
                    playUiClick();
                }
            }
            case ENTER, SPACE -> activateControl(focusedControl);
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        if (draggingSlider >= 0) {
            applySliderDrag(draggingSlider, vx);
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        if (Sdl3UiRenderer.hitTest(vx, vy, muteBtnX, muteBtnY, muteBtnW, muteBtnH)) {
            focusedControl = 0;
            toggleMute();
            return;
        }

        for (int i = 0; i < 3; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, minusBtnX[i], minusBtnY[i], stepBtnW, stepBtnH)) {
                focusedControl = i + 1;
                adjustChannel(i, -STEP_PCT, true);
                return;
            }
            if (Sdl3UiRenderer.hitTest(vx, vy, plusBtnX[i], plusBtnY[i], stepBtnW, stepBtnH)) {
                focusedControl = i + 1;
                adjustChannel(i, STEP_PCT, true);
                return;
            }
            if (Sdl3UiRenderer.hitTest(vx, vy, trackX[i] - 8f, trackY[i] - 8f, trackW + 16f, trackH + 16f)) {
                focusedControl = i + 1;
                draggingSlider = i;
                applySliderDrag(i, vx);
                return;
            }
        }

        if (Sdl3UiRenderer.hitTest(vx, vy, keybindBtnX, keybindBtnY, keybindBtnW, keybindBtnH)) {
            focusedControl = 4;
            activateControl(4);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, fullscreenBtnX, fullscreenBtnY, fullscreenBtnW, fullscreenBtnH)) {
            focusedControl = 5;
            activateControl(5);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, vsyncBtnX, vsyncBtnY, vsyncBtnW, vsyncBtnH)) {
            focusedControl = 6;
            activateControl(6);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backendBtnX, backendBtnY, backendBtnW, backendBtnH)) {
            focusedControl = 7;
            activateControl(7);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            focusedControl = 8;
            activateControl(8);
        } else if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            focusedControl = 9;
            activateControl(9);
        }
    }

    @Override
    public void onMouseUp(float vx, float vy, int button) {
        if (button == 1) {
            if (draggingSlider == 2) {
                playUiClick();
            }
            draggingSlider = -1;
        }
    }

    private void activateControl(int index) {
        switch (index) {
            case 0 -> toggleMute();
            case 4 -> {
                playUiClick();
                if (router != null) {
                    router.showKeyConfig();
                }
            }
            case 5 -> {
                playUiClick();
                if (router != null) {
                    router.toggleFullscreen();
                }
            }
            case 6 -> toggleVsync();
            case 7 -> cycleGraphicsBackend();
            case 8 -> resetAudioDefaults();
            case 9 -> exitToMenu();
            default -> {}
        }
    }

    private void toggleVsync() {
        vsyncEnabled = !vsyncEnabled;
        playUiClick();
        if (playerProfile != null) {
            playerProfile.setVsyncEnabled(vsyncEnabled);
            if (storageAdapter != null) {
                storageAdapter.saveProfile(playerProfile);
            }
        }
        if (router != null) {
            router.toggleVsync();
        }
    }

    private void cycleGraphicsBackend() {
        selectedBackend = selectedBackend.next(IS_WINDOWS);
        playUiClick();
        if (storageAdapter != null) {
            storageAdapter.saveGraphicsBackend(selectedBackend);
        }
    }

    private void applySliderDrag(int channel, float vx) {
        float ratio = Math.clamp((vx - trackX[channel]) / trackW, 0f, 1f);
        int pct = Math.round(ratio * 100f);
        setChannelPercent(channel, pct, false);
    }

    private void adjustChannel(int channel, int deltaPct, boolean previewSfx) {
        int current = switch (channel) {
            case 0 -> masterPct;
            case 1 -> bgmPct;
            case 2 -> sePct;
            default -> 0;
        };
        setChannelPercent(channel, Math.clamp(current + deltaPct, 0, 100), previewSfx);
    }

    private void setChannelPercent(int channel, int pct, boolean previewSfx) {
        double normalized = pct / 100.0;
        switch (channel) {
            case 0 -> {
                masterPct = pct;
                if (audioManager != null) audioManager.setMasterVolume(normalized);
            }
            case 1 -> {
                bgmPct = pct;
                if (audioManager != null) audioManager.setBgmVolume(normalized);
            }
            case 2 -> {
                sePct = pct;
                if (audioManager != null) {
                    audioManager.setSeVolume(normalized);
                    if (previewSfx) audioManager.playSe(SoundEffect.UI_CLICK);
                }
            }
            default -> {}
        }
        syncProfileSettings();
    }

    private void toggleMute() {
        if (audioManager != null) {
            audioManager.toggleMute();
            muted = audioManager.isMuted();
            if (!muted) {
                audioManager.playSe(SoundEffect.UI_CLICK);
            }
        } else {
            muted = !muted;
        }
        syncProfileSettings();
    }

    private void resetAudioDefaults() {
        masterPct = (int) Math.round(PlayerProfile.DEFAULT_MASTER_VOLUME * 100.0);
        bgmPct    = (int) Math.round(PlayerProfile.DEFAULT_BGM_VOLUME * 100.0);
        sePct     = (int) Math.round(PlayerProfile.DEFAULT_SE_VOLUME * 100.0);
        muted     = false;

        if (audioManager != null) {
            audioManager.setMasterVolume(PlayerProfile.DEFAULT_MASTER_VOLUME);
            audioManager.setBgmVolume(PlayerProfile.DEFAULT_BGM_VOLUME);
            audioManager.setSeVolume(PlayerProfile.DEFAULT_SE_VOLUME);
            audioManager.setMuted(false);
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
        syncProfileSettings();
    }

    private void syncProfileSettings() {
        if (playerProfile == null) return;
        playerProfile.setVsyncEnabled(vsyncEnabled);
        if (audioManager != null) {
            playerProfile.setMasterVolume(audioManager.getMasterVolume());
            playerProfile.setBgmVolume(audioManager.getBgmVolume());
            playerProfile.setSeVolume(audioManager.getSeVolume());
            playerProfile.setMuted(audioManager.isMuted());
        }
    }

    private void exitToMenu() {
        syncProfileSettings();
        if (storageAdapter != null) {
            if (playerProfile != null) {
                storageAdapter.saveProfile(playerProfile);
            }
            storageAdapter.saveGraphicsBackend(selectedBackend);
        }
        if (router != null) {
            router.playBackAudio();
            router.showMenu();
        }
    }

    private void playUiClick() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
    }
}