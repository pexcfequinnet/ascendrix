package org.example.ascendrix.shell.nativebridge;

import org.example.ascendrix.shell.ui.render.CpuFractalWorker;
import org.example.ascendrix.shell.ui.render.FractalPreset;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static java.lang.foreign.ValueLayout.*;
import static org.example.ascendrix.shell.nativebridge.Sdl3Native.*;

public final class FractalBackgroundEngine {
    private static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private static final long GPU_UPDATE_NS = 16_666_667L; // 60 Hz shader update
    private static final float CROSSFADE_SEC = 1.8f;

    // Dynamic resolution scaling relative to physical window size (capped only by driver max texture size)
    private static final float[] GPU_SCALE_LEVELS = { 1.0f, 0.75f, 0.5f, 0.35f };
    private static final int GPU_MIN_TEX_DIM = 240;
    private static final long DRS_WARMUP_NS = 1_000_000_000L;
    private static final long DRS_OVER_BUDGET_HOLD_NS = 600_000_000L;
    private static final long DRS_DOWN_COOLDOWN_NS = 1_500_000_000L;
    private static final long DRS_UP_COOLDOWN_NS = 6_000_000_000L;

    private static final Path APP_DIR = resolveAppDir();
    private static final Path SHADER_CACHE_DIR = resolveCacheDir();

    private enum ShaderTarget { SPIRV, DXBC }

    // Embedded GLSL 450 fallback so a self-running binary never depends on external source files.
    private static final String EMBEDDED_FRACTAL_FRAG = """
            #version 450
            
            layout(location = 0) in vec4 i_colour;
            layout(location = 1) in vec2 i_uv;
            
            layout(set = 2, binding = 0) uniform sampler2D u_dummy;
            
            layout(set = 3, binding = 0) uniform FractalUniforms {
                vec4 u_timeRes; // x=timeSec, y=width, z=height, w=blend(0..1)
                vec4 u_params;  // x=patA, y=patB, z=intensity, w=decolor
                vec4 u_colorA;  // rgb=accentA, w=zoomA
                vec4 u_colorB;  // rgb=accentB, w=zoomB
            };
            
            layout(location = 0) out vec4 o_colour;
            
            float hash21(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }
            
            float vnoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                vec2 u = f * f * (3.0 - 2.0 * f);
                return mix(
                        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
                        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
                        u.y
                );
            }
            
            float fbm2(vec2 p) {
                float v = 0.5 * vnoise(p);
                p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
                return v + 0.25 * vnoise(p);
            }
            
            float fbm3(vec2 p) {
                float v = 0.5 * vnoise(p);
                p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
                v += 0.25 * vnoise(p);
                p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
                return v + 0.125 * vnoise(p);
            }
            
            vec2 cmul(vec2 a, vec2 b) { return vec2(a.x * b.x - a.y * b.y, a.x * b.y + a.y * b.x); }
            vec2 rotV(vec2 v, float a) { float c = cos(a), s = sin(a); return vec2(v.x * c - v.y * s, v.x * s + v.y * c); }
            
            float evalPattern(int id, vec2 p, float t) {
                if (id == 0) { // Classic Julia
                    vec2 z = p * 1.1;
                    vec2 c = vec2(-0.75 + 0.08 * sin(t * 0.31), 0.16 + 0.09 * cos(t * 0.23));
                    float i = 0.0;
                    for (; i < 36.0; i += 1.0) {
                        float x2 = z.x * z.x, y2 = z.y * z.y;
                        if (x2 + y2 > 8.0) break;
                        z = vec2(x2 - y2, 2.0 * z.x * z.y) + c;
                    }
                    float sm = i - log2(max(log2(max(dot(z, z), 2.0)), 1.0));
                    return clamp(sm * (1.0 / 36.0), 0.0, 1.0);
                }
                if (id == 1) { // Phoenix Fractal
                    vec2 z = rotV(p, t * 0.05) * 0.95;
                    vec2 zp = vec2(0.0);
                    vec2 c = vec2(0.5667 + 0.03 * sin(t * 0.22), -0.5 + 0.03 * cos(t * 0.19));
                    float i = 0.0;
                    for (; i < 32.0; i += 1.0) {
                        float x2 = z.x * z.x, y2 = z.y * z.y;
                        if (x2 + y2 > 8.0) break;
                        vec2 zn = vec2(x2 - y2, 2.0 * z.x * z.y) + c - 0.5 * zp;
                        zp = z;
                        z = zn;
                    }
                    return smoothstep(0.0, 1.0, i * (1.0 / 32.0));
                }
                if (id == 2) { // Multibrot z^3 + c (Marathon 2)
                    vec2 z = rotV(p, t * 0.07);
                    vec2 c = vec2(0.45 * cos(t * 0.2), 0.45 * sin(t * 0.2));
                    float i = 0.0;
                    for (; i < 28.0; i += 1.0) {
                        float x2 = z.x * z.x, y2 = z.y * z.y;
                        if (x2 + y2 > 8.0) break;
                        z = vec2(z.x * (x2 - 3.0 * y2), z.y * (3.0 * x2 - y2)) + c;
                    }
                    return pow(clamp(i * (1.0 / 28.0), 1e-4, 1.0), 1.35);
                }
                if (id == 3) { // Burning Ship (Marathon 3)
                    vec2 z = vec2(p.x, -p.y) * 0.9 + vec2(-0.45, -0.5);
                    vec2 c = z + vec2(0.03 * sin(t * 0.25), 0.02 * cos(t * 0.19));
                    float i = 0.0;
                    for (; i < 32.0; i += 1.0) {
                        float x2 = z.x * z.x, y2 = z.y * z.y;
                        if (x2 + y2 > 12.0) break;
                        z = vec2(x2 - y2, 2.0 * abs(z.x * z.y)) + c;
                    }
                    return pow(clamp(i * (1.0 / 32.0), 1e-4, 1.0), 1.65);
                }
                if (id == 4) { // Newton z^3 - 1 (Master 1, Master Extra 1)
                    vec2 z = rotV(p, t * 0.08) * 1.15;
                    float acc = 0.0;
                    for (int i = 0; i < 18; i++) {
                        float x2 = z.x * z.x, y2 = z.y * z.y;
                        vec2 z2 = vec2(x2 - y2, 2.0 * z.x * z.y);
                        float r2 = x2 + y2;
                        vec2 invZ2 = vec2(z2.x, -z2.y) / max(r2 * r2, 1e-6);
                        vec2 d = (z - invZ2) * (1.0 / 3.0);
                        z -= d;
                        acc += exp(-12.0 * length(d));
                        if (acc >= 14.0) break;
                    }
                    return pow(clamp(1.0 - acc * (1.0 / 14.0), 0.0001, 1.0), 1.45);
                }
                if (id == 5) { // Nova z^4 - 1 + c (Master 2, Master Extra 2)
                    vec2 z = rotV(p, -t * 0.09);
                    vec2 c = vec2(0.18 * sin(t * 0.27), 0.18 * cos(t * 0.21));
                    float minD2 = 100.0;
                    for (int i = 0; i < 18; i++) {
                        vec2 z2 = cmul(z, z);
                        vec2 z3 = cmul(z2, z);
                        vec2 invZ3 = vec2(z3.x, -z3.y) / max(dot(z3, z3), 1e-6);
                        vec2 stepZ = (z - invZ3) * 0.25;
                        z = z - stepZ + c;
                        minD2 = min(minD2, dot(stepZ, stepZ));
                    }
                    return clamp(exp(-7.5 * sqrt(minD2)), 0.0, 1.0);
                }
                if (id == 6) { // Orbit Trap: Pickover Stalks (Master 3, Master Extra 3)
                    vec2 z = p * 1.05;
                    vec2 c = vec2(-0.7 + 0.06 * sin(t * 0.21), 0.27 + 0.05 * cos(t * 0.17));
                    float trap = 10.0;
                    for (int i = 0; i < 24; i++) {
                        z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
                        trap = min(trap, min(abs(z.x), abs(z.y)));
                        if (dot(z, z) > 16.0) break;
                    }
                    return clamp(exp(-13.5 * trap), 0.0, 1.0);
                }
                if (id == 7) { // Orbit Trap: Concentric Rings (Master 4 / Roll, Master Extra 4 / Roll)
                    vec2 z = rotV(p, t * 0.06);
                    vec2 c = vec2(-0.4 + 0.1 * cos(t * 0.19), 0.6 + 0.08 * sin(t * 0.23));
                    float trap = 10.0;
                    for (int i = 0; i < 22; i++) {
                        z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
                        trap = min(trap, abs(length(z) - 0.85));
                        if (dot(z, z) > 16.0) break;
                    }
                    return clamp(exp(-12.0 * trap), 0.0, 1.0);
                }
                if (id == 8) { // Geometric IFS (Hex/Triangle fold)
                    vec2 z = rotV(p, t * 0.05) * 1.3;
                    vec2 n = vec2(0.8660254, -0.5);
                    float a = 0.22 + 0.06 * sin(t * 0.3);
                    float rc = cos(a) * 1.48, rs = sin(a) * 1.48;
                    float glow = 0.0;
                    for (int i = 0; i < 8; i++) {
                        z = abs(z) - 0.42;
                        z -= (2.0 * min(dot(z, n), 0.0)) * n;
                        z = vec2(z.x * rc - z.y * rs, z.x * rs + z.y * rc);
                        glow += exp(-10.0 * abs(length(z) - 0.55));
                    }
                    return clamp(glow * 0.28, 0.0, 1.0);
                }
                if (id == 9) { // Apollonian Circle Inversion
                    vec2 z = rotV(p, t * 0.04) * 1.25;
                    vec2 shift = vec2(0.08 * sin(t * 0.2), 0.08 * cos(t * 0.17));
                    float glow = 0.0;
                    for (int i = 0; i < 9; i++) {
                        z = 2.0 * clamp(z, -1.0, 1.0) - z;
                        float r2 = max(dot(z, z), 0.04);
                        z = z * clamp(1.0 / r2, 0.35, 3.0) + shift;
                        glow += exp(-9.0 * abs(length(z) - 0.72));
                    }
                    return clamp(glow * 0.26, 0.0, 1.0);
                }
                if (id == 10 || id == 11) { // Kaliset (10) & Hyper-Fold Kaliset (11)
                    const float c18 = 0.98384369, s18 = 0.17902957;
                    float tight = (id == 11) ? 0.56 : 0.72;
                    vec2 z = rotV(p, t * 0.04);
                    vec2 c = vec2(tight + 0.05 * sin(t * 0.18), tight * 0.9 + 0.04 * cos(t * 0.14));
                    float acc = 0.0;
                    for (int i = 0; i < 12; i++) {
                        z = abs(z) * (1.0 / max(dot(z, z), 0.008)) - c;
                        if (id == 11) z = vec2(z.x * c18 - z.y * s18, z.x * s18 + z.y * c18);
                        acc += exp(-6.0 * abs(length(z) - 0.45));
                    }
                    return clamp(acc * 0.16, 0.0, 1.0);
                }
                // 12: Domain-Warped fBM
                vec2 q = vec2(fbm2(p * 1.4 + vec2(t * 0.06, 0.0)), fbm2(p * 1.4 + vec2(5.2, -t * 0.05)));
                return clamp(fbm3(p * 1.2 + 1.8 * q) * 1.15, 0.0, 1.0);
            }
            
            void main() {
                vec2 uv = i_uv;
                float aspect = u_timeRes.y / max(u_timeRes.z, 1.0);
                vec2 p = (uv * 2.0 - 1.0) * vec2(aspect, 1.0);
            
                float t = u_timeRes.x;
                float blend = clamp(u_timeRes.w, 0.0, 1.0);
                int patA = int(u_params.x + 0.5);
                int patB = int(u_params.y + 0.5);
            
                float val;
                if (blend <= 0.001) {
                    val = evalPattern(patA, p * u_colorA.w, t);
                } else if (blend >= 0.999) {
                    val = evalPattern(patB, p * u_colorB.w, t);
                } else if (patA == patB && abs(u_colorA.w - u_colorB.w) < 0.001) {
                    val = evalPattern(patA, p * u_colorA.w, t);
                } else {
                    float vA = evalPattern(patA, p * u_colorA.w, t);
                    float vB = evalPattern(patB, p * u_colorB.w, t);
                    val = mix(vA, vB, blend);
                }
            
                float edge = clamp(fwidth(val), 0.0, 0.35);
                val = clamp(val + (val - 0.25) * edge * 0.55, 0.0, 1.0);
            
                vec3 accent = mix(u_colorA.rgb, u_colorB.rgb, blend);
                float lum = dot(accent, vec3(0.299, 0.587, 0.114));
                accent = mix(accent, vec3(lum * 1.15), clamp(u_params.w, 0.0, 1.0));
            
                float vigMul = 1.0 - 0.55 * smoothstep(0.25, 1.65, length(p * vec2(0.75, 1.0)));
                vec3 base = vec3(0.043, 0.055, 0.078); // #0B0E14
                vec3 col = base + accent * (val * 0.30 * u_params.z) * vigMul;
            
                vec4 tex = texture(u_dummy, uv);
                o_colour = vec4(col, 1.0) * tex * i_colour;
            }
            """;

    private final MemorySegment renderer;
    private final MemorySegment uniformBuf; // 64 bytes (4 x float4)
    private final MemorySegment uploadBuf;  // Reusable off-heap buffer for Path 2

    // Path 1 (SDL_GPU 3.4+ shader)
    private final boolean gpuMode;
    private MemorySegment gpuDevice = MemorySegment.NULL;
    private MemorySegment gpuShader = MemorySegment.NULL;
    private MemorySegment gpuRenderState = MemorySegment.NULL;
    private MemorySegment gpuTargetTex = MemorySegment.NULL;
    private MemorySegment dummyWhiteTex = MemorySegment.NULL;
    private int gpuTexW = 0;
    private int gpuTexH = 0;
    private boolean hasGpuFrame = false;

    // DRS state
    private int gpuMaxTexDim = 0; // 0 = unreported by driver (no artificial cap)
    private int gpuScaleIdx = 0;  // starts at native 1.0x
    private float smoothedFrameMs = 0f;
    private long drsWarmupUntilNs = 0L;
    private long lastDrsChangeNs = 0L;
    private long overBudgetNs = 0L;
    private long underBudgetNs = 0L;
    private int lastPhysW = 0;
    private int lastPhysH = 0;

    // Path 2 (CPU fallback streaming texture)
    private CpuFractalWorker cpuWorker;
    private MemorySegment cpuTex = MemorySegment.NULL;
    private int cpuTexW = 0;
    private int cpuTexH = 0;

    // Shared animation / crossfade state
    private float simTimeSec = 0f;
    private long lastNs = 0L;
    private long lastGpuUpdateNs = 0L;
    private FractalPreset fromPreset;
    private FractalPreset toPreset;
    private float blend = 1.0f;
    private float currentDecolor = 0f;
    private float currentIntensity = 0.5f;

    public FractalBackgroundEngine(MemorySegment renderer, Arena hostArena, boolean allowGpuShader) {
        this.renderer = renderer;
        this.uniformBuf = hostArena.allocate(64, 16);
        this.uploadBuf = hostArena.allocate(CpuFractalWorker.MAX_UPLOAD_BYTES, 16);

        FractalPreset initial = FractalPreset.resolve(null, 0, 0, 0, 0, false, false, false);
        this.fromPreset = initial;
        this.toPreset = initial;

        this.gpuMode = allowGpuShader && hasGpuRenderStateApi() && tryInitGpuPath();

        String activeRenderer = describeActiveRenderer(renderer);
        if (!this.gpuMode) {
            this.cpuWorker = new CpuFractalWorker();
            this.cpuWorker.start();
            System.out.println("[FractalBG] Mode: ASYNC_CPU_STREAM | Renderer: " + activeRenderer);
        } else {
            String capLabel = (this.gpuMaxTexDim > 0)
                    ? (this.gpuMaxTexDim + "px driver max")
                    : "window native";
            System.out.println("[FractalBG] Mode: GPU_SHADER (dynamic DRS, " + capLabel
                    + " @ 60Hz) | Renderer: " + activeRenderer);
        }
    }

    private boolean tryInitGpuPath() {
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment dev = (MemorySegment) SDL_GetGPURendererDevice.invokeExact(renderer);
            if (isNull(dev)) return false;

            int supportedFormats = (int) SDL_GetGPUShaderFormats.invokeExact(dev);
            int chosenFormat = 0;
            byte[] code = null;

            if ((supportedFormats & SDL_GPU_SHADERFORMAT_SPIRV) != 0) {
                code = loadOrCompileShader(
                        "shaders/fractal.frag",
                        "shaders/fractal.frag.spv",
                        "fractal.frag",
                        "fractal.frag.spv",
                        EMBEDDED_FRACTAL_FRAG,
                        ShaderTarget.SPIRV
                );
                chosenFormat = SDL_GPU_SHADERFORMAT_SPIRV;
            }
            if (code == null && (supportedFormats & SDL_GPU_SHADERFORMAT_DXBC) != 0) {
                code = loadOrCompileShader(
                        "shaders/fractal.hlsl",
                        "shaders/fractal.frag.dxbc",
                        "fractal.hlsl",
                        "fractal.frag.dxbc",
                        null,
                        ShaderTarget.DXBC
                );
                chosenFormat = SDL_GPU_SHADERFORMAT_DXBC;
            }
            if (code == null) {
                System.err.println("[FractalBG] No usable shader binary (and auto-compile unavailable); falling back to Async CPU.");
                return false;
            }

            MemorySegment codeSeg = scratch.allocateFrom(JAVA_BYTE, code);
            MemorySegment entry = scratch.allocateFrom("main", StandardCharsets.UTF_8);

            MemorySegment shaderInfo = scratch.allocate(SDL_GPU_SHADER_CREATE_INFO_LAYOUT);
            shaderInfo.set(JAVA_LONG, 0, code.length);
            shaderInfo.set(ADDRESS,   8, codeSeg);
            shaderInfo.set(ADDRESS,  16, entry);
            shaderInfo.set(JAVA_INT, 24, chosenFormat);
            shaderInfo.set(JAVA_INT, 28, SDL_GPU_SHADERSTAGE_FRAGMENT);
            shaderInfo.set(JAVA_INT, 32, 1); // num_samplers (dummy texture at set 2 / space2)
            shaderInfo.set(JAVA_INT, 36, 0);
            shaderInfo.set(JAVA_INT, 40, 0);
            shaderInfo.set(JAVA_INT, 44, 1); // num_uniform_buffers (slot 0 at set 3 / space3)
            shaderInfo.set(JAVA_INT, 48, 0);

            MemorySegment shader = (MemorySegment) SDL_CreateGPUShader.invokeExact(dev, shaderInfo);
            if (isNull(shader)) {
                System.err.println("[FractalBG] SDL_CreateGPUShader failed: " + lastError());
                return false;
            }

            MemorySegment stateInfo = scratch.allocate(SDL_GPU_RENDER_STATE_CREATE_INFO_LAYOUT);
            stateInfo.fill((byte) 0);
            stateInfo.set(ADDRESS, 0, shader);

            MemorySegment state = (MemorySegment) SDL_CreateGPURenderState.invokeExact(renderer, stateInfo);
            if (isNull(state)) {
                System.err.println("[FractalBG] SDL_CreateGPURenderState failed: " + lastError());
                SDL_ReleaseGPUShader.invokeExact(dev, shader);
                return false;
            }

            MemorySegment white = (MemorySegment) SDL_CreateTexture.invokeExact(
                    renderer, SDL_PIXELFORMAT_RGBA8888, SDL_TEXTUREACCESS_STATIC, 1, 1);
            if (isNull(white)) {
                SDL_DestroyGPURenderState.invokeExact(state);
                SDL_ReleaseGPUShader.invokeExact(dev, shader);
                return false;
            }

            boolean _ = (boolean) SDL_SetTextureBlendMode.invokeExact(white, SDL_BLENDMODE_NONE);
            MemorySegment whitePx = scratch.allocateFrom(JAVA_INT, 0xFFFFFFFF);
            boolean _ = (boolean) SDL_UpdateTexture.invokeExact(white, MemorySegment.NULL, whitePx, 4);

            this.gpuMaxTexDim = queryMaxTextureSize(renderer, scratch);
            this.gpuDevice = dev;
            this.gpuShader = shader;
            this.gpuRenderState = state;
            this.dummyWhiteTex = white;
            return true;
        } catch (Throwable t) {
            System.err.println("[FractalBG] GPU shader init failed (" + t.getMessage() + "), falling back.");
            return false;
        }
    }

    private boolean recreateGpuTarget(int targetW, int targetH) throws Throwable {
        MemorySegment newTarget = (MemorySegment) SDL_CreateTexture.invokeExact(
                renderer, SDL_PIXELFORMAT_RGBA8888, SDL_TEXTUREACCESS_TARGET, targetW, targetH);
        if (isNull(newTarget)) {
            System.err.println("[FractalBG] Failed to create GPU target (" + targetW + "x" + targetH + "): " + lastError());
            return false;
        }

        boolean _ = (boolean) SDL_SetTextureScaleMode.invokeExact(newTarget, SDL_SCALEMODE_LINEAR);
        boolean _ = (boolean) SDL_SetTextureBlendMode.invokeExact(newTarget, SDL_BLENDMODE_NONE);

        boolean firstCreate = isNull(gpuTargetTex);
        if (!firstCreate) {
            SDL_DestroyTexture.invokeExact(gpuTargetTex);
        }
        gpuTargetTex = newTarget;
        gpuTexW = targetW;
        gpuTexH = targetH;

        if (firstCreate) {
            System.out.println("[FractalBG] GPU target initialized: " + targetW + "x" + targetH);
        }
        return true;
    }

    public void render(FractalPreset targetPreset, float physW, float physH) {
        render(targetPreset, physW, physH, 0f);
    }

    public void render(FractalPreset targetPreset, float physW, float physH, float targetBudgetMs) {
        long now = System.nanoTime();
        boolean firstFrame = (lastNs == 0L);
        long rawFrameNs = firstFrame ? 0L : Math.max(0L, now - lastNs);
        float rawDtSec = rawFrameNs / 1_000_000_000f;
        float dt = firstFrame ? 0.016f : Math.min(rawDtSec, 0.1f);
        lastNs = now;

        if (targetPreset != null && (targetPreset.patternId() != toPreset.patternId()
                || Math.abs(targetPreset.r() - toPreset.r()) > 0.01f
                || Math.abs(targetPreset.g() - toPreset.g()) > 0.01f
                || Math.abs(targetPreset.b() - toPreset.b()) > 0.01f)) {
            fromPreset = toPreset;
            toPreset = targetPreset;
            blend = 0.0f;
        } else if (targetPreset != null) {
            toPreset = targetPreset;
        }

        if (blend < 1.0f) blend = Math.min(1.0f, blend + dt / CROSSFADE_SEC);
        float smoothBlend = blend * blend * (3f - 2f * blend);
        simTimeSec += dt * toPreset.speed();
        currentDecolor += (toPreset.decolor() - currentDecolor) * Math.clamp(dt * 2.5f, 0f, 1f);
        currentIntensity += (toPreset.intensity() - currentIntensity) * Math.clamp(dt * 2.0f, 0f, 1f);

        if (gpuMode) {
            renderGpuPath(now, firstFrame, rawFrameNs, rawDtSec * 1000f, targetBudgetMs, smoothBlend, physW, physH);
        } else {
            renderCpuPath(smoothBlend);
        }
    }

    private void updateGpuScale(long nowNs, boolean firstFrame, long rawFrameNs,
                                float rawDtMs, float targetBudgetMs, int physW, int physH) {
        if (firstFrame || physW != lastPhysW || physH != lastPhysH) {
            lastPhysW = physW;
            lastPhysH = physH;
            drsWarmupUntilNs = nowNs + DRS_WARMUP_NS;
            overBudgetNs = 0L;
            underBudgetNs = 0L;
            smoothedFrameMs = 0f;
            return;
        }
        if (nowNs < drsWarmupUntilNs || rawDtMs > 50f) return;

        float budget = (targetBudgetMs > 0f) ? targetBudgetMs : 16.67f;
        float downThreshold = Math.max(budget * 1.35f, budget + 0.5f);
        float upThreshold = budget * 1.08f;

        float alpha = Math.clamp(rawDtMs / 250f, 0f, 1f);
        smoothedFrameMs = (smoothedFrameMs == 0f)
                ? rawDtMs
                : smoothedFrameMs + (rawDtMs - smoothedFrameMs) * alpha;

        if (smoothedFrameMs > downThreshold) {
            overBudgetNs += rawFrameNs;
            underBudgetNs = 0L;
            if (gpuScaleIdx < GPU_SCALE_LEVELS.length - 1
                    && overBudgetNs >= DRS_OVER_BUDGET_HOLD_NS
                    && (nowNs - lastDrsChangeNs) >= DRS_DOWN_COOLDOWN_NS) {
                gpuScaleIdx++;
                lastDrsChangeNs = nowNs;
                overBudgetNs = 0L;
                smoothedFrameMs = 0f;
                System.out.println("[FractalBG] DRS down -> " + GPU_SCALE_LEVELS[gpuScaleIdx]
                        + "x (trigger " + String.format(Locale.ROOT, "%.1f", downThreshold) + " ms)");
            }
        } else if (smoothedFrameMs <= upThreshold) {
            underBudgetNs += rawFrameNs;
            overBudgetNs = 0L;
            if (gpuScaleIdx > 0
                    && underBudgetNs >= DRS_UP_COOLDOWN_NS
                    && (nowNs - lastDrsChangeNs) >= DRS_UP_COOLDOWN_NS) {
                gpuScaleIdx--;
                lastDrsChangeNs = nowNs;
                underBudgetNs = 0L;
                smoothedFrameMs = 0f;
                drsWarmupUntilNs = nowNs + DRS_WARMUP_NS;
                System.out.println("[FractalBG] DRS up -> " + GPU_SCALE_LEVELS[gpuScaleIdx] + "x");
            }
        } else {
            overBudgetNs = Math.max(0L, overBudgetNs - rawFrameNs / 2);
            underBudgetNs = 0L;
        }
    }

    private void renderGpuPath(long nowNs, boolean firstFrame, long rawFrameNs,
                               float rawDtMs, float targetBudgetMs, float smoothBlend,
                               float physW, float physH) {
        try {
            float safePhysW = Math.max(1f, physW);
            float safePhysH = Math.max(1f, physH);
            updateGpuScale(nowNs, firstFrame, rawFrameNs, rawDtMs, targetBudgetMs,
                    Math.round(safePhysW), Math.round(safePhysH));

            float maxCapScale = (gpuMaxTexDim > 0)
                    ? Math.min(1f, Math.min(gpuMaxTexDim / safePhysW, gpuMaxTexDim / safePhysH))
                    : 1f;
            float appliedScale = Math.min(GPU_SCALE_LEVELS[gpuScaleIdx], maxCapScale);
            if (safePhysW >= GPU_MIN_TEX_DIM && safePhysH >= GPU_MIN_TEX_DIM) {
                float minFloorScale = Math.max(GPU_MIN_TEX_DIM / safePhysW, GPU_MIN_TEX_DIM / safePhysH);
                appliedScale = Math.clamp(appliedScale, minFloorScale, maxCapScale);
            }

            int rawW = Math.round(safePhysW * appliedScale);
            int rawH = Math.round(safePhysH * appliedScale);
            int targetW = Math.max(1, (appliedScale < 1f && rawW >= 8) ? ((rawW + 4) & ~7) : rawW);
            int targetH = Math.max(1, (appliedScale < 1f && rawH >= 8) ? ((rawH + 4) & ~7) : rawH);
            if (gpuMaxTexDim > 0) {
                targetW = Math.min(targetW, gpuMaxTexDim);
                targetH = Math.min(targetH, gpuMaxTexDim);
            }

            boolean needResize = isNull(gpuTargetTex) || targetW != gpuTexW || targetH != gpuTexH;
            boolean needUpdate = !hasGpuFrame || (nowNs - lastGpuUpdateNs) >= GPU_UPDATE_NS;

            if (needUpdate) {
                if (needResize && !recreateGpuTarget(targetW, targetH)) {
                    lastGpuUpdateNs = nowNs; // avoid retrying target creation every frame
                    if (!isNull(gpuTargetTex)) {
                        boolean _ = (boolean) SDL_RenderTexture.invokeExact(
                                renderer, gpuTargetTex, MemorySegment.NULL, MemorySegment.NULL);
                    }
                    return;
                }

                hasGpuFrame = true;
                lastGpuUpdateNs = nowNs;

                uniformBuf.set(JAVA_FLOAT,  0, simTimeSec);
                uniformBuf.set(JAVA_FLOAT,  4, (float) gpuTexW);
                uniformBuf.set(JAVA_FLOAT,  8, (float) gpuTexH);
                uniformBuf.set(JAVA_FLOAT, 12, smoothBlend);
                uniformBuf.set(JAVA_FLOAT, 16, (float) fromPreset.patternId());
                uniformBuf.set(JAVA_FLOAT, 20, (float) toPreset.patternId());
                uniformBuf.set(JAVA_FLOAT, 24, currentIntensity);
                uniformBuf.set(JAVA_FLOAT, 28, currentDecolor);
                uniformBuf.set(JAVA_FLOAT, 32, fromPreset.r());
                uniformBuf.set(JAVA_FLOAT, 36, fromPreset.g());
                uniformBuf.set(JAVA_FLOAT, 40, fromPreset.b());
                uniformBuf.set(JAVA_FLOAT, 44, fromPreset.zoom());
                uniformBuf.set(JAVA_FLOAT, 48, toPreset.r());
                uniformBuf.set(JAVA_FLOAT, 52, toPreset.g());
                uniformBuf.set(JAVA_FLOAT, 56, toPreset.b());
                uniformBuf.set(JAVA_FLOAT, 60, toPreset.zoom());

                boolean _ = (boolean) SDL_SetRenderTarget.invokeExact(renderer, gpuTargetTex);
                boolean _ = (boolean) SDL_SetGPURenderStateFragmentUniforms.invokeExact(
                        gpuRenderState, 0, uniformBuf, 64);
                boolean _ = (boolean) SDL_SetGPURenderState.invokeExact(renderer, gpuRenderState);
                boolean _ = (boolean) SDL_RenderTexture.invokeExact(
                        renderer, dummyWhiteTex, MemorySegment.NULL, MemorySegment.NULL);
                boolean _ = (boolean) SDL_SetGPURenderState.invokeExact(renderer, MemorySegment.NULL);
                boolean _ = (boolean) SDL_SetRenderTarget.invokeExact(renderer, MemorySegment.NULL);
            }

            if (!isNull(gpuTargetTex)) {
                boolean _ = (boolean) SDL_RenderTexture.invokeExact(
                        renderer, gpuTargetTex, MemorySegment.NULL, MemorySegment.NULL);
            }
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private void renderCpuPath(float smoothBlend) {
        cpuWorker.submit(new CpuFractalWorker.FrameParams(
                simTimeSec,
                fromPreset.patternId(), toPreset.patternId(), smoothBlend,
                fromPreset.r(), fromPreset.g(), fromPreset.b(), fromPreset.zoom(),
                toPreset.r(), toPreset.g(), toPreset.b(), toPreset.zoom(),
                currentIntensity, currentDecolor
        ));

        try {
            CpuFractalWorker.ReadyFrame frame = cpuWorker.pollReadyFrame();
            if (frame != null) {
                if (isNull(cpuTex) || cpuTexW != frame.width() || cpuTexH != frame.height()) {
                    if (!isNull(cpuTex)) SDL_DestroyTexture.invokeExact(cpuTex);
                    cpuTex = (MemorySegment) SDL_CreateTexture.invokeExact(
                            renderer, SDL_PIXELFORMAT_RGBA8888, SDL_TEXTUREACCESS_STREAMING,
                            frame.width(), frame.height());
                    cpuTexW = frame.width();
                    cpuTexH = frame.height();
                    boolean _ = (boolean) SDL_SetTextureScaleMode.invokeExact(cpuTex, SDL_SCALEMODE_LINEAR);
                    boolean _ = (boolean) SDL_SetTextureBlendMode.invokeExact(cpuTex, SDL_BLENDMODE_NONE);
                }
                MemorySegment.copy(frame.pixels(), 0, uploadBuf, JAVA_INT, 0, frame.pixels().length);
                boolean _ = (boolean) SDL_UpdateTexture.invokeExact(
                        cpuTex, MemorySegment.NULL, uploadBuf, frame.width() * 4);
            }

            if (!isNull(cpuTex)) {
                boolean _ = (boolean) SDL_RenderTexture.invokeExact(
                        renderer, cpuTex, MemorySegment.NULL, MemorySegment.NULL);
            }
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    public void destroy() {
        if (cpuWorker != null) cpuWorker.stop();
        try {
            if (!isNull(cpuTex)) SDL_DestroyTexture.invokeExact(cpuTex);
            if (!isNull(gpuTargetTex)) SDL_DestroyTexture.invokeExact(gpuTargetTex);
            if (!isNull(dummyWhiteTex)) SDL_DestroyTexture.invokeExact(dummyWhiteTex);
            if (!isNull(gpuRenderState)) SDL_DestroyGPURenderState.invokeExact(gpuRenderState);
            if (!isNull(gpuShader) && !isNull(gpuDevice)) {
                SDL_ReleaseGPUShader.invokeExact(gpuDevice, gpuShader);
            }
        } catch (Throwable _) {
        } finally {
            cpuTex = MemorySegment.NULL;
            gpuDevice = MemorySegment.NULL;
            gpuTargetTex = MemorySegment.NULL;
            dummyWhiteTex = MemorySegment.NULL;
            gpuRenderState = MemorySegment.NULL;
            gpuShader = MemorySegment.NULL;
            gpuTexW = 0;
            gpuTexH = 0;
            hasGpuFrame = false;
            lastGpuUpdateNs = 0L;
            gpuMaxTexDim = 0;
            gpuScaleIdx = 0;
            smoothedFrameMs = 0f;
            drsWarmupUntilNs = 0L;
            lastDrsChangeNs = 0L;
            overBudgetNs = 0L;
            underBudgetNs = 0L;
            lastPhysW = 0;
            lastPhysH = 0;
        }
    }

    private static boolean isNull(MemorySegment seg) {
        return seg.address() == 0L;
    }

    private static String describeActiveRenderer(MemorySegment renderer) {
        String rendererName = "unknown";
        String gpuDriver = null;
        try {
            MemorySegment rPtr = (MemorySegment) SDL_GetRendererName.invokeExact(renderer);
            if (!isNull(rPtr)) {
                rendererName = rPtr.reinterpret(256).getString(0);
            }
            if (SDL_GetGPURendererDevice != null && SDL_GetGPUDeviceDriver != null) {
                MemorySegment dev = (MemorySegment) SDL_GetGPURendererDevice.invokeExact(renderer);
                if (!isNull(dev)) {
                    MemorySegment dPtr = (MemorySegment) SDL_GetGPUDeviceDriver.invokeExact(dev);
                    if (!isNull(dPtr)) {
                        gpuDriver = dPtr.reinterpret(256).getString(0);
                    }
                }
            }
        } catch (Throwable _) {
        }
        return (gpuDriver != null && !gpuDriver.isBlank())
                ? rendererName + " (" + gpuDriver + ")"
                : rendererName;
    }

    private static byte[] loadOrCompileShader(String sourceResource,
                                              String binResource,
                                              String srcFileName,
                                              String binFileName,
                                              String embeddedSource,
                                              ShaderTarget target) {
        byte[] diskSource = loadSidecarOrDev(sourceResource);
        byte[] precompiled = loadSidecarOrResource(binResource);

        if (precompiled != null && diskSource == null) {
            return precompiled;
        }

        byte[] sourceBytes = (diskSource != null) ? diskSource : loadResourceOnly(sourceResource);
        if (sourceBytes == null && embeddedSource != null) {
            sourceBytes = embeddedSource.getBytes(StandardCharsets.UTF_8);
        }
        if (sourceBytes == null) {
            return precompiled;
        }

        if (SHADER_CACHE_DIR != null) {
            try {
                Files.createDirectories(SHADER_CACHE_DIR);
                Path cachedSrc = SHADER_CACHE_DIR.resolve(srcFileName);
                Path cachedBin = SHADER_CACHE_DIR.resolve(binFileName);
                Path cachedHash = SHADER_CACHE_DIR.resolve(binFileName + ".sha256");

                String srcHash = sha256Hex(sourceBytes);
                if (Files.isRegularFile(cachedBin) && Files.size(cachedBin) > 0 && Files.isRegularFile(cachedHash)) {
                    String savedHash = Files.readString(cachedHash, StandardCharsets.UTF_8).trim();
                    if (srcHash.equals(savedHash)) {
                        return Files.readAllBytes(cachedBin);
                    }
                }

                Files.write(cachedSrc, sourceBytes);
                boolean ok = switch (target) {
                    case SPIRV -> compileToSpirv(cachedSrc, cachedBin);
                    case DXBC -> compileToDxbc(cachedSrc, cachedBin);
                };
                if (ok && Files.isRegularFile(cachedBin) && Files.size(cachedBin) > 0) {
                    Files.writeString(cachedHash, srcHash, StandardCharsets.UTF_8);
                    System.out.println("[FractalBG] Auto-compiled shader: " + cachedBin);
                    return Files.readAllBytes(cachedBin);
                }
            } catch (IOException e) {
                System.err.println("[FractalBG] Shader cache/compile I/O error: " + e.getMessage());
            }
        }

        return precompiled;
    }

    private static boolean compileToSpirv(Path src, Path out) {
        List<List<String>> candidates = List.of(
                List.of("glslc", "-fshader-stage=fragment", src.toString(), "-o", out.toString()),
                List.of("glslangValidator", "-V", "-S", "frag", src.toString(), "-o", out.toString()),
                List.of("glslang", "-V", "-S", "frag", src.toString(), "-o", out.toString())
        );
        for (List<String> cmd : candidates) {
            if (runCompiler(cmd, out)) return true;
        }
        System.err.println("[FractalBG] No SPIR-V compiler found (install `shaderc` or `glslang`, or ship fractal.frag.spv in shaders/).");
        return false;
    }

    private static boolean compileToDxbc(Path src, Path out) {
        if (!IS_WINDOWS) return false;
        List<String> compilers = new ArrayList<>();
        compilers.add("fxc");
        findWindowsSdkFxc().ifPresent(p -> compilers.add(p.toString()));

        for (String exe : compilers) {
            List<String> cmd = List.of(exe, "/T", "ps_5_1", "/E", "main", "/O3", "/Fo", out.toString(), src.toString());
            if (runCompiler(cmd, out)) return true;
        }
        System.err.println("[FractalBG] No DXBC compiler (`fxc.exe`) found (ship fractal.frag.dxbc in shaders/).");
        return false;
    }

    private static Optional<Path> findWindowsSdkFxc() {
        Path kitsBin = Path.of("C:\\Program Files (x86)\\Windows Kits\\10\\bin");
        if (!Files.isDirectory(kitsBin)) return Optional.empty();
        try (Stream<Path> dirs = Files.list(kitsBin)) {
            return dirs
                    .filter(Files::isDirectory)
                    .map(Path::getFileName)
                    .filter(name -> name != null && name.toString().startsWith("10."))
                    .sorted(Comparator.comparing(Path::toString, Comparator.reverseOrder()))
                    .map(ver -> kitsBin.resolve(ver).resolve("x64").resolve("fxc.exe"))
                    .filter(Files::isRegularFile)
                    .findFirst();
        } catch (IOException _) {
            return Optional.empty();
        }
    }

    private static boolean runCompiler(List<String> command, Path out) {
        Path logFile = null;
        try {
            Files.deleteIfExists(out);
            logFile = Files.createTempFile("ascendrix-shader-", ".log");
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            pb.redirectOutput(logFile.toFile());
            Process p = pb.start();
            boolean finished = p.waitFor(15, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                System.err.println("[FractalBG] Shader compiler timed out: " + command.getFirst());
                return false;
            }
            if (p.exitValue() == 0 && Files.isRegularFile(out) && Files.size(out) > 0) {
                return true;
            }
            String output = Files.readString(logFile, StandardCharsets.UTF_8).trim();
            System.err.println("[FractalBG] " + command.getFirst() + " failed (exit " + p.exitValue() + "): " + output);
            Files.deleteIfExists(out);
            return false;
        } catch (IOException _) {
            return false;
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (logFile != null) {
                try {
                    Files.deleteIfExists(logFile);
                } catch (IOException _) {
                }
            }
        }
    }

    private static Path resolveAppDir() {
        try {
            Optional<String> cmdOpt = ProcessHandle.current().info().command();
            if (cmdOpt.isPresent()) {
                Path cmdPath = Path.of(cmdOpt.get()).toRealPath();
                String exe = cmdPath.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!exe.equals("java") && !exe.equals("java.exe")) {
                    Path parent = cmdPath.getParent();
                    if (parent != null) return parent;
                }
            }
        } catch (Exception _) {
        }
        try {
            CodeSource cs = FractalBackgroundEngine.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                Path loc = Path.of(cs.getLocation().toURI());
                if (Files.isRegularFile(loc) && loc.getParent() != null) {
                    return loc.getParent();
                }
            }
        } catch (Exception _) {
        }
        return Path.of("").toAbsolutePath();
    }

    private static Path resolveCacheDir() {
        List<Path> candidates = new ArrayList<>();
        candidates.add(FractalBackgroundEngine.APP_DIR.resolve("data").resolve("shader-cache"));

        if (IS_WINDOWS) {
            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData != null && !localAppData.isBlank()) {
                candidates.add(Path.of(localAppData, "Ascendrix", "shader-cache"));
            }
        } else {
            String xdgCache = System.getenv("XDG_CACHE_HOME");
            if (xdgCache != null && !xdgCache.isBlank()) {
                candidates.add(Path.of(xdgCache, "ascendrix", "shader-cache"));
            } else {
                String home = System.getProperty("user.home");
                if (home != null && !home.isBlank()) {
                    candidates.add(Path.of(home, ".cache", "ascendrix", "shader-cache"));
                }
            }
        }

        String tmp = System.getProperty("java.io.tmpdir");
        if (tmp != null && !tmp.isBlank()) {
            candidates.add(Path.of(tmp, "ascendrix-shader-cache"));
        }

        for (Path dir : candidates) {
            if (isWritableDir(dir)) return dir;
        }
        return null;
    }

    private static int queryMaxTextureSize(MemorySegment renderer, Arena scratch) {
        if (SDL_GetRendererProperties == null || SDL_GetNumberProperty == null) return 0;
        try {
            int props = (int) SDL_GetRendererProperties.invokeExact(renderer);
            if (props == 0) return 0;
            MemorySegment key = scratch.allocateFrom(
                    SDL_PROP_RENDERER_MAX_TEXTURE_SIZE_NUMBER, StandardCharsets.UTF_8);
            long maxDim = (long) SDL_GetNumberProperty.invokeExact(props, key, 0L);
            return (maxDim > 0L) ? (int) Math.min(maxDim, Integer.MAX_VALUE) : 0;
        } catch (Throwable _) {
            return 0;
        }
    }

    private static boolean isWritableDir(Path dir) {
        try {
            Files.createDirectories(dir);
            Path probe = Files.createTempFile(dir, ".write-probe-", ".tmp");
            Files.deleteIfExists(probe);
            return true;
        } catch (IOException | SecurityException _) {
            return false;
        }
    }

    private static byte[] loadSidecarOrDev(String relPath) {
        List<Path> paths = new ArrayList<>();
        paths.add(APP_DIR.resolve(relPath));
        Path name = APP_DIR.getFileName();
        if (name != null && name.toString().equalsIgnoreCase("bin") && APP_DIR.getParent() != null) {
            paths.add(APP_DIR.getParent().resolve(relPath));
        }
        paths.add(Path.of(relPath));
        paths.add(Path.of("resources").resolve(relPath));
        paths.add(Path.of("src", "main", "resources").resolve(relPath));

        for (Path p : paths) {
            byte[] data = loadDiskOnly(p);
            if (data != null) return data;
        }
        return null;
    }

    private static byte[] loadSidecarOrResource(String resourcePath) {
        byte[] sidecar = loadSidecarOrDev(resourcePath);
        return (sidecar != null) ? sidecar : loadResourceOnly(resourcePath);
    }

    private static byte[] loadResourceOnly(String resourcePath) {
        String abs = resourcePath.startsWith("/") ? resourcePath : "/" + resourcePath;
        try (InputStream in = FractalBackgroundEngine.class.getResourceAsStream(abs)) {
            return (in != null) ? in.readAllBytes() : null;
        } catch (IOException _) {
            return null;
        }
    }

    private static byte[] loadDiskOnly(Path path) {
        if (!Files.isRegularFile(path)) return null;
        try {
            return Files.readAllBytes(path);
        } catch (IOException _) {
            return null;
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}