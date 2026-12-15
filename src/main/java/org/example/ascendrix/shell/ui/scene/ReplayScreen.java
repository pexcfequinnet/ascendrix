package org.example.ascendrix.shell.ui.scene;

import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.core.replay.ReplayMetadata;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.ui.render.BaseHUDRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import org.example.ascendrix.core.profile.ScoreRecord;
import java.util.Locale;

public final class ReplayScreen implements Screen {
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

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
        // Static list view; no per-frame simulation needed
    }

    @Override
    public void onKeyDown(GameKey key, boolean isRepeat) {
        if (key == null) return;
        switch (key) {
            case ESCAPE -> {
                router.playBackAudio();
                router.showMenu();
            }
            case UP, W -> {
                if (!replays.isEmpty()) {
                    selectedIndex = (selectedIndex - 1 + replays.size()) % replays.size();
                    router.playHoverAudio();
                }
            }
            case DOWN, S -> {
                if (!replays.isEmpty()) {
                    selectedIndex = (selectedIndex + 1) % replays.size();
                    router.playHoverAudio();
                }
            }
            case ENTER, SPACE -> launchSelectedReplay();
            case DELETE, BACKSPACE -> deleteSelectedReplay();
            default -> {}
        }
    }

    @Override
    public void onMouseMove(float vx, float vy) {
        this.mouseX = vx;
        this.mouseY = vy;
        int visibleRows = Math.min(8, replays.size());
        int startIdx = Math.max(0, Math.min(selectedIndex - visibleRows / 2, replays.size() - visibleRows));
        for (int i = 0; i < visibleRows; i++) {
            float y = 130f + i * 62f;
            if (Sdl3UiRenderer.hitTest(vx, vy, 180f, y - 8f, 920f, 50f)) {
                selectedIndex = startIdx + i;
                break;
            }
        }
    }

    @Override
    public void onMouseDown(float vx, float vy, int button) {
        if (button != 1) return;
        int visibleRows = Math.min(8, replays.size());
        int startIdx = Math.max(0, Math.min(selectedIndex - visibleRows / 2, replays.size() - visibleRows));
        for (int i = 0; i < visibleRows; i++) {
            float y = 130f + i * 62f;
            if (Sdl3UiRenderer.hitTest(vx, vy, 180f, y - 8f, 920f, 50f)) {
                selectedIndex = startIdx + i;
                launchSelectedReplay();
                return;
            }
        }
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
            int visibleRows = Math.min(8, replays.size());
            int startIdx = Math.max(0, Math.min(selectedIndex - visibleRows / 2, replays.size() - visibleRows));

            for (int i = 0; i < visibleRows; i++) {
                int idx = startIdx + i;
                ReplayMetadata m = replays.get(idx);
                float y = 130f + i * 62f;
                boolean selected = (idx == selectedIndex);
                boolean hovered = Sdl3UiRenderer.hitTest(mouseX, mouseY, 180f, y - 8f, 920f, 50f);

                int fill = selected ? 0x164E63FF : (hovered ? Sdl3UiRenderer.CARD_ELEVATED : Sdl3UiRenderer.CARD_BG);
                int border = selected ? Sdl3UiRenderer.ACCENT_CYAN : Sdl3UiRenderer.BORDER_SUBTLE;
                ui.fillRect(180f, y - 8f, 920f, 50f, fill);
                ui.strokeRect(180f, y - 8f, 920f, 50f, selected ? 2.0f : 1.0f, border);

                String modeLabel = m.getMode().name().replace('_', ' ');
                String durationStr = BaseHUDRenderer.formatTime(m.getDurationMs());
                String dateStr = DATE_FMT.format(Instant.ofEpochMilli(m.getRecordedAtEpochMs()));
                int textColor = selected ? Sdl3UiRenderer.TEXT_PRIMARY : Sdl3UiRenderer.TEXT_SECONDARY;

                ui.drawText(modeLabel, 205f, y + 8f, 17f, Sdl3UiRenderer.ACCENT_CYAN, Align.LEFT);
                ScoreRecord rec = m.getRecord();
                String timeStr = BaseHUDRenderer.formatTime(rec.elapsedMs());
                String resultText = switch (m.getMode()) {
                    case SPRINT -> m.isCleared()
                            ? String.format(Locale.US, "%s (%.2f PPS)", timeStr, rec.pps())
                            : "DNF (" + timeStr + ")";
                    case MARATHON, ULTRA -> String.format(Locale.US, "%,d (%s)", rec.score(), timeStr);
                    case MASTER, MASTER_EXTRA, OVERDRIVE ->
                            (rec.grade().isBlank() ? "-" : rec.grade()) + " (" + timeStr + ")";
                };

                ui.drawText(resultText, 430f, y + 8f, 17f, textColor, Align.LEFT);
                ui.drawText(durationStr, 710f, y + 8f, 17f, textColor, Align.LEFT);
                ui.drawText(dateStr, 1075f, y + 8f, 15f, Sdl3UiRenderer.TEXT_MUTED, Align.RIGHT);
            }
        }

        ui.drawText("[UP/DOWN] SELECT    [ENTER] WATCH    [DEL] DELETE    [ESC] BACK",
                vw * 0.5f, vh - 44f, 14f, Sdl3UiRenderer.TEXT_MUTED, Align.CENTER);
    }
}