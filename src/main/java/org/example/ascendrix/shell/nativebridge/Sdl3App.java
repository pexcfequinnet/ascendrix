package org.example.ascendrix.shell.nativebridge;

import org.example.ascendrix.core.profile.GraphicsBackend;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.shell.input.GameKey;
import org.example.ascendrix.shell.ui.render.FpsCounter;
import org.example.ascendrix.shell.ui.render.GameRenderer;
import org.example.ascendrix.shell.ui.scene.Screen;
import org.example.ascendrix.shell.ui.scene.ScreenManager;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.lang.foreign.MemoryLayout.PathElement.groupElement;
import static java.lang.foreign.ValueLayout.*;
import static org.example.ascendrix.shell.nativebridge.Sdl3Native.*;

public final class Sdl3App {
    // 1000 FPS hard cap
    private static final long UNCAPPED_VSYNC_OFF_TARGET_NS = 1_000_000L; // 1000 FPS (use 2_000_000L for 500 FPS)

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("win");

    private static final VarHandle EV_TYPE      = SDL_EVENT_LAYOUT.varHandle(groupElement("type"));
    private static final VarHandle KEY_SCAN     = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("scancode"));
    private static final VarHandle KEY_DOWN     = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("down"));
    private static final VarHandle KEY_REPEAT   = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("repeat"));
    private static final VarHandle TEXT_PTR     = SDL_EVENT_LAYOUT.varHandle(groupElement("text"), groupElement("text"));
    private static final VarHandle MOTION_X     = SDL_EVENT_LAYOUT.varHandle(groupElement("motion"), groupElement("x"));
    private static final VarHandle MOTION_Y     = SDL_EVENT_LAYOUT.varHandle(groupElement("motion"), groupElement("y"));
    private static final VarHandle BTN_INDEX    = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("button"));
    private static final VarHandle BTN_X        = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("x"));
    private static final VarHandle BTN_Y        = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("y"));

    // Gamepad VarHandles
    private static final VarHandle GP_DEV_WHICH = SDL_EVENT_LAYOUT.varHandle(groupElement("gdevice"), groupElement("which"));
    private static final VarHandle GP_BTN_INDEX = SDL_EVENT_LAYOUT.varHandle(groupElement("gbutton"), groupElement("button"));
    private static final VarHandle GP_BTN_DOWN  = SDL_EVENT_LAYOUT.varHandle(groupElement("gbutton"), groupElement("down"));
    private static final VarHandle GP_AXIS_IDX  = SDL_EVENT_LAYOUT.varHandle(groupElement("gaxis"), groupElement("axis"));
    private static final VarHandle GP_AXIS_VAL  = SDL_EVENT_LAYOUT.varHandle(groupElement("gaxis"), groupElement("value"));

    public void run() throws Throwable {
        // 0. Suppress Linux IBus/Fcitx IM initialization BEFORE SDL_Init
        RawInputHandler.disableLinuxImeEnvironment();

        // 1. Load saved profile & graphics backend preference BEFORE SDL_Init
        StorageAdapter storageAdapter = new StorageAdapter();
        PlayerProfile playerProfile = storageAdapter.loadProfile();
        GraphicsBackend backend = storageAdapter.loadGraphicsBackend().normalizeForOs(IS_WINDOWS);

        try (Arena arena = Arena.ofConfined()) {
            // 2. Apply SDL video/render hints (unless overridden by OS environment variables)
            if (System.getenv("SDL_VIDEO_DRIVER") == null) {
                String videoHint = backend.resolveVideoHint(IS_WINDOWS);
                if (videoHint != null && !videoHint.isBlank()) {
                    setHint(arena, "SDL_VIDEO_DRIVER", videoHint);
                }
            }

            String envRenderDriver = System.getenv("SDL_RENDER_DRIVER");
            String renderHint = (envRenderDriver != null && !envRenderDriver.isBlank())
                    ? envRenderDriver.trim()
                    : backend.resolveRenderHint(IS_WINDOWS);
            // Only lock SDL_RENDER_DRIVER hint when explicitly overridden via env var so
            // waterfall fallback between SDL_GPU and 2D renderers never hits a stale hint.
            if (envRenderDriver != null && !envRenderDriver.isBlank()) {
                setHint(arena, "SDL_RENDER_DRIVER", envRenderDriver.trim());
            }

            setHint(arena, "SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS", "0");

            // 3. Initialize SDL3 (including Gamepad subsystem) & create window
            if (!(boolean) SDL_Init.invokeExact(SDL_INIT_VIDEO | SDL_INIT_EVENTS | SDL_INIT_GAMEPAD)) {
                throw new IllegalStateException("SDL_Init failed: " + lastError());
            }

            long windowFlags = SDL_WINDOW_RESIZABLE | SDL_WINDOW_HIGH_PIXEL_DENSITY;
            MemorySegment window = (MemorySegment) SDL_CreateWindow.invokeExact(
                    arena.allocateFrom("Ascendrix", StandardCharsets.UTF_8),
                    1280,
                    720,
                    windowFlags
            );
            if (window.equals(MemorySegment.NULL)) {
                throw new IllegalStateException("SDL_CreateWindow failed: " + lastError());
            }

            boolean ignoredIme = (boolean) SDL_StopTextInput.invokeExact(window);
            RawInputHandler.disableWindowsWindowIme(window);

            // 4a. Path 1: Try SDL_CreateGPURenderer (D3D12/Vulkan on Windows; Vulkan on Linux)
            boolean gpuRendererActive = false;
            MemorySegment createdGpuDevice = MemorySegment.NULL;
            MemorySegment renderer = MemorySegment.NULL;

            int shaderMask = SDL_GPU_SHADERFORMAT_SPIRV | (IS_WINDOWS ? SDL_GPU_SHADERFORMAT_DXBC : 0);
            boolean envDisablesGpu = envRenderDriver != null && !envRenderDriver.isBlank()
                    && !envRenderDriver.trim().equalsIgnoreCase("vulkan")
                    && !envRenderDriver.trim().equalsIgnoreCase("direct3d12");

            if (!envDisablesGpu && hasGpuRenderStateApi() && backend != GraphicsBackend.SOFTWARE) {
                String[] gpuCandidates;
                if (envRenderDriver != null && !envRenderDriver.isBlank()) {
                    gpuCandidates = new String[] { envRenderDriver.trim().toLowerCase(Locale.ROOT) };
                } else if (IS_WINDOWS) {
                    gpuCandidates = (backend == GraphicsBackend.VULKAN)
                            ? new String[] { "vulkan" }
                            : (backend == GraphicsBackend.DIRECTX11)
                            ? new String[0]
                            : (backend == GraphicsBackend.DIRECTX12)
                            ? new String[] { "direct3d12" }
                            : new String[] { "direct3d12", "vulkan" };
                } else {
                    gpuCandidates = new String[] { "vulkan" };
                }

                for (String drv : gpuCandidates) {
                    MemorySegment dev = (MemorySegment) SDL_CreateGPUDevice.invokeExact(
                            shaderMask,
                            false,
                            arena.allocateFrom(drv, StandardCharsets.UTF_8)
                    );
                    if (dev.equals(MemorySegment.NULL)) {
                        System.err.println("[Ascendrix] SDL_CreateGPUDevice('" + drv
                                + "') failed (" + lastError() + "), trying next...");
                        continue;
                    }

                    MemorySegment r = (MemorySegment) SDL_CreateGPURenderer.invokeExact(dev, window);
                    if (!r.equals(MemorySegment.NULL)) {
                        createdGpuDevice = dev;
                        renderer = r;
                        gpuRendererActive = true;
                        break;
                    }
                    System.err.println("[Ascendrix] SDL_CreateGPURenderer('" + drv
                            + "') failed (" + lastError() + "), trying next...");
                    SDL_DestroyGPUDevice.invokeExact(dev);
                }
            }

            // 4b. Path 2 Fallback: standard SDL 2D renderer (DX11 on Windows, software on Linux)
            if (renderer.equals(MemorySegment.NULL)) {
                String fallbackHint = (envRenderDriver != null && !envRenderDriver.isBlank())
                        ? envRenderDriver.trim()
                        : (backend == GraphicsBackend.AUTO || backend == GraphicsBackend.DIRECTX12)
                        ? (IS_WINDOWS ? "direct3d11" : "software")
                        : (renderHint != null && !renderHint.isBlank())
                        ? renderHint
                        : (IS_WINDOWS ? "direct3d11" : "software");

                renderer = (MemorySegment) SDL_CreateRenderer.invokeExact(
                        window,
                        arena.allocateFrom(fallbackHint, StandardCharsets.UTF_8)
                );
                if (renderer.equals(MemorySegment.NULL)) {
                    System.err.println("[Ascendrix] Fallback renderer '" + fallbackHint
                            + "' failed (" + lastError() + "), falling back to default...");
                }
            }
            if (renderer.equals(MemorySegment.NULL)) {
                renderer = (MemorySegment) SDL_CreateRenderer.invokeExact(window, MemorySegment.NULL);
            }
            if (renderer.equals(MemorySegment.NULL)) {
                throw new IllegalStateException("SDL_CreateRenderer failed: " + lastError());
            }

            // 5. Show window, re-verify Win32 IME detachment, present initial frame, and sync
            boolean ignoredShow = (boolean) SDL_ShowWindow.invokeExact(window);
            RawInputHandler.disableWindowsWindowIme(window);
            boolean ignoredClear = (boolean) SDL_RenderClear.invokeExact(renderer);
            boolean ignoredFirstPresent = (boolean) SDL_RenderPresent.invokeExact(renderer);
            boolean ignoredSync = (boolean) SDL_SyncWindow.invokeExact(window);

            MemorySegment videoDrv = (MemorySegment) SDL_GetCurrentVideoDriver.invokeExact();
            MemorySegment renderDrv = (MemorySegment) SDL_GetRendererName.invokeExact(renderer);
            System.out.println("[Ascendrix] Backend Config: " + backend.name()
                    + " | SDL3 Video: " + (videoDrv.equals(MemorySegment.NULL) ? "unknown" : videoDrv.reinterpret(64).getString(0))
                    + " | Renderer: " + (renderDrv.equals(MemorySegment.NULL) ? "unknown" : renderDrv.reinterpret(64).getString(0))
                    + " | GPU Shader Path: " + (gpuRendererActive ? "ON" : "OFF (CPU Fallback)"));

            applyVsyncSetting(renderer, playerProfile.isVsyncEnabled());

            // 6. Initialize hybrid fractal engine (GPU shader when available, else async CPU worker)
            FractalBackgroundEngine fractalEngine = new FractalBackgroundEngine(renderer, arena, gpuRendererActive);
            Sdl3BatchRenderer ui = new Sdl3BatchRenderer(renderer, arena, fractalEngine);

            AtomicBoolean running = new AtomicBoolean(true);
            AtomicBoolean fullscreenToggleRequested = new AtomicBoolean(false);
            AtomicBoolean vsyncUpdateRequested = new AtomicBoolean(false);

            ScreenManager screenManager = new ScreenManager(
                    storageAdapter,
                    playerProfile,
                    new GameRenderer(playerProfile::getKeyBindingConfig),
                    () -> fullscreenToggleRequested.set(true),
                    () -> vsyncUpdateRequested.set(true),
                    () -> running.set(false)
            );
            screenManager.showMenu();

            // Active gamepad handles & per-axis edge state
            Map<Integer, MemorySegment> openGamepads = new HashMap<>();
            GameKey[] activeAxisKeys = new GameKey[6];
            Arrays.fill(activeAxisKeys, GameKey.UNKNOWN);

            MemorySegment eventBuf = arena.allocate(SDL_EVENT_LAYOUT);
            MemorySegment outW = arena.allocate(JAVA_INT);
            MemorySegment outH = arena.allocate(JAVA_INT);

            long lastNs = System.nanoTime();
            FpsCounter fpsCounter = new FpsCounter();

            while (running.get()) {
                long frameStartNs = System.nanoTime();
                Screen active = screenManager.getCurrentScreen();

                while ((boolean) SDL_PollEvent.invokeExact(eventBuf)) {
                    boolean ignoredConv = (boolean) SDL_ConvertEventToRenderCoordinates.invokeExact(renderer, eventBuf);
                    int type = (int) EV_TYPE.get(eventBuf, 0L);

                    if (type == SDL_EVENT_QUIT) {
                        running.set(false);
                    } else if (type == SDL_EVENT_WINDOW_FOCUS_GAINED) {
                        RawInputHandler.disableWindowsWindowIme(window);
                    } else if (type == SDL_EVENT_WINDOW_FOCUS_LOST) {
                        Arrays.fill(activeAxisKeys, GameKey.UNKNOWN);
                        screenManager.getInputController().resetState();
                        if (active != null) {
                            active.onFocusLost();
                        }
                    } else if (type == SDL_EVENT_KEY_DOWN || type == SDL_EVENT_KEY_UP) {
                        int scancode = (int) KEY_SCAN.get(eventBuf, 0L);
                        boolean down = (boolean) KEY_DOWN.get(eventBuf, 0L);
                        boolean repeat = (boolean) KEY_REPEAT.get(eventBuf, 0L);
                        GameKey key = GameKey.fromSdlScancode(scancode);

                        if (down && !repeat && key == GameKey.F11) {
                            fullscreenToggleRequested.set(true);
                        } else if (active != null && key != GameKey.UNKNOWN) {
                            if (down) {
                                active.onKeyDown(key, repeat);
                            } else {
                                active.onKeyUp(key);
                            }
                        }
                    } else if (type == SDL_EVENT_GAMEPAD_ADDED) {
                        int instanceId = (int) GP_DEV_WHICH.get(eventBuf, 0L);
                        if (!openGamepads.containsKey(instanceId)) {
                            MemorySegment pad = (MemorySegment) SDL_OpenGamepad.invokeExact(instanceId);
                            if (!pad.equals(MemorySegment.NULL)) {
                                openGamepads.put(instanceId, pad);
                                MemorySegment namePtr = (MemorySegment) SDL_GetGamepadName.invokeExact(pad);
                                String padName = namePtr.equals(MemorySegment.NULL)
                                        ? "Unknown Gamepad"
                                        : namePtr.reinterpret(128).getString(0);
                                System.out.println("[Ascendrix] Gamepad connected (id=" + instanceId + "): " + padName);
                            }
                        }
                    } else if (type == SDL_EVENT_GAMEPAD_REMOVED) {
                        int instanceId = (int) GP_DEV_WHICH.get(eventBuf, 0L);
                        MemorySegment pad = openGamepads.remove(instanceId);
                        if (pad != null && !pad.equals(MemorySegment.NULL)) {
                            SDL_CloseGamepad.invokeExact(pad);
                            System.out.println("[Ascendrix] Gamepad disconnected (id=" + instanceId + ")");
                        }
                        Arrays.fill(activeAxisKeys, GameKey.UNKNOWN);
                        screenManager.getInputController().resetState();
                    } else if (type == SDL_EVENT_GAMEPAD_BUTTON_DOWN || type == SDL_EVENT_GAMEPAD_BUTTON_UP) {
                        int button = Byte.toUnsignedInt((byte) GP_BTN_INDEX.get(eventBuf, 0L));
                        boolean down = (boolean) GP_BTN_DOWN.get(eventBuf, 0L);
                        GameKey key = GameKey.fromSdlGamepadButton(button);
                        if (active != null && key != GameKey.UNKNOWN) {
                            if (down) {
                                active.onKeyDown(key, false);
                            } else {
                                active.onKeyUp(key);
                            }
                        }
                    } else if (type == SDL_EVENT_GAMEPAD_AXIS_MOTION) {
                        int axis = Byte.toUnsignedInt((byte) GP_AXIS_IDX.get(eventBuf, 0L));
                        short value = (short) GP_AXIS_VAL.get(eventBuf, 0L);
                        if (axis < activeAxisKeys.length) {
                            GameKey next = GameKey.fromSdlGamepadAxis(axis, value, GameKey.DEFAULT_AXIS_DEADZONE);
                            GameKey prev = activeAxisKeys[axis];
                            if (prev != next) {
                                if (prev != GameKey.UNKNOWN && active != null) {
                                    active.onKeyUp(prev);
                                }
                                activeAxisKeys[axis] = next;
                                if (next != GameKey.UNKNOWN && active != null) {
                                    active.onKeyDown(next, false);
                                }
                            }
                        }
                    } else if (type == SDL_EVENT_TEXT_INPUT && active != null) {
                        MemorySegment textAddr = (MemorySegment) TEXT_PTR.get(eventBuf, 0L);
                        if (!textAddr.equals(MemorySegment.NULL)) {
                            active.onTextInput(textAddr.reinterpret(256).getString(0));
                        }
                    } else if (type == SDL_EVENT_MOUSE_MOTION && active != null) {
                        float vx = ui.toVirtualX((float) MOTION_X.get(eventBuf, 0L));
                        float vy = ui.toVirtualY((float) MOTION_Y.get(eventBuf, 0L));
                        active.onMouseMove(vx, vy);
                    } else if (type == SDL_EVENT_MOUSE_BUTTON_DOWN && active != null) {
                        int btn = Byte.toUnsignedInt((byte) BTN_INDEX.get(eventBuf, 0L));
                        float vx = ui.toVirtualX((float) BTN_X.get(eventBuf, 0L));
                        float vy = ui.toVirtualY((float) BTN_Y.get(eventBuf, 0L));
                        active.onMouseDown(vx, vy, btn);
                    } else if (type == SDL_EVENT_MOUSE_BUTTON_UP && active != null) {
                        int btn = Byte.toUnsignedInt((byte) BTN_INDEX.get(eventBuf, 0L));
                        float vx = ui.toVirtualX((float) BTN_X.get(eventBuf, 0L));
                        float vy = ui.toVirtualY((float) BTN_Y.get(eventBuf, 0L));
                        active.onMouseUp(vx, vy, btn);
                    }
                }

                // Apply deferred VSync toggle outside SDL_PollEvent
                if (vsyncUpdateRequested.getAndSet(false)) {
                    applyVsyncSetting(renderer, playerProfile.isVsyncEnabled());
                }

                if (fullscreenToggleRequested.getAndSet(false)) {
                    applyFullscreenToggle(window, renderer);
                    SDL_Delay.invokeExact(16);
                    lastNs = System.nanoTime();
                    continue;
                }

                long nowNs = System.nanoTime();
                long rawDtNs = nowNs - lastNs;
                long dtNs = Math.min(rawDtNs, 100_000_000L);
                lastNs = nowNs;

                active = screenManager.getCurrentScreen();
                if (active != null) {
                    active.update(dtNs);

                    boolean ignoredSize = (boolean) SDL_GetCurrentRenderOutputSize.invokeExact(renderer, outW, outH);
                    float physW = Math.max(1, outW.get(JAVA_INT, 0));
                    float physH = Math.max(1, outH.get(JAVA_INT, 0));

                    fpsCounter.recordFrame(rawDtNs);

                    ui.beginFrame(physW, physH);
                    active.render(ui);
                    fpsCounter.render(ui, physH);

                    boolean ignoredPresent = (boolean) SDL_RenderPresent.invokeExact(renderer);
                }

                // Frame pacer ONLY goes here at the end of the loop
                if (!playerProfile.isVsyncEnabled()) {
                    long deadlineNs = frameStartNs + UNCAPPED_VSYNC_OFF_TARGET_NS;
                    long remainingNs = deadlineNs - System.nanoTime();
                    if (remainingNs > 1_500_000L) {
                        java.util.concurrent.locks.LockSupport.parkNanos(remainingNs - 1_000_000L);
                    }
                    while (System.nanoTime() < deadlineNs) {
                        Thread.onSpinWait();
                    }
                }
            }

            for (MemorySegment pad : openGamepads.values()) {
                if (pad != null && !pad.equals(MemorySegment.NULL)) {
                    SDL_CloseGamepad.invokeExact(pad);
                }
            }
            openGamepads.clear();

            screenManager.getAudioManager().shutdown();
            fractalEngine.destroy();
            SDL_DestroyRenderer.invokeExact(renderer);
            if (!createdGpuDevice.equals(MemorySegment.NULL)) {
                SDL_DestroyGPUDevice.invokeExact(createdGpuDevice);
            }
            SDL_DestroyWindow.invokeExact(window);
            SDL_Quit.invokeExact();
        }
    }

    private static void applyVsyncSetting(MemorySegment renderer, boolean enabled) {
        try {
            int vsync = enabled ? 1 : 0;
            boolean ignored = (boolean) SDL_SetRenderVSync.invokeExact(renderer, vsync);
        } catch (Throwable t) {
            System.err.println("[Ascendrix] Failed to update VSync: " + t.getMessage());
        }
    }

    private static void applyFullscreenToggle(MemorySegment window, MemorySegment renderer) {
        try {
            boolean ignoredFlush = (boolean) SDL_FlushRenderer.invokeExact(renderer);

            long flags = (long) SDL_GetWindowFlags.invokeExact(window);
            boolean enteringFullscreen = (flags & SDL_WINDOW_FULLSCREEN) == 0;

            if (enteringFullscreen && IS_WINDOWS) {
                int displayId = (int) SDL_GetDisplayForWindow.invokeExact(window);
                if (displayId != 0) {
                    MemorySegment desktopMode = (MemorySegment) SDL_GetDesktopDisplayMode.invokeExact(displayId);
                    if (!desktopMode.equals(MemorySegment.NULL)) {
                        boolean ignoredMode = (boolean) SDL_SetWindowFullscreenMode.invokeExact(window, desktopMode);
                    }
                }
            }

            boolean ignoredFs = (boolean) SDL_SetWindowFullscreen.invokeExact(window, enteringFullscreen);
        } catch (Throwable t) {
            System.err.println("[Ascendrix] Fullscreen toggle failed: " + t.getMessage());
        }
    }
}