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
    private static final DateTimeFormatter SAVED_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final int MAX_VISIBLE_ROWS = 13;
    private static final float LIST_X = 80f;
    private static final float LIST_W = 1104f;
    private static final float HEADER_Y = 66f;
    private static final float HEADER_H = 24f;
    private static final float LIST_START_Y = 94f;
    private static final float ROW_H = 36f;
    private static final float ROW_STEP_Y = 41f;

    // Right-edge vertical scrollbar
    private static final float SCROLLBAR_X = LIST_X + LIST_W + 8f; // 1192f
    private static final float SCROLLBAR_W = 8f;

    // Column offsets & max widths inside the 1104px row
    private static final float COL_NUM_X     = LIST_X + 14f;
    private static final float COL_MODE_X    = LIST_X + 62f;
    private static final float COL_MODE_W    = 215f;
    private static final float COL_STATUS_X  = LIST_X + 295f;
    private static final float COL_PRIMARY_X = LIST_X + 390f;
    private static final float COL_PRIMARY_W = 220f;
    private static final float COL_SECOND_X  = LIST_X + 630f;
    private static final float COL_SECOND_W  = 190f;
    private static final float COL_DATE_X    = LIST_X + LIST_W - 14f;
    private static final float COL_DATE_W    = 245f;

    private final ScreenRouter router;
    private final StorageAdapter storageAdapter;

    private List<ReplayMetadata> replays = List.of();
    private int selectedIndex = 0;
    private float mouseX = -1f;
    private float mouseY = -1f;
    private boolean draggingScrollbar = false;

    public ReplayScreen(ScreenRouter router, StorageAdapter storageAdapter) {
        this.router = Objects.requireNonNull(router, "router");
        this.storageAdapter = Objects.requireNonNull(storageAdapter, "storageAdapter");
    }

    @Override
    public void onEnter() {
        replays = storageAdapter.listReplays();
        selectedIndex = 0;
        draggingScrollbar = false;
    }

    @Override
    public void onExit() {
        draggingScrollbar = false;
    }

    @Override
    public void onFocusLost() {
        draggingScrollbar = false;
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
            case UP, W -> moveSelectionWrap(-1);
            case DOWN, S -> moveSelectionWrap(1);
            case PAGE_UP -> moveSelectionClamped(-MAX_VISIBLE_ROWS);
            case PAGE_DOWN -> moveSelectionClamped(MAX_VISIBLE_ROWS);
            case HOME -> moveSelectionClamped(-replays.size());
            case END -> moveSelectionClamped(replays.size());
            case ENTER, SPACE -> launchSelectedReplay();
            case DELETE, BACKSPACE -> deleteSelectedReplay();
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
        if (draggingScrollbar) {
            scrubScrollbarTo(vy);
            return;
        }
        int hitIndex = rowIndexAt(vx, vy);
        if (hitIndex >= 0 && hitIndex != selectedIndex) {
            selectedIndex = hitIndex;
            router.playHoverAudio();
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1 || replays.isEmpty()) return;

        float trackH = scrollbarTrackHeight();
        if (Sdl3UiRenderer.hitTest(vx, vy, SCROLLBAR_X - 6f, LIST_START_Y, SCROLLBAR_W + 12f, trackH)) {
            draggingScrollbar = true;
            scrubScrollbarTo(vy);
            return;
        }

        int hitIndex = rowIndexAt(vx, vy);
        if (hitIndex >= 0) {
            selectedIndex = hitIndex;
            launchSelectedReplay();
        }
    }

    @Override
    public void onMouseUp(float vx, float vy, int button) {
        if (button == 1) {
            draggingScrollbar = false;
        }
    }

    private void moveSelectionWrap(int delta) {
        if (replays.isEmpty()) return;
        selectedIndex = Math.floorMod(selectedIndex + delta, replays.size());
        router.playHoverAudio();
    }

    private void moveSelectionClamped(int delta) {
        if (replays.isEmpty()) return;
        int next = Math.clamp(selectedIndex + delta, 0, replays.size() - 1);
        if (next != selectedIndex) {
            selectedIndex = next;
            router.playHoverAudio();
        }
    }

    private int visibleCount() {
        return Math.min(MAX_VISIBLE_ROWS, replays.size());
    }

    private int visibleStartIndex() {
        int visible = visibleCount();
        return Math.max(0, Math.min(selectedIndex - visible / 2, replays.size() - visible));
    }

    private float scrollbarTrackHeight() {
        int visible = visibleCount();
        if (visible <= 0) return 0f;
        return visible * ROW_STEP_Y - (ROW_STEP_Y - ROW_H);
    }

    private void scrubScrollbarTo(float vy) {
        int total = replays.size();
        int visible = visibleCount();
        if (total <= 0) return;
        if (total <= visible) {
            float trackH = Math.max(1f, scrollbarTrackHeight());
            float ratio = Math.clamp((vy - LIST_START_Y) / trackH, 0f, 1f);
            selectedIndex = Math.clamp(Math.round(ratio * (total - 1)), 0, total - 1);
            return;
        }

        float trackH = scrollbarTrackHeight();
        float thumbH = Math.max(24f, trackH * ((float) visible / total));
        float usableTrack = Math.max(1f, trackH - thumbH);
        float ratio = Math.clamp((vy - LIST_START_Y - thumbH * 0.5f) / usableTrack, 0f, 1f);

        int maxStart = total - visible;
        int targetStart = Math.round(ratio * maxStart);
        if (ratio <= 0.001f) {
            selectedIndex = 0;
        } else if (ratio >= 0.999f) {
            selectedIndex = total - 1;
        } else {
            selectedIndex = Math.clamp(targetStart + visible / 2, 0, total - 1);
        }
    }

    private int rowIndexAt(float vx, float vy) {
        if (replays.isEmpty()) return -1;
        int visible = visibleCount();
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
        ui.drawText("S A V E D   R E P L A Y S", vw * 0.5f, 26f, 24f,
                Sdl3UiRenderer.TEXT_PRIMARY, Align.CENTER);

        if (replays.isEmpty()) {
            ui.drawText("No replays saved yet. Complete a run and press [R] on the results screen to save.",
                    vw * 0.5f, vh * 0.5f - 10f, 16f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
        } else {
            String counter = String.format(Locale.US, "%d / %d", selectedIndex + 1, replays.size());
            ui.drawText(counter, SCROLLBAR_X + SCROLLBAR_W, 33f, 14f,
                    Sdl3UiRenderer.ACCENT_CYAN, Align.RIGHT);

            renderColumnHeaders(ui);

            int visible = visibleCount();
            int start = visibleStartIndex();
            for (int i = 0; i < visible; i++) {
                int idx = start + i;
                float rowY = LIST_START_Y + i * ROW_STEP_Y;
                boolean selected = (idx == selectedIndex);
                boolean hovered = !draggingScrollbar
                        && Sdl3UiRenderer.hitTest(mouseX, mouseY, LIST_X, rowY, LIST_W, ROW_H);
                renderRow(ui, idx, replays.get(idx), rowY, selected, hovered);
            }

            renderScrollbar(ui, start, visible, replays.size());
        }

        ui.drawText("[UP/DOWN] SELECT    [ENTER] WATCH    [DEL] DELETE    [ESC] BACK",
                vw * 0.5f, vh - 34f, 13f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
    }

    private void renderColumnHeaders(Sdl3UiRenderer ui) {
        ui.fillRect(LIST_X, HEADER_Y, LIST_W, HEADER_H, 0x0F141EFF);
        ui.fillRect(LIST_X, HEADER_Y + HEADER_H - 1f, LIST_W, 1f, Sdl3UiRenderer.BORDER_SUBTLE);

        float textY = HEADER_Y + 6f;
        ui.drawText("#", COL_NUM_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText("MODE", COL_MODE_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText("STATUS", COL_STATUS_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText("RESULT", COL_PRIMARY_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText("DURATION", COL_SECOND_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        ui.drawText("SAVED AT", COL_DATE_X, textY, 11f, Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);
    }

    private void renderScrollbar(Sdl3UiRenderer ui, int start, int visible, int total) {
        float trackH = scrollbarTrackHeight();
        if (trackH <= 0f) return;

        ui.fillRect(SCROLLBAR_X, LIST_START_Y, SCROLLBAR_W, trackH, Sdl3UiRenderer.CARD_BG);
        ui.strokeRect(SCROLLBAR_X, LIST_START_Y, SCROLLBAR_W, trackH, 1.0f, Sdl3UiRenderer.BORDER_SUBTLE);

        boolean scrollable = total > visible;
        float thumbH = scrollable
                ? Math.max(24f, trackH * ((float) visible / total))
                : trackH;
        float progress = scrollable
                ? (float) start / (total - visible)
                : 0f;
        float thumbY = LIST_START_Y + (trackH - thumbH) * progress;

        boolean hoveredThumb = Sdl3UiRenderer.hitTest(
                mouseX, mouseY, SCROLLBAR_X - 4f, thumbY, SCROLLBAR_W + 8f, thumbH);
        int thumbColor = !scrollable
                ? Sdl3UiRenderer.BORDER_SUBTLE
                : (draggingScrollbar || hoveredThumb ? Sdl3UiRenderer.BORDER_FOCUS : Sdl3UiRenderer.ACCENT_CYAN);

        ui.fillRect(SCROLLBAR_X + 1f, thumbY + 1f, SCROLLBAR_W - 2f, Math.max(2f, thumbH - 2f), thumbColor);
    }

    private void renderRow(Sdl3UiRenderer ui,
                           int index,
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
        long savedEpochMs = meta.getRecordedAtEpochMs();
        String savedAtStr = (savedEpochMs > 0L)
                ? SAVED_TIME_FMT.format(Instant.ofEpochMilli(savedEpochMs))
                : "-";

        String primaryStat;
        String secondaryStat;
        String gradeSubText = null;
        final String primaryStat1 = rec.grade().isBlank() ? "-" : rec.grade();
        switch (meta.getMode()) {
            case SPRINT -> {
                primaryStat = meta.isCleared() ? timeStr : "DNF";
                secondaryStat = meta.isCleared()
                        ? String.format(Locale.US, "%.2f PPS", rec.pps())
                        : timeStr;
            }
            case MARATHON, ULTRA -> {
                primaryStat = String.format(Locale.US, "%,d", rec.score());
                secondaryStat = timeStr;
            }
            case MASTER -> {
                primaryStat = primaryStat1;
                secondaryStat = timeStr;
                long level = Math.floorMod(rec.sortValue(), 1000L);
                gradeSubText = String.format(Locale.US, "%d", level);
            }
            case MASTER_EXTRA, OVERDRIVE -> {
                primaryStat = primaryStat1;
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

        ui.drawText(String.format(Locale.US, "%02d", index + 1), COL_NUM_X, centerY - 6f, 12f,
                Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        drawFittedText(ui, modeLabel, COL_MODE_X, centerY, COL_MODE_W, 15f,
                Sdl3UiRenderer.ACCENT_CYAN, Align.LEFT);
        ui.drawText(meta.isCleared() ? "CLEAR" : "DNF", COL_STATUS_X, centerY - 6.5f, 13f,
                statusColor, Align.LEFT);

        if (gradeSubText != null) {
            drawFittedText(ui, primaryStat, COL_PRIMARY_X, rowY + 12.5f, COL_PRIMARY_W, 14f,
                    primaryColor, Align.LEFT);
            drawFittedText(ui, gradeSubText, COL_PRIMARY_X, rowY + 26.5f, COL_PRIMARY_W, 10f,
                    selected ? Sdl3UiRenderer.TEXT_SECONDARY : Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
        } else {
            drawFittedText(ui, primaryStat, COL_PRIMARY_X, centerY, COL_PRIMARY_W, 15f,
                    primaryColor, Align.LEFT);
        }

        drawFittedText(ui, secondaryStat, COL_SECOND_X, centerY, COL_SECOND_W, 14f,
                Sdl3UiRenderer.TEXT_SECONDARY, Align.LEFT);
        drawFittedText(ui, savedAtStr, COL_DATE_X, centerY, COL_DATE_W, 13f,
                selected ? Sdl3UiRenderer.TEXT_SECONDARY : Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);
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
        float fontPx = (rawW <= maxWidth) ? maxFontPx : Math.max(9f, maxFontPx * (maxWidth / rawW));
        ui.drawText(text, vx, centerY - fontPx * 0.5f, fontPx, rgba, align);
    }
}