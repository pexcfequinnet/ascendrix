package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.input.GameKey;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.audio.AudioManager;
import org.example.ascendrix.shell.audio.SoundEffect;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.util.ArrayList;
import java.util.List;

public final class ModeSelectScreen implements Screen {

    private record ModeEntry(
            GameMode mode,
            String title,
            String subtitle,
            int accentRgba
    ) {}

    private static final List<ModeEntry> STANDARD_MODES = List.of(
            new ModeEntry(GameMode.SPRINT, "SPRINT", "40 LINES  ·  TIME ATTACK", 0x06B6D4FF),
            new ModeEntry(GameMode.MARATHON, "MARATHON", "150 LINES  ·  ENDURANCE", 0x4ADE80FF),
            new ModeEntry(GameMode.ULTRA, "ULTRA", "2 MINUTES  ·  SCORE RUSH", 0xFB923CFF)
    );

    private static final List<ModeEntry> MASTER_TIERS = List.of(
            new ModeEntry(GameMode.MASTER, "MASTER", "GM GRADE  ·  HIGH GRAVITY", 0x3B82F6FF),
            new ModeEntry(GameMode.MASTER_EXTRA, "MASTER EXTRA", "EXPERT TIER  ·  20G+", 0xC084FCFF),
            new ModeEntry(GameMode.OVERDRIVE, "OVERDRIVE", "LIMIT BREAK  ·  SURVIVAL", 0xF87171FF)
    );

    private static final int SLOT_COUNT = 4; // 0: Sprint, 1: Marathon, 2: Ultra, 3: Master (scrollable)
    private static final int MASTER_SLOT = 3;

    private final ScreenRouter router;
    private final PlayerProfile profile;
    private final AudioManager audioManager;

    private final List<ModeEntry> unlockedMasterModes = new ArrayList<>();
    private int focusedSlot = 0;
    private int masterVariantIndex = 0;

    private float mouseX = -1f;
    private float mouseY = -1f;

    // Cached hitboxes in 1280x720 virtual space
    private float backBtnX, backBtnY, backBtnW, backBtnH;
    private final float[] cardX = new float[SLOT_COUNT];
    private final float[] cardY = new float[SLOT_COUNT];
    private float cardW, cardH;

    private float masterPrevX, masterPrevY, masterArrowW, masterArrowH;
    private float masterNextX, masterNextY;

    public ModeSelectScreen(ScreenRouter router) {
        this.router = router;
        this.profile = router.getPlayerProfile();
        this.audioManager = router.getAudioManager();
        rebuildUnlockedMasterModes();
    }

    @Override
    public void onEnter() {
        rebuildUnlockedMasterModes();
        if (masterVariantIndex >= unlockedMasterModes.size()) {
            masterVariantIndex = 0;
        }
    }

    private void rebuildUnlockedMasterModes() {
        unlockedMasterModes.clear();
        for (ModeEntry entry : MASTER_TIERS) {
            if (profile == null || profile.isModeUnlocked(entry.mode())) {
                unlockedMasterModes.add(entry);
            }
        }
        if (unlockedMasterModes.isEmpty()) {
            unlockedMasterModes.add(MASTER_TIERS.get(0));
        }
    }

    private ModeEntry getEntryForSlot(int slot) {
        if (slot < MASTER_SLOT) {
            return STANDARD_MODES.get(slot);
        }
        return unlockedMasterModes.get(masterVariantIndex);
    }

    private boolean canScrollMaster() {
        return unlockedMasterModes.size() > 1;
    }

    @Override
    public void update(long dtNs) {
        // Deterministic layout
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;
        final float cx = vw * 0.5f;

        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);

        // 1. Header & Fitted Back Button
        backBtnX = 44f;
        backBtnY = 34f;
        backBtnW = 136f;
        backBtnH = 42f;
        boolean hoverBack = Sdl3UiRenderer.hitTest(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);
        drawFittedButton(ui, "< BACK", backBtnX, backBtnY, backBtnW, backBtnH,
                0x1E2636FF, hoverBack, false, 15f);

        drawFittedText(ui, "SELECT GAME MODE", cx, 55f, vw - 400f, 30f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        // 2. Four-Card Vertical Stack
        cardW = 620f;
        cardH = 96f;
        float cardGap = 16f;
        float startX = cx - cardW * 0.5f;
        float startY = 128f;

        for (int i = 0; i < SLOT_COUNT; i++) {
            float x = startX;
            float y = startY + i * (cardH + cardGap);
            cardX[i] = x;
            cardY[i] = y;

            ModeEntry entry = getEntryForSlot(i);
            boolean isMasterScrollable = (i == MASTER_SLOT && canScrollMaster());
            boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, x, y, cardW, cardH);
            boolean focused = (focusedSlot == i);

            int bg = (hovered || focused) ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG;
            int border = focused
                    ? entry.accentRgba()
                    : (hovered ? Sdl3UiRenderer.TEXT_SECONDARY : Sdl3UiRenderer.BORDER_SUBTLE);

            ui.fillRect(x, y, cardW, cardH, bg);
            ui.strokeRect(x, y, cardW, cardH, focused ? 2.0f : 1.0f, border);

            // Left accent bar
            ui.fillRect(x, y, 8f, cardH, entry.accentRgba());

            // Mode Title & Subtitle (clamped inside card width)
            float textLeftX = x + 26f;
            float rightReservedW = (focused || hovered) ? 112f : 24f;
            float maxTextW = cardW - 26f - rightReservedW - 12f;

            drawFittedText(ui, entry.title(), textLeftX, y + 32f, maxTextW, 24f,
                    Sdl3UiRenderer.TEXT_PRIMARY, Align.LEFT);
            drawFittedText(ui, entry.subtitle(), textLeftX, y + 66f, maxTextW, 13f,
                    Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);

            if (focused || hovered) {
                drawFittedText(ui, "SELECT >", x + cardW - 22f, y + cardH * 0.5f,
                        96f, 14f, entry.accentRgba(), Align.RIGHT);
            }

            // Outer Bracket Arrows flanking the Master card when multiple Master tiers are unlocked
            if (isMasterScrollable) {
                masterArrowW = 46f;
                masterArrowH = cardH;
                float bracketGap = 10f;

                masterPrevX = x - bracketGap - masterArrowW;
                masterPrevY = y;
                masterNextX = x + cardW + bracketGap;
                masterNextY = y;

                boolean hoverPrev = Sdl3UiRenderer.hitTest(mouseX, mouseY, masterPrevX, masterPrevY, masterArrowW, masterArrowH);
                boolean hoverNext = Sdl3UiRenderer.hitTest(mouseX, mouseY, masterNextX, masterNextY, masterArrowW, masterArrowH);

                drawBracketButton(ui, "<", masterPrevX, masterPrevY, masterArrowW, masterArrowH,
                        entry.accentRgba(), hoverPrev, focused);
                drawBracketButton(ui, ">", masterNextX, masterNextY, masterArrowW, masterArrowH,
                        entry.accentRgba(), hoverNext, focused);
            }
        }

        // 3. Footer Hint (fitted to screen width)
        String hint = canScrollMaster()
                ? "UP/DOWN: MODE  ·  LEFT/RIGHT: MASTER TIER  ·  ENTER: CONFIRM  ·  ESC: BACK"
                : "UP/DOWN: MODE  ·  ENTER / CLICK: CONFIRM  ·  ESC: BACK";
        drawFittedText(ui, hint, cx, vh - 26f, vw - 80f, 12f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
    }

    /* ========================== INPUT ========================== */

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (isRepeat || key == GameKey.UNKNOWN) return;

        switch (key) {
            case UP, W -> {
                focusedSlot = (focusedSlot - 1 + SLOT_COUNT) % SLOT_COUNT;
                router.playHoverAudio();
            }
            case DOWN, S, TAB -> {
                focusedSlot = (focusedSlot + 1) % SLOT_COUNT;
                router.playHoverAudio();
            }
            case LEFT, A -> {
                if (focusedSlot == MASTER_SLOT && canScrollMaster()) {
                    cycleMasterVariant(-1);
                }
            }
            case RIGHT, D -> {
                if (focusedSlot == MASTER_SLOT && canScrollMaster()) {
                    cycleMasterVariant(1);
                }
            }
            case ENTER, SPACE -> confirmSelection();
            case ESCAPE -> {
                router.playBackAudio();
                router.showMenu();
            }
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, cardX[i], cardY[i], cardW, cardH)) {
                focusedSlot = i;
                return;
            }
        }
        if (canScrollMaster()
                && (Sdl3UiRenderer.hitTest(vx, vy, masterPrevX, masterPrevY, masterArrowW, masterArrowH)
                || Sdl3UiRenderer.hitTest(vx, vy, masterNextX, masterNextY, masterArrowW, masterArrowH))) {
            focusedSlot = MASTER_SLOT;
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;

        if (Sdl3UiRenderer.hitTest(vx, vy, backBtnX, backBtnY, backBtnW, backBtnH)) {
            router.playBackAudio();
            router.showMenu();
            return;
        }

        if (canScrollMaster()) {
            if (Sdl3UiRenderer.hitTest(vx, vy, masterPrevX, masterPrevY, masterArrowW, masterArrowH)) {
                focusedSlot = MASTER_SLOT;
                cycleMasterVariant(-1);
                return;
            }
            if (Sdl3UiRenderer.hitTest(vx, vy, masterNextX, masterNextY, masterArrowW, masterArrowH)) {
                focusedSlot = MASTER_SLOT;
                cycleMasterVariant(1);
                return;
            }
        }

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (Sdl3UiRenderer.hitTest(vx, vy, cardX[i], cardY[i], cardW, cardH)) {
                focusedSlot = i;
                confirmSelection();
                return;
            }
        }
    }

    private void cycleMasterVariant(int delta) {
        int n = unlockedMasterModes.size();
        masterVariantIndex = (masterVariantIndex + delta + n) % n;
        router.playHoverAudio();
    }

    private void confirmSelection() {
        if (audioManager != null) {
            audioManager.playSe(SoundEffect.UI_CLICK);
        }
        router.showModeDetail(getEntryForSlot(focusedSlot).mode());
    }

    /* ========================== FITTED TEXT HELPERS ========================== */

    private static void drawBracketButton(Sdl3UiRenderer ui,
                                          String glyph,
                                          float vx,
                                          float vy,
                                          float vw,
                                          float vh,
                                          int accentRgba,
                                          boolean hovered,
                                          boolean slotFocused) {
        int bg = hovered ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG;
        int border = hovered ? Sdl3UiRenderer.TEXT_PRIMARY : (slotFocused ? accentRgba : Sdl3UiRenderer.BORDER_SUBTLE);
        int textColor = (hovered || slotFocused) ? accentRgba : Sdl3UiRenderer.TEXT_SECONDARY;

        ui.fillRect(vx, vy, vw, vh, bg);
        ui.strokeRect(vx, vy, vw, vh, hovered ? 2.0f : 1.0f, border);

        drawFittedText(ui, glyph, vx + vw * 0.5f, vy + vh * 0.5f,
                vw - 12f, 22f, textColor, Align.CENTER);
    }

    private static void drawFittedText(Sdl3UiRenderer ui,
                                       String text,
                                       float vx,
                                       float centerY,
                                       float maxWidth,
                                       float maxFontPx,
                                       int rgba,
                                       Align align) {
        float rawW = ui.measureTextWidth(text, maxFontPx);
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(9f, maxFontPx * (maxWidth / rawW));
        ui.drawText(text, vx, centerY - fontPx * 0.5f, fontPx, rgba, align);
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

        drawFittedText(ui, label, vx + vw * 0.5f, vy + vh * 0.5f,
                Math.max(10f, vw - 16f), maxFontPx, Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);
    }
}