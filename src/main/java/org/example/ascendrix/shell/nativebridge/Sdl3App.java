package org.example.ascendrix.shell.nativebridge;

import org.example.ascendrix.core.input.GameKey;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.StorageAdapter;
import org.example.ascendrix.core.profile.GraphicsBackend;
import org.example.ascendrix.shell.ui.render.GameRenderer;
import org.example.ascendrix.shell.ui.scene.Screen;
import org.example.ascendrix.shell.ui.scene.ScreenManager;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.lang.foreign.MemoryLayout.PathElement.groupElement;
import static java.lang.foreign.ValueLayout.*;
import static org.example.ascendrix.shell.nativebridge.Sdl3Native.*;

public final class Sdl3App {

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("win");

    private static final VarHandle EV_TYPE    = SDL_EVENT_LAYOUT.varHandle(groupElement("type"));
    private static final VarHandle KEY_SCAN   = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("scancode"));
    private static final VarHandle KEY_DOWN   = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("down"));
    private static final VarHandle KEY_REPEAT = SDL_EVENT_LAYOUT.varHandle(groupElement("key"), groupElement("repeat"));
    private static final VarHandle TEXT_PTR   = SDL_EVENT_LAYOUT.varHandle(groupElement("text"), groupElement("text"));
    private static final VarHandle MOTION_X   = SDL_EVENT_LAYOUT.varHandle(groupElement("motion"), groupElement("x"));
    private static final VarHandle MOTION_Y   = SDL_EVENT_LAYOUT.varHandle(groupElement("motion"), groupElement("y"));
    private static final VarHandle BTN_INDEX  = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("button"));
    private static final VarHandle BTN_X      = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("x"));
    private static final VarHandle BTN_Y      = SDL_EVENT_LAYOUT.varHandle(groupElement("button"), groupElement("y"));

    public void run() throws Throwable {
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

            String renderHint = System.getenv("SDL_RENDER_DRIVER") != null
                    ? System.getenv("SDL_RENDER_DRIVER")
                    : backend.resolveRenderHint(IS_WINDOWS);
            if (renderHint != null && !renderHint.isBlank()) {
                setHint(arena, "SDL_RENDER_DRIVER", renderHint);
            }

            // 3. Initialize SDL3 & create window
            if (!(boolean) SDL_Init.invokeExact(SDL_INIT_VIDEO | SDL_INIT_EVENTS)) {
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

            // 4. Create 2D hardware renderer using explicit driver name, falling back to default
            MemorySegment renderer = MemorySegment.NULL;
            if (renderHint != null && !renderHint.isBlank()) {
                renderer = (MemorySegment) SDL_CreateRenderer.invokeExact(
                        window,
                        arena.allocateFrom(renderHint, StandardCharsets.UTF_8)
                );
                if (renderer.equals(MemorySegment.NULL)) {
                    System.err.println("[Ascendrix] Requested renderer '" + renderHint
                            + "' failed (" + lastError() + "), falling back to default...");
                }
            }
            if (renderer.equals(MemorySegment.NULL)) {
                renderer = (MemorySegment) SDL_CreateRenderer.invokeExact(window, MemorySegment.NULL);
            }
            if (renderer.equals(MemorySegment.NULL)) {
                throw new IllegalStateException("SDL_CreateRenderer failed: " + lastError());
            }

            // 5. Show window, present initial frame, and sync compositor state
            boolean ignoredShow = (boolean) SDL_ShowWindow.invokeExact(window);
            boolean ignoredClear = (boolean) SDL_RenderClear.invokeExact(renderer);
            boolean ignoredFirstPresent = (boolean) SDL_RenderPresent.invokeExact(renderer);
            boolean ignoredSync = (boolean) SDL_SyncWindow.invokeExact(window);

            MemorySegment videoDrv = (MemorySegment) SDL_GetCurrentVideoDriver.invokeExact();
            MemorySegment renderDrv = (MemorySegment) SDL_GetRendererName.invokeExact(renderer);
            System.out.println("[Ascendrix] Backend Config: " + backend.name()
                    + " | SDL3 Video: " + (videoDrv.equals(MemorySegment.NULL) ? "unknown" : videoDrv.reinterpret(64).getString(0))
                    + " | Renderer: " + (renderDrv.equals(MemorySegment.NULL) ? "unknown" : renderDrv.reinterpret(64).getString(0)));

            applyVsyncSetting(renderer, playerProfile.isVsyncEnabled());

            Sdl3BatchRenderer ui = new Sdl3BatchRenderer(renderer, arena);
            AtomicBoolean running = new AtomicBoolean(true);
            AtomicBoolean fullscreenToggleRequested = new AtomicBoolean(false);
            AtomicBoolean vsyncUpdateRequested = new AtomicBoolean(false);

            ScreenManager screenManager = new ScreenManager(
                    storageAdapter,
                    playerProfile,
                    new GameRenderer(),
                    () -> fullscreenToggleRequested.set(true),
                    () -> vsyncUpdateRequested.set(true),
                    () -> running.set(false)
            );
            screenManager.showMenu();

            MemorySegment eventBuf = arena.allocate(SDL_EVENT_LAYOUT);
            MemorySegment outW = arena.allocate(JAVA_INT);
            MemorySegment outH = arena.allocate(JAVA_INT);

            long lastNs = System.nanoTime();

            while (running.get()) {
                Screen active = screenManager.getCurrentScreen();

                while ((boolean) SDL_PollEvent.invokeExact(eventBuf)) {
                    boolean ignoredConv = (boolean) SDL_ConvertEventToRenderCoordinates.invokeExact(renderer, eventBuf);
                    int type = (int) EV_TYPE.get(eventBuf, 0L);

                    if (type == SDL_EVENT_QUIT) {
                        running.set(false);
                    } else if (type == SDL_EVENT_WINDOW_FOCUS_LOST) {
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

                // Apply deferred fullscreen toggle outside SDL_PollEvent and let compositor reconfigure
                if (fullscreenToggleRequested.getAndSet(false)) {
                    applyFullscreenToggle(window, renderer);
                    SDL_Delay.invokeExact(16);
                    lastNs = System.nanoTime();
                    continue;
                }

                long nowNs = System.nanoTime();
                long dtNs = Math.min(nowNs - lastNs, 100_000_000L);
                lastNs = nowNs;

                active = screenManager.getCurrentScreen();
                if (active != null) {
                    active.update(dtNs);

                    boolean ignoredSize = (boolean) SDL_GetCurrentRenderOutputSize.invokeExact(renderer, outW, outH);
                    float physW = Math.max(1, outW.get(JAVA_INT, 0));
                    float physH = Math.max(1, outH.get(JAVA_INT, 0));

                    ui.beginFrame(physW, physH);
                    active.render(ui);

                    boolean ignoredPresent = (boolean) SDL_RenderPresent.invokeExact(renderer);
                }

                // Yield 4ms (~250 FPS cap) so X11/Wayland compositors can flush frames cleanly
                SDL_Delay.invokeExact(4);
            }

            if (screenManager.getAudioManager() != null) {
                screenManager.getAudioManager().shutdown();
            }
            SDL_DestroyRenderer.invokeExact(renderer);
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