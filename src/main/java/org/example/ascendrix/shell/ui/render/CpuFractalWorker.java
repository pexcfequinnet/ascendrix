package org.example.ascendrix.shell.ui.render;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class CpuFractalWorker {

    public record FrameParams(
            float timeSec,
            int patA, int patB, float blend,
            float rA, float gA, float bA, float zoomA,
            float rB, float gB, float bB, float zoomB,
            float intensity, float decolor
    ) {}

    public record ReadyFrame(int[] pixels, int width, int height) {}

    private static final int[] TIER_W = { 640, 480, 320, 240 };
    private static final int[] TIER_H = { 360, 270, 180, 135 };
    private static final int STRIP_ROWS = 8;

    /** Use this to size uploadBuf in FractalBackgroundEngine so higher tiers never overflow. */
    public static final long MAX_UPLOAD_BYTES = (long) TIER_W[0] * TIER_H[0] * 4L;

    private final AtomicReference<FrameParams> latestParams = new AtomicReference<>();
    private final AtomicReference<ReadyFrame> readyFrame = new AtomicReference<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger nextRow = new AtomicInteger();

    private Thread worker;
    private volatile ExecutorService pool;
    private int slices = 1;

    private int tier = 0; // Start at 640x360 (change to 1 to start safer at 480x270)
    private int width = TIER_W[tier];
    private int height = TIER_H[tier];
    private int[][] buffers = new int[3][width * height];
    private int bufIdx = 0;
    private int slowFrames = 0;

    public void start() {
        if (running.getAndSet(true)) return;
        // Leave cores free for the 1,000 FPS main loop and audio thread
        slices = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 1, 4);
        if (slices > 1) {
            pool = Executors.newFixedThreadPool(
                    slices - 1,
                    Thread.ofPlatform()
                            .daemon()
                            .priority(Thread.NORM_PRIORITY - 1)
                            .name("ascendrix-fractal-slice-", 0)
                            .factory()
            );
        }
        worker = Thread.ofPlatform()
                .daemon()
                .priority(Thread.NORM_PRIORITY - 1)
                .name("ascendrix-fractal-cpu")
                .start(this::runLoop);
    }

    public void stop() {
        running.set(false);
        Thread w = worker;
        worker = null;
        if (w != null) w.interrupt();

        ExecutorService activePool = pool;
        pool = null;
        if (activePool != null) activePool.shutdownNow();
    }

    public void submit(FrameParams params) {
        latestParams.set(params);
    }

    public ReadyFrame pollReadyFrame() {
        return readyFrame.getAndSet(null);
    }

    private void runLoop() {
        long targetFrameNs = 33_333_333L; // 30 Hz smooth morphing
        while (running.get()) {
            long start = System.nanoTime();
            FrameParams p = latestParams.get();
            if (p != null) {
                int[] dst = buffers[bufIdx];
                renderParallel(dst, width, height, p);
                if (!running.get()) break; // Don't publish a partial frame on shutdown
                readyFrame.set(new ReadyFrame(dst, width, height));
                bufIdx = (bufIdx + 1) % buffers.length;
            }
            long elapsedNs = System.nanoTime() - start;

            // Adaptive step-down: 640x360 -> 480x270 -> 320x180 -> 240x135
            if (elapsedNs > 28_000_000L) {
                if (tier < TIER_W.length - 1 && ++slowFrames >= 5) {
                    tier++;
                    width = TIER_W[tier];
                    height = TIER_H[tier];
                    buffers = new int[3][width * height];
                    bufIdx = 0;
                    slowFrames = 0;
                    if (tier == TIER_W.length - 1) {
                        targetFrameNs = 41_666_667L; // 24 Hz floor
                    }
                }
            } else if (slowFrames > 0) {
                slowFrames--;
            }

            long sleepMs = (targetFrameNs - elapsedNs) / 1_000_000L;
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException e) {
                    if (!running.get()) break;
                }
            }
        }
    }

    private void renderParallel(int[] dst, int w, int h, FrameParams f) {
        ExecutorService activePool = pool;
        if (slices <= 1 || activePool == null) {
            renderRows(dst, w, h, 0, h, f);
            return;
        }

        nextRow.set(0);
        CountDownLatch latch = new CountDownLatch(slices - 1);
        int submitted = 0;

        for (int s = 1; s < slices; s++) {
            try {
                activePool.execute(() -> {
                    try {
                        drainStrips(dst, w, h, f);
                    } finally {
                        latch.countDown();
                    }
                });
                submitted++;
            } catch (RejectedExecutionException e) {
                latch.countDown();
            }
        }

        // Coordinator renders strips too instead of blocking idle
        if (running.get()) {
            drainStrips(dst, w, h, f);
        }

        if (submitted > 0) {
            try {
                latch.await();
            } catch (InterruptedException e) {
                if (running.get()) Thread.currentThread().interrupt();
            }
        }
    }

    private void drainStrips(int[] dst, int w, int h, FrameParams f) {
        int y0;
        while ((y0 = nextRow.getAndAdd(STRIP_ROWS)) < h) {
            if (!running.get()) return;
            renderRows(dst, w, h, y0, Math.min(h, y0 + STRIP_ROWS), f);
        }
    }

    private static void renderRows(int[] dst, int w, int h, int yStart, int yEnd, FrameParams f) {
        float aspect = (float) w / h;
        float invW = 2.0f / w;
        float invH = 2.0f / h;
        float blend = clamp01(f.blend());

        float ar = f.rA() + (f.rB() - f.rA()) * blend;
        float ag = f.gA() + (f.gB() - f.gA()) * blend;
        float ab = f.bA() + (f.bB() - f.bA()) * blend;
        float lum = (0.299f * ar + 0.587f * ag + 0.114f * ab) * 1.15f;
        float dec = clamp01(f.decolor());
        ar += (lum - ar) * dec;
        ag += (lum - ag) * dec;
        ab += (lum - ab) * dec;

        float t = f.timeSec();

        for (int y = yStart; y < yEnd; y++) {
            int idx = y * w;
            float py = (y * invH - 1.0f);
            for (int x = 0; x < w; x++) {
                float px = (x * invW - 1.0f) * aspect;

                float vA = eval(f.patA(), px * f.zoomA(), py * f.zoomA(), t);
                float vB = (blend > 0.01f) ? eval(f.patB(), px * f.zoomB(), py * f.zoomB(), t) : vA;
                float val = vA + (vB - vA) * blend;

                float d = (float) Math.hypot(px * 0.75f, py);
                float vig = smoothstep(1.65f, 0.25f, d);
                float k = val * 0.30f * f.intensity() * (0.45f + 0.55f * vig);

                int r = clamp255((0.043f + ar * k) * 255f);
                int g = clamp255((0.055f + ag * k) * 255f);
                int b = clamp255((0.078f + ab * k) * 255f);
                dst[idx++] = (r << 24) | (g << 16) | (b << 8) | 0xFF; // RGBA8888
            }
        }
    }

    private static float eval(int id, float px, float py, float t) {
        return switch (id) {
            case FractalPreset.PAT_JULIA -> {
                float zx = px * 1.1f, zy = py * 1.1f;
                float cx = -0.75f + 0.08f * (float) Math.sin(t * 0.31);
                float cy =  0.16f + 0.09f * (float) Math.cos(t * 0.23);
                int i = 0;
                for (; i < 24 && (zx * zx + zy * zy) <= 8f; i++) {
                    float nx = zx * zx - zy * zy + cx;
                    zy = 2f * zx * zy + cy;
                    zx = nx;
                }
                yield i / 24f;
            }
            case FractalPreset.PAT_PHOENIX -> {
                float zx = px * 0.95f, zy = py * 0.95f, zpx = 0f, zpy = 0f;
                float cx = 0.5667f + 0.03f * (float) Math.sin(t * 0.22);
                float cy = -0.5f + 0.03f * (float) Math.cos(t * 0.19);
                int i = 0;
                for (; i < 22 && (zx * zx + zy * zy) <= 8f; i++) {
                    float nx = zx * zx - zy * zy + cx - 0.5f * zpx;
                    float ny = 2f * zx * zy + cy - 0.5f * zpy;
                    zpx = zx; zpy = zy; zx = nx; zy = ny;
                }
                yield i / 22f;
            }
            case FractalPreset.PAT_MULTIBROT3 -> {
                float zx = px, zy = py;
                float cx = 0.45f * (float) Math.cos(t * 0.2), cy = 0.45f * (float) Math.sin(t * 0.2);
                int i = 0;
                for (; i < 20 && (zx * zx + zy * zy) <= 8f; i++) {
                    float x2 = zx * zx, y2 = zy * zy;
                    float nx = zx * (x2 - 3f * y2) + cx;
                    float ny = zy * (3f * x2 - y2) + cy;
                    zx = nx; zy = ny;
                }
                yield i / 20f;
            }
            case FractalPreset.PAT_BURNING -> {
                float zx = px * 0.9f - 0.45f, zy = -py * 0.9f - 0.5f;
                float cx = zx + 0.03f * (float) Math.sin(t * 0.25);
                float cy = zy + 0.02f * (float) Math.cos(t * 0.19);
                int i = 0;
                for (; i < 22 && (zx * zx + zy * zy) <= 12f; i++) {
                    float ax = Math.abs(zx), ay = Math.abs(zy);
                    zx = ax * ax - ay * ay + cx;
                    zy = 2f * ax * ay + cy;
                }
                yield i / 22f;
            }
            case FractalPreset.PAT_NEWTON3 -> {
                float zx = px * 1.15f, zy = py * 1.15f, acc = 0f;
                for (int i = 0; i < 12; i++) {
                    float x2 = zx * zx - zy * zy, y2 = 2f * zx * zy;
                    float fx = x2 * zx - y2 * zy - 1f, fy = x2 * zy + y2 * zx;
                    float bx = 3f * x2, by = 3f * y2;
                    float denom = Math.max(bx * bx + by * by, 1e-6f);
                    float dx = (fx * bx + fy * by) / denom;
                    float dy = (fy * bx - fx * by) / denom;
                    zx -= dx; zy -= dy;
                    acc += (float) Math.exp(-10.0 * Math.hypot(dx, dy));
                }
                yield (float) Math.pow(Math.max(1e-4f, clamp01(1f - acc / 10f)), 1.45);
            }
            case FractalPreset.PAT_NOVA4 -> {
                float zx = px, zy = py, minD = 10f;
                float cx = 0.18f * (float) Math.sin(t * 0.27), cy = 0.18f * (float) Math.cos(t * 0.21);
                for (int i = 0; i < 12; i++) {
                    float x2 = zx * zx - zy * zy, y2 = 2f * zx * zy;
                    float x3 = x2 * zx - y2 * zy, y3 = x2 * zy + y2 * zx;
                    float fx = x2 * x2 - y2 * y2 - 1f, fy = 2f * x2 * y2;
                    float bx = 4f * x3, by = 4f * y3;
                    float denom = Math.max(bx * bx + by * by, 1e-6f);
                    float dx = (fx * bx + fy * by) / denom;
                    float dy = (fy * bx - fx * by) / denom;
                    zx = zx - dx + cx; zy = zy - dy + cy;
                    float d = (float) Math.hypot(dx, dy);
                    if (d < minD) minD = d;
                }
                yield clamp01((float) Math.exp(-7.5 * minD));
            }
            case FractalPreset.PAT_STALKS -> {
                float zx = px * 1.05f, zy = py * 1.05f, trap = 10f;
                float cx = -0.7f + 0.06f * (float) Math.sin(t * 0.21);
                float cy =  0.27f + 0.05f * (float) Math.cos(t * 0.17);
                for (int i = 0; i < 18 && (zx * zx + zy * zy) <= 16f; i++) {
                    float nx = zx * zx - zy * zy + cx;
                    zy = 2f * zx * zy + cy;
                    zx = nx;
                    trap = Math.min(trap, Math.min(Math.abs(zx), Math.abs(zy)));
                }
                yield clamp01((float) Math.exp(-13.5 * trap));
            }
            case FractalPreset.PAT_RINGS -> {
                float zx = px, zy = py, trap = 10f;
                float cx = -0.4f + 0.1f * (float) Math.cos(t * 0.19);
                float cy =  0.6f + 0.08f * (float) Math.sin(t * 0.23);
                for (int i = 0; i < 16 && (zx * zx + zy * zy) <= 16f; i++) {
                    float nx = zx * zx - zy * zy + cx;
                    zy = 2f * zx * zy + cy;
                    zx = nx;
                    trap = Math.min(trap, Math.abs((float) Math.hypot(zx, zy) - 0.85f));
                }
                yield clamp01((float) Math.exp(-12.0 * trap));
            }
            case FractalPreset.PAT_IFS_HEX -> {
                float zx = px * 1.3f, zy = py * 1.3f, glow = 0f;
                float c = (float) Math.cos(0.22 + 0.06 * Math.sin(t * 0.3));
                float s = (float) Math.sin(0.22 + 0.06 * Math.sin(t * 0.3));
                for (int i = 0; i < 6; i++) {
                    zx = Math.abs(zx) - 0.42f; zy = Math.abs(zy) - 0.42f;
                    float d = zx * 0.8660254f - zy * 0.5f;
                    if (d < 0f) { zx -= 2f * d * 0.8660254f; zy += 2f * d * 0.5f; }
                    float rx = (zx * c - zy * s) * 1.48f;
                    zy = (zx * s + zy * c) * 1.48f; zx = rx;
                    glow += (float) Math.exp(-10.0 * Math.abs((float) Math.hypot(zx, zy) - 0.55f));
                }
                yield clamp01(glow * 0.32f);
            }
            case FractalPreset.PAT_APOLLONIAN -> {
                float zx = px * 1.25f, zy = py * 1.25f, glow = 0f;
                float ox = 0.08f * (float) Math.sin(t * 0.2), oy = 0.08f * (float) Math.cos(t * 0.17);
                for (int i = 0; i < 7; i++) {
                    zx = 2f * Math.clamp(zx, -1f, 1f) - zx;
                    zy = 2f * Math.clamp(zy, -1f, 1f) - zy;
                    float k = Math.clamp(1f / Math.max(zx * zx + zy * zy, 0.04f), 0.35f, 3f);
                    zx = zx * k + ox; zy = zy * k + oy;
                    glow += (float) Math.exp(-9.0 * Math.abs((float) Math.hypot(zx, zy) - 0.72f));
                }
                yield clamp01(glow * 0.30f);
            }
            case FractalPreset.PAT_KALISET, FractalPreset.PAT_HYPERKALI -> {
                float tight = (id == FractalPreset.PAT_HYPERKALI) ? 0.56f : 0.72f;
                float zx = px, zy = py, acc = 0f;
                float cx = tight + 0.05f * (float) Math.sin(t * 0.18);
                float cy = tight * 0.9f + 0.04f * (float) Math.cos(t * 0.14);
                for (int i = 0; i < 9; i++) {
                    float d = Math.max(zx * zx + zy * zy, 0.008f);
                    zx = Math.abs(zx) / d - cx; zy = Math.abs(zy) / d - cy;
                    if (id == FractalPreset.PAT_HYPERKALI) {
                        float rx = zx * 0.9838f - zy * 0.1790f;
                        zy = zx * 0.1790f + zy * 0.9838f; zx = rx;
                    }
                    acc += (float) Math.exp(-6.0 * Math.abs((float) Math.hypot(zx, zy) - 0.45f));
                }
                yield clamp01(acc * 0.20f);
            }
            default -> { // PAT_FBM (cheap 3-octave value noise warp)
                float qx = fbm(px * 1.4f + t * 0.06f, py * 1.4f);
                float qy = fbm(px * 1.4f + 5.2f, py * 1.4f - t * 0.05f);
                yield clamp01(fbm(px * 1.2f + 1.8f * qx, py * 1.2f + 1.8f * qy) * 1.15f);
            }
        };
    }

    private static float hash(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535f;
    }

    private static float vnoise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        float ux = fx * fx * (3f - 2f * fx), uy = fy * fy * (3f - 2f * fy);
        float a = hash(ix, iy), b = hash(ix + 1, iy);
        float c = hash(ix, iy + 1), d = hash(ix + 1, iy + 1);
        return (a + (b - a) * ux) + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uy;
    }

    private static float fbm(float x, float y) {
        float v = 0f, a = 0.5f;
        for (int i = 0; i < 3; i++) {
            v += a * vnoise(x, y);
            float nx = (x * 0.8f + y * 0.6f) * 2.02f + 1.7f;
            y = (-x * 0.6f + y * 0.8f) * 2.02f + 9.2f;
            x = nx; a *= 0.5f;
        }
        return v;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3f - 2f * t);
    }

    private static float clamp01(float v) { return Math.clamp(v, 0f, 1f); }
    private static int clamp255(float v) { return Math.clamp((int) v, 0, 255); }
}