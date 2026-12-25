package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.core.Board;
import org.example.ascendrix.core.state.GamePhase;
import org.example.ascendrix.core.state.GameSession;
import org.example.ascendrix.core.state.LineClearSnapshot;

import java.util.Arrays;

public final class LineClearAnimator {

    private static final int   MAX_SHARDS      = 512;
    private static final float SHARD_GRAVITY   = 1850f; // px/s^2: drops out of the stack quickly
    private static final float CHUNK_LIFE_S    = 0.28f; // 280 ms main broken chunk flight
    private static final float CHIP_LIFE_S     = 0.22f; // 220 ms micro-chip flight
    private static final float WIPE_ROW_ANIM_S = 0.18f; // 120 ms in-row fracture per wiped row
    private static final float MAX_CHUNK_ALPHA = 0.80f; // Keeps playfield readable underneath
    private static final float MAX_CHIP_ALPHA  = 0.72f;

    // Fixed primitive shard pool (zero per-frame allocations)
    private final float[]   px        = new float[MAX_SHARDS];
    private final float[]   py        = new float[MAX_SHARDS];
    private final float[]   vx        = new float[MAX_SHARDS];
    private final float[]   vy        = new float[MAX_SHARDS];
    private final float[]   size      = new float[MAX_SHARDS];
    private final float[]   age       = new float[MAX_SHARDS];
    private final float[]   life      = new float[MAX_SHARDS];
    private final float[]   spinPhase = new float[MAX_SHARDS];
    private final float[]   spinSpeed = new float[MAX_SHARDS];
    private final int[]     color     = new int[MAX_SHARDS];
    private final int[]     edgeColor = new int[MAX_SHARDS];
    private final boolean[] isChunk   = new boolean[MAX_SHARDS];
    private int activeCount = 0;

    // Active board-wipe row animations (one slot per row, zero per-frame allocations)
    private final Board.WipedRow[] activeWipeRows = new Board.WipedRow[Board.ROWS];
    private final boolean[] activeWipeDecolor     = new boolean[Board.ROWS];
    private final float[] activeWipeAge           = new float[Board.ROWS];

    private GameSession lastSession = null;
    private long lastEventId = 0L;
    private long lastWipeEventId = 0L;
    private long lastFrameNs = -1L;

    public void update(GameSession session, BoardRenderContext ctx, long nowNs) {
        if (session == null) {
            clear();
            return;
        }

        Board board = session.getBoard();

        // Reset animations on new session or restart countdown
        if (session != lastSession || session.getPhase() == GamePhase.COUNTDOWN) {
            clear();
            lastSession = session;
            lastEventId = 0L;
            lastWipeEventId = board.getWipeEventSeq();
            lastFrameNs = nowNs;
            return;
        }

        boolean hiddenBoard = (ctx != null && ctx.invisible());

        // 1. Trigger vivid fracture burst once per normal line-clear event
        LineClearSnapshot snap = session.getLastClearSnapshot();
        if (snap != null && snap.getEventId() != lastEventId) {
            lastEventId = snap.getEventId();
            if (!hiddenBoard) {
                spawnShardsForSnapshot(snap);
            }
        }

        // 2. Trigger fracture + shard burst for newly wiped board rows
        long wipeSeq = board.getWipeEventSeq();
        if (wipeSeq != lastWipeEventId) {
            boolean decolor = session.getRuleset() != null && session.getRuleset().isDecolorActive();
            for (int y = Board.ROWS - 1; y >= PlayfieldRenderer.HIDDEN_ROWS; y--) {
                Board.WipedRow wr = board.getWipedRow(y);
                if (wr != null && wr.eventId() > lastWipeEventId) {
                    if (rowHasAnimatedCell(wr, decolor)) {
                        activeWipeRows[y] = wr;
                        activeWipeDecolor[y] = decolor;
                        activeWipeAge[y] = 0f;
                        spawnShardsForWipedRow(wr, decolor);
                    }
                }
            }
            lastWipeEventId = wipeSeq;
        }

        // Freeze animations while paused
        if (session.isPaused()) {
            lastFrameNs = nowNs;
            return;
        }

        float dt = (lastFrameNs > 0L) ? (nowNs - lastFrameNs) / 1_000_000_000f : 0f;
        lastFrameNs = nowNs;
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;

        // Advance active wipe-row fracture animations
        for (int y = PlayfieldRenderer.HIDDEN_ROWS; y < Board.ROWS; y++) {
            if (activeWipeRows[y] != null) {
                activeWipeAge[y] += dt;
                if (activeWipeAge[y] >= WIPE_ROW_ANIM_S) {
                    activeWipeRows[y] = null;
                }
            }
        }

        // Advance flying broken shards
        int i = 0;
        while (i < activeCount) {
            age[i] += dt;
            if (age[i] >= life[i]) {
                removeShard(i);
                continue;
            }
            vy[i] += SHARD_GRAVITY * dt;
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
            spinPhase[i] += spinSpeed[i] * dt;
            i++;
        }
    }

    /**
     * Draws clean in-row block fracturing (2x2 split-apart, zero white flash)
     * during clearAnimNs. Monochrome (bone) cells are skipped.
     */
    public void renderActiveClearRows(Sdl3UiRenderer ui, LineClearSnapshot snap, long nowNs) {
        if (snap == null || snap.getClearAnimNs() <= 0L) return;

        float progress = (float) (nowNs - snap.getStartNs()) / (float) snap.getClearAnimNs();
        progress = Math.clamp(progress, 0f, 1f);

        final float tile = PlayfieldRenderer.TILE;
        final float offsetX = PlayfieldRenderer.OFFSET_X;
        final float topPanel = PlayfieldRenderer.TOP_PANEL;

        for (int y = PlayfieldRenderer.HIDDEN_ROWS; y < Board.ROWS; y++) {
            if (!snap.isRowCleared(y)) continue;

            float screenY = topPanel + (y - PlayfieldRenderer.HIDDEN_ROWS) * tile;
            for (int x = 0; x < Board.COLS; x++) {
                if (!snap.shouldAnimateCell(y, x)) continue;

                float screenX = offsetX + x * tile;
                int baseColor = resolveCellColor(snap, y, x);
                renderFracturingCell(ui, screenX, screenY, tile, baseColor, x, progress);
            }
        }
    }

    /**
     * Draws the same clean 2x2 block fracture on rows erased by a board wipe.
     * Monochrome (bone) cells are skipped.
     */
    public void renderActiveWipeRows(Sdl3UiRenderer ui) {
        final float tile = PlayfieldRenderer.TILE;
        final float offsetX = PlayfieldRenderer.OFFSET_X;
        final float topPanel = PlayfieldRenderer.TOP_PANEL;

        for (int y = PlayfieldRenderer.HIDDEN_ROWS; y < Board.ROWS; y++) {
            Board.WipedRow wr = activeWipeRows[y];
            if (wr == null) continue;

            float progress = Math.clamp(activeWipeAge[y] / WIPE_ROW_ANIM_S, 0f, 1f);
            float screenY = topPanel + (y - PlayfieldRenderer.HIDDEN_ROWS) * tile;
            boolean decolor = activeWipeDecolor[y];

            for (int x = 0; x < Board.COLS; x++) {
                if (!shouldAnimateWipeCell(wr, x, decolor)) continue;

                float screenX = offsetX + x * tile;
                int baseColor = resolveWipedCellColor(wr, x);
                renderFracturingCell(ui, screenX, screenY, tile, baseColor, x, progress);
            }
        }
    }

    /**
     * Renders lightweight, semi-translucent broken block shards so the stack remains clearly visible.
     */
    public void renderShards(Sdl3UiRenderer ui) {
        for (int i = 0; i < activeCount; i++) {
            float t = age[i] / life[i];
            float fade = (1f - t) * (1f - 0.30f * t);
            float alpha = fade * (isChunk[i] ? MAX_CHUNK_ALPHA : MAX_CHIP_ALPHA);
            if (alpha <= 0.02f) continue;

            float baseSize = Math.max(2f, size[i] * (1f - 0.45f * t));
            float tumble = 0.60f + 0.40f * Math.abs((float) Math.cos(spinPhase[i]));
            float drawW = (i % 2 == 0) ? baseSize : Math.max(2f, baseSize * tumble);
            float drawH = (i % 2 == 0) ? Math.max(2f, baseSize * tumble) : baseSize;

            float x = px[i] - drawW * 0.5f;
            float y = py[i] - drawH * 0.5f;

            int fill = PlayfieldRenderer.withAlpha(color[i], alpha);
            ui.fillRect(x, y, drawW, drawH, fill);

            if (isChunk[i] && drawW >= 4.5f && drawH >= 4.5f) {
                int hi = PlayfieldRenderer.withAlpha(vividColor(color[i], 1.12f, 1.25f), alpha * 0.65f);
                int border = PlayfieldRenderer.withAlpha(edgeColor[i], alpha * 0.70f);
                ui.fillRect(x + 1f, y + 1f, Math.max(1f, drawW - 2f), 1.5f, hi);
                ui.strokeRect(x, y, drawW, drawH, 1.0f, border);
            }
        }
    }

    /**
     * Breaks a colored tile into 4 compact 2x2 sub-blocks that crack open within
     * the cleared row—vivid hue, zero white flash, minimal bleed onto other rows.
     */
    private void renderFracturingCell(Sdl3UiRenderer ui,
                                      float screenX,
                                      float screenY,
                                      float tile,
                                      int baseColor,
                                      int col,
                                      float progress) {
        float distNorm = Math.abs((col + 0.5f) - 5.0f) / 4.5f;
        float localT = (progress - distNorm * 0.14f) / 0.86f;
        if (localT <= 0f) {
            int vivid = vividColor(baseColor, 1.20f, 1.10f);
            PlayfieldRenderer.drawBlock(ui, screenX, screenY, tile, vivid, 0.95f);
            return;
        }
        if (localT >= 1f) return;

        float easeOut = 1f - (1f - localT) * (1f - localT);
        float alpha = (1f - localT * localT) * 0.90f;
        if (alpha <= 0.02f) return;

        int vividFill = vividColor(baseColor, 1.25f, 1.15f);
        int vividHi   = vividColor(baseColor, 1.12f, 1.30f);
        int darkEdge  = scaleRgb(baseColor, 0.40f);

        float half = tile * 0.5f;
        float subSize = Math.max(2.5f, (half - 2.0f) * (1f - 0.50f * easeOut));
        float spread = 1.5f + 6.5f * easeOut;
        float colPush = ((col + 0.5f) - 5.0f) * 1.4f * easeOut;

        float cellCx = screenX + half;
        float cellCy = screenY + half;

        int fillRgba = PlayfieldRenderer.withAlpha(vividFill, alpha);
        int hiRgba   = PlayfieldRenderer.withAlpha(vividHi, alpha * 0.70f);
        int edgeRgba = PlayfieldRenderer.withAlpha(darkEdge, alpha * 0.75f);

        for (int sy = 0; sy < 2; sy++) {
            for (int sx = 0; sx < 2; sx++) {
                float dirX = (sx == 0) ? -1f : 1f;
                float dirY = (sy == 0) ? -1f : 1f;

                float qCx = cellCx + dirX * (half * 0.44f + spread * 0.50f) + colPush;
                float qCy = cellCy + dirY * (half * 0.44f + spread * 0.45f);

                float qx = qCx - subSize * 0.5f;
                float qy = qCy - subSize * 0.5f;

                ui.fillRect(qx, qy, subSize, subSize, fillRgba);
                if (subSize >= 4.5f) {
                    ui.fillRect(qx + 1f, qy + 1f, Math.max(1f, subSize - 2f), 1.5f, hiRgba);
                    ui.strokeRect(qx, qy, subSize, subSize, 1.0f, edgeRgba);
                }
            }
        }
    }

    private void spawnShardsForSnapshot(LineClearSnapshot snap) {
        final float boost = (snap.getClearedCount() >= 4) ? 1.15f : 1.0f;

        for (int y = PlayfieldRenderer.HIDDEN_ROWS; y < Board.ROWS; y++) {
            if (!snap.isRowCleared(y)) continue;
            for (int x = 0; x < Board.COLS; x++) {
                if (!snap.shouldAnimateCell(y, x)) continue;
                spawnCellShards(snap.getEventId(), y, x, resolveCellColor(snap, y, x), boost);
            }
        }
    }

    private void spawnShardsForWipedRow(Board.WipedRow wr, boolean decolor) {
        int y = wr.row();
        if (y < PlayfieldRenderer.HIDDEN_ROWS || y >= Board.ROWS) return;

        long seed = wr.eventId() ^ 0x5A5A5A5AL;
        for (int x = 0; x < Board.COLS; x++) {
            if (!shouldAnimateWipeCell(wr, x, decolor)) continue;
            spawnCellShards(seed, y, x, resolveWipedCellColor(wr, x), 1.0f);
        }
    }

    private void spawnCellShards(long seedId, int y, int x, int baseColor, float boost) {
        final float tile = PlayfieldRenderer.TILE;
        final float cellX = PlayfieldRenderer.OFFSET_X + x * tile;
        final float cellY = PlayfieldRenderer.TOP_PANEL + (y - PlayfieldRenderer.HIDDEN_ROWS) * tile;
        final float colBias = (x + 0.5f) - 5.0f;

        int vividChunk = vividColor(baseColor, 1.24f, 1.14f);
        int vividChip  = vividColor(baseColor, 1.30f, 1.28f);
        int darkBorder = scaleRgb(baseColor, 0.40f);

        // 1. Two compact broken chunks splitting left/right and dropping downward
        for (int side = 0; side < 2; side++) {
            int hash = mix(seedId, y, x, side);
            float r1 = ((hash & 0xFF) / 255f) - 0.5f;
            float r2 = (((hash >>> 8) & 0xFF) / 255f);
            float r3 = (((hash >>> 16) & 0xFF) / 255f);

            float startX = cellX + (side == 0 ? tile * 0.28f : tile * 0.72f);
            float startY = cellY + tile * (0.35f + 0.30f * r3);

            float outVx = (colBias * 32f + (side == 0 ? -42f : 42f) + r1 * 55f) * boost;
            float popVy = (-45f - r2 * 75f) * boost;
            float chunkSize = 7.0f + (r2 * 2.5f);
            float chunkLife = CHUNK_LIFE_S * (0.82f + 0.32f * r3);
            float spinSpd = (side == 0 ? -1f : 1f) * (8f + r3 * 9f);

            addShard(startX, startY, outVx, popVy, chunkSize, chunkLife,
                    r1 * 3.14f, spinSpd, vividChunk, darkBorder, true);
        }

        // 2. One small vivid micro-chip per broken cell
        int hash = mix(seedId, y, x, 10);
        float r1 = ((hash & 0xFF) / 255f) - 0.5f;
        float r2 = (((hash >>> 8) & 0xFF) / 255f);

        float startX = cellX + tile * (0.35f + 0.30f * r2);
        float startY = cellY + tile * 0.50f;

        float outVx = (colBias * 42f + r1 * 110f) * boost;
        float popVy = (-75f - r2 * 90f) * boost;
        float chipSize = 3.5f + (r2 * 2.0f);
        float chipLife = CHIP_LIFE_S * (0.80f + 0.35f * r2);

        addShard(startX, startY, outVx, popVy, chipSize, chipLife,
                r2 * 6.28f, (r1 < 0f ? -14f : 14f), vividChip, darkBorder, false);
    }

    private static boolean rowHasAnimatedCell(Board.WipedRow wr, boolean decolor) {
        for (int x = 0; x < Board.COLS; x++) {
            if (shouldAnimateWipeCell(wr, x, decolor)) return true;
        }
        return false;
    }

    /**
     * Same rule as LineClearSnapshot.shouldAnimateCell:
     * Colored blocks animate; monochrome (bone) blocks do not.
     */
    private static boolean shouldAnimateWipeCell(Board.WipedRow wr, int col, boolean decolorActive) {
        if (wr.bone()[col]) return false;
        if (wr.garbage()[col]) return !decolorActive;
        return wr.cells()[col] != null;
    }

    private void addShard(float x, float y, float velX, float velY,
                          float shardSize, float shardLife,
                          float initSpin, float spinSpd,
                          int rgba, int borderRgba, boolean chunk) {
        if (activeCount >= MAX_SHARDS) return;
        int idx = activeCount++;
        px[idx] = x;
        py[idx] = y;
        vx[idx] = velX;
        vy[idx] = velY;
        size[idx] = shardSize;
        age[idx] = 0f;
        life[idx] = shardLife;
        spinPhase[idx] = initSpin;
        spinSpeed[idx] = spinSpd;
        color[idx] = rgba;
        edgeColor[idx] = borderRgba;
        isChunk[idx] = chunk;
    }

    private void removeShard(int idx) {
        int last = --activeCount;
        if (idx != last) {
            px[idx] = px[last];
            py[idx] = py[last];
            vx[idx] = vx[last];
            vy[idx] = vy[last];
            size[idx] = size[last];
            age[idx] = age[last];
            life[idx] = life[last];
            spinPhase[idx] = spinPhase[last];
            spinSpeed[idx] = spinSpeed[last];
            color[idx] = color[last];
            edgeColor[idx] = edgeColor[last];
            isChunk[idx] = isChunk[last];
        }
    }

    private void clear() {
        activeCount = 0;
        lastFrameNs = -1L;
        Arrays.fill(activeWipeRows, null);
    }

    private static int resolveCellColor(LineClearSnapshot snap, int y, int x) {
        if (snap.isPreGarbage(y, x)) {
            return PlayfieldRenderer.GARBAGE_COLOR;
        }
        return PlayfieldRenderer.getPieceColor(snap.getPreCell(y, x));
    }

    private static int resolveWipedCellColor(Board.WipedRow wr, int col) {
        if (wr.garbage()[col]) {
            return PlayfieldRenderer.GARBAGE_COLOR;
        }
        return PlayfieldRenderer.getPieceColor(wr.cells()[col]);
    }

    /**
     * Boosts color saturation and brightness without washing out to white.
     */
    private static int vividColor(int rgba, float satBoost, float brightScale) {
        int r = (rgba >>> 24) & 0xFF;
        int g = (rgba >>> 16) & 0xFF;
        int b = (rgba >>> 8) & 0xFF;
        int a = rgba & 0xFF;

        float avg = (r + g + b) / 3f;
        int cr = Math.clamp(Math.round((avg + (r - avg) * satBoost) * brightScale), 0, 255);
        int cg = Math.clamp(Math.round((avg + (g - avg) * satBoost) * brightScale), 0, 255);
        int cb = Math.clamp(Math.round((avg + (b - avg) * satBoost) * brightScale), 0, 255);
        return (cr << 24) | (cg << 16) | (cb << 8) | a;
    }

    private static int scaleRgb(int rgba, float factor) {
        int r = Math.clamp(Math.round(((rgba >>> 24) & 0xFF) * factor), 0, 255);
        int g = Math.clamp(Math.round(((rgba >>> 16) & 0xFF) * factor), 0, 255);
        int b = Math.clamp(Math.round(((rgba >>> 8) & 0xFF) * factor), 0, 255);
        int a = rgba & 0xFF;
        return (r << 24) | (g << 16) | (b << 8) | a;
    }

    private static int mix(long eventId, int y, int x, int sub) {
        int h = (int) (eventId * 0x9E3779B9L) ^ (y * 73856093) ^ (x * 19349663) ^ (sub * 83492791);
        h ^= (h >>> 16);
        h *= 0x85EBCA6B;
        h ^= (h >>> 13);
        return h;
    }
}