package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.core.profile.ScoreRecord;
import org.example.ascendrix.core.replay.ReplayMetadata;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.shell.ui.render.BaseHUDRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class ReplayScreen implements Screen {
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final int MAX_VISIBLE_ROWS = 8;
    private static final float LIST_X = 80f;
    private static final float LIST_W = 1120f;
    private static final float LIST_START_Y = 122f;
    private static final float ROW_H = 50f;
    private static final float ROW_STEP_Y = 62f;

    // Column offsets & max widths inside the 1120px row (zero overlap even for 12+ char labels)
    private static final float COL_MODE_X    = LIST_X + 24f;
    private static final float COL_MODE_W    = 220f;
    private static final float COL_STATUS_X  = LIST_X + 265f;
    private static final float COL_PRIMARY_X = LIST_X + 375f;
    private static final float COL_PRIMARY_W = 235f;
    private static final float COL_SECOND_X  = LIST_X + 640f;
    private static final float COL_SECOND_W  = 215f;
    private static final float COL_DATE_X    = LIST_X + LIST_W - 24f;

    private final ScreenRouter router;
    private final StorageAdapter storageAdapter;

    private List<ReplayMetadata> replays = List.of();
    private int selectedIndex = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;

    public ReplayScreen(ScreenRouter router, StorageAdapter storageAdapter) {
        this.router = Objects.requireNonNull(router, "router");
        this.storageAdapter = Objects.requireNonNull(storageAdapter, "storageAdapter");
    }

    @Override
    public void onEnter() {
        replays = storageAdapter.listReplays();
        selectedIndex = 0;
    }

    @Override
    public void update(long dtNs) {
    }

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (key == null) return;
        switch (key) {
            case ESCAPE -> {
                router.playBackAudio();
                router.showMenu();
            }
            case UP, W -> moveSelection(-1);
            case DOWN, S -> moveSelection(1);
            case ENTER, SPACE -> launchSelectedReplay();
            case DELETE, BACKSPACE -> deleteSelectedReplay();
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
        int hitIndex = rowIndexAt(vx, vy);
        if (hitIndex >= 0 && hitIndex != selectedIndex) {
            selectedIndex = hitIndex;
            router.playHoverAudio();
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;
        int hitIndex = rowIndexAt(vx, vy);
        if (hitIndex >= 0) {
            selectedIndex = hitIndex;
            launchSelectedReplay();
        }
    }

    private void moveSelection(int delta) {
        if (replays.isEmpty()) return;
        selectedIndex = Math.floorMod(selectedIndex + delta, replays.size());
        router.playHoverAudio();
    }

    private int visibleStartIndex() {
        int visible = Math.min(MAX_VISIBLE_ROWS, replays.size());
        return Math.max(0, Math.min(selectedIndex - visible / 2, replays.size() - visible));
    }

    private int rowIndexAt(float vx, float vy) {
        if (replays.isEmpty()) return -1;
        int visible = Math.min(MAX_VISIBLE_ROWS, replays.size());
        int start = visibleStartIndex();
        for (int i = 0; i < visible; i++) {
            float rowY = LIST_START_Y + i * ROW_STEP_Y;
            if (Sdl3UiRenderer.hitTest(vx, vy, LIST_X, rowY, LIST_W, ROW_H)) {
                return start + i;
            }
        }
        return -1;
    }

    private void launchSelectedReplay() {
        if (replays.isEmpty() || selectedIndex < 0 || selectedIndex >= replays.size()) return;
        ReplayMetadata meta = replays.get(selectedIndex);
        storageAdapter.loadReplay(meta.getReplayId()).ifPresent(router::startReplay);
    }

    private void deleteSelectedReplay() {
        if (replays.isEmpty() || selectedIndex < 0 || selectedIndex >= replays.size()) return;
        ReplayMetadata meta = replays.get(selectedIndex);
        if (storageAdapter.deleteReplay(meta.getReplayId())) {
            replays = storageAdapter.listReplays();
            selectedIndex = Math.max(0, Math.min(selectedIndex, replays.size() - 1));
        }
    }

    @Override
    public void render(Sdl3UiRenderer ui) {
        final float vw = Sdl3UiRenderer.VIRTUAL_WIDTH;
        final float vh = Sdl3UiRenderer.VIRTUAL_HEIGHT;

        ui.fillBackdrop(Sdl3UiRenderer.BG_DARK);
        ui.drawText("S A V E D   R E P L A Y S", vw * 0.5f, 48f, 30f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        if (replays.isEmpty()) {
            ui.drawText("No replays saved yet. Complete a run and press [R] on the results screen to save.",
                    vw * 0.5f, vh * 0.5f - 10f, 17f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        } else {
            int visible = Math.min(MAX_VISIBLE_ROWS, replays.size());
            int start = visibleStartIndex();

            for (int i = 0; i < visible; i++) {
                int idx = start + i;
                float rowY = LIST_START_Y + i * ROW_STEP_Y;
                boolean selected = (idx == selectedIndex);
                boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, LIST_X, rowY, LIST_W, ROW_H);
                renderRow(ui, replays.get(idx), rowY, selected, hovered);
            }
        }

        ui.drawText("[UP/DOWN] SELECT    [ENTER] WATCH    [DEL] DELETE    [ESC] BACK",
                vw * 0.5f, vh - 44f, 14f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
    }

    private void renderRow(Sdl3UiRenderer ui,
                           ReplayMetadata meta,
                           float rowY,
                           boolean selected,
                           boolean hovered) {
        int fill = selected ? 0x164E63FF : (hovered ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG);
        int border = selected ? Sdl3UiRenderer.ACCENT_CYAN : Sdl3UiRenderer.BORDER_SUBTLE;
        ui.fillRect(LIST_X, rowY, LIST_W, ROW_H, fill);
        ui.strokeRect(LIST_X, rowY, LIST_W, ROW_H, selected ? 2.0f : 1.0f, border);

        ScoreRecord rec = meta.getRecord();
        String timeStr = BaseHUDRenderer.formatTime(rec.elapsedMs());
        String modeLabel = meta.getMode().name().replace('_', ' ');
        String dateStr = DATE_FMT.format(Instant.ofEpochMilli(meta.getRecordedAtEpochMs()));

        String primaryStat;
        String secondaryStat;
        switch (meta.getMode()) {
            case SPRINT -> {
                primaryStat = meta.isCleared() ? timeStr : "DNF";
                secondaryStat = meta.isCleared()
                        ? String.format(Locale.US, "%.2f PPS", rec.pps())
                        : "ELAPSED " + timeStr;
            }
            case MARATHON, ULTRA -> {
                primaryStat = String.format(Locale.US, "%,d", rec.score());
                secondaryStat = timeStr;
            }
            case MASTER, MASTER_EXTRA, OVERDRIVE -> {
                primaryStat = rec.grade().isBlank() ? "-" : rec.grade();
                secondaryStat = timeStr;
            }
            default -> {
                primaryStat = timeStr;
                secondaryStat = "";
            }
        }

        float centerY = rowY + ROW_H * 0.5f;
        int primaryColor = selected ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.TEXT_SECONDARY;
        int statusColor = meta.isCleared() ? Sdl3UiRenderer.ACCENT_GREEN : Sdl3UiRenderer.ACCENT_RED;

        drawFittedText(ui, modeLabel, COL_MODE_X, centerY, COL_MODE_W, 17f,
                Sdl3UiRenderer.ACCENT_CYAN, Align.LEFT);
        ui.drawText(meta.isCleared() ? "CLEAR" : "DNF", COL_STATUS_X, centerY - 7f, 14f,
                statusColor, Align.LEFT);
        drawFittedText(ui, primaryStat, COL_PRIMARY_X, centerY, COL_PRIMARY_W, 17f,
                primaryColor, Align.LEFT);
        drawFittedText(ui, secondaryStat, COL_SECOND_X, centerY, COL_SECOND_W, 15f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        ui.drawText(dateStr, COL_DATE_X, centerY - 7f, 14f,
                Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);
    }

    private static void drawFittedText(Sdl3UiRenderer ui,
                                       String text,
                                       float vx,
                                       float centerY,
                                       float maxWidth,
                                       float maxFontPx,
                                       int rgba,
                                       Align align) {
        if (text == null || text.isEmpty()) return;
        float rawW = ui.measureTextWidth(text, maxFontPx);
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(10f, maxFontPx * (maxWidth / rawW));
        ui.drawText(text, vx, centerY - fontPx * 0.5f, fontPx, rgba, align);
    }
}