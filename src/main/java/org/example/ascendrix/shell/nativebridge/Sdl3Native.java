package org.example.ascendrix.shell.nativebridge;

import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static java.lang.foreign.ValueLayout.*;

public final class Sdl3Native {

    // SDL_Init flags
    public static final int SDL_INIT_AUDIO   = 0x00000010;
    public static final int SDL_INIT_VIDEO   = 0x00000020;
    public static final int SDL_INIT_GAMEPAD = 0x00002000;
    public static final int SDL_INIT_EVENTS  = 0x00004000;

    // SDL_WindowFlags
    public static final long SDL_WINDOW_FULLSCREEN         = 0x0000000000000001L;
    public static final long SDL_WINDOW_RESIZABLE          = 0x0000000000000020L;
    public static final long SDL_WINDOW_HIGH_PIXEL_DENSITY = 0x0000000000002000L;

    // SDL_EventType
    public static final int SDL_EVENT_QUIT                 = 0x100;
    public static final int SDL_EVENT_WINDOW_FOCUS_GAINED  = 0x20E;
    public static final int SDL_EVENT_WINDOW_FOCUS_LOST    = 0x20F;
    public static final int SDL_EVENT_KEY_DOWN             = 0x300;
    public static final int SDL_EVENT_KEY_UP               = 0x301;
    public static final int SDL_EVENT_TEXT_INPUT           = 0x303;
    public static final int SDL_EVENT_MOUSE_MOTION         = 0x400;
    public static final int SDL_EVENT_MOUSE_BUTTON_DOWN    = 0x401;
    public static final int SDL_EVENT_MOUSE_BUTTON_UP      = 0x402;
    public static final int SDL_EVENT_GAMEPAD_AXIS_MOTION  = 0x650;
    public static final int SDL_EVENT_GAMEPAD_BUTTON_DOWN  = 0x651;
    public static final int SDL_EVENT_GAMEPAD_BUTTON_UP    = 0x652;
    public static final int SDL_EVENT_GAMEPAD_ADDED        = 0x653;
    public static final int SDL_EVENT_GAMEPAD_REMOVED      = 0x654;

    // SDL_BlendMode & VSync
    public static final int SDL_BLENDMODE_BLEND = 0x00000001;

    // Audio constants & ABI layout
    public static final int SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK = 0xFFFFFFFF;

    // Pixel formats / Texture access / Scale modes
    public static final int SDL_PIXELFORMAT_RGBA8888    = 0x16462004; // Matches 0xRRGGBBAA directly
    public static final int SDL_TEXTUREACCESS_STATIC    = 0;
    public static final int SDL_TEXTUREACCESS_STREAMING = 1;
    public static final int SDL_TEXTUREACCESS_TARGET    = 2;
    public static final int SDL_SCALEMODE_NEAREST       = 0;
    public static final int SDL_SCALEMODE_LINEAR        = 1;
    public static final int SDL_BLENDMODE_NONE          = 0x00000000;

    // SDL_GPU shader format bitflags & stage
    public static final int SDL_GPU_SHADERFORMAT_SPIRV  = 1 << 1; // Vulkan
    public static final int SDL_GPU_SHADERFORMAT_DXBC   = 1 << 2; // D3D12 SM5.1 (no dxil.dll needed)
    public static final int SDL_GPU_SHADERFORMAT_DXIL   = 1 << 3; // D3D12 SM6.0
    public static final int SDL_GPU_SHADERSTAGE_VERTEX   = 0;
    public static final int SDL_GPU_SHADERSTAGE_FRAGMENT = 1;

    public static final StructLayout SDL_AUDIO_SPEC_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("format"),
            JAVA_INT.withName("channels"),
            JAVA_INT.withName("freq")
    );

    // Struct Layouts (SDL 3.2 / 3.4 ABI)
    public static final StructLayout SDL_FRECT_LAYOUT = MemoryLayout.structLayout(
            JAVA_FLOAT.withName("x"),
            JAVA_FLOAT.withName("y"),
            JAVA_FLOAT.withName("w"),
            JAVA_FLOAT.withName("h")
    );

    public static final StructLayout SDL_KEYBOARD_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("windowID"),     // 16
            JAVA_INT.withName("which"),        // 20
            JAVA_INT.withName("scancode"),     // 24
            JAVA_INT.withName("key"),          // 28
            JAVA_SHORT.withName("mod"),        // 32
            JAVA_SHORT.withName("raw"),        // 34
            JAVA_BOOLEAN.withName("down"),     // 36
            JAVA_BOOLEAN.withName("repeat"),   // 37
            MemoryLayout.paddingLayout(2)      // 38..40
    );

    public static final StructLayout SDL_TEXT_INPUT_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("windowID"),     // 16
            MemoryLayout.paddingLayout(4),     // 20..24 pointer alignment
            ADDRESS.withName("text")           // 24
    );

    public static final StructLayout SDL_MOUSE_MOTION_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("windowID"),     // 16
            JAVA_INT.withName("which"),        // 20
            JAVA_INT.withName("state"),        // 24
            JAVA_FLOAT.withName("x"),          // 28
            JAVA_FLOAT.withName("y"),          // 32
            JAVA_FLOAT.withName("xrel"),       // 36
            JAVA_FLOAT.withName("yrel")        // 40
    );

    public static final StructLayout SDL_MOUSE_BUTTON_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("windowID"),     // 16
            JAVA_INT.withName("which"),        // 20
            JAVA_BYTE.withName("button"),      // 24
            JAVA_BOOLEAN.withName("down"),     // 25
            JAVA_BYTE.withName("clicks"),      // 26
            JAVA_BYTE.withName("padding"),     // 27
            JAVA_FLOAT.withName("x"),          // 28
            JAVA_FLOAT.withName("y")           // 32
    );

    public static final StructLayout SDL_GAMEPAD_AXIS_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("which"),        // 16 (SDL_JoystickID)
            JAVA_BYTE.withName("axis"),        // 20
            JAVA_BYTE.withName("padding1"),    // 21
            JAVA_BYTE.withName("padding2"),    // 22
            JAVA_BYTE.withName("padding3"),    // 23
            JAVA_SHORT.withName("value"),      // 24
            JAVA_SHORT.withName("padding4")    // 26..28
    );

    public static final StructLayout SDL_GAMEPAD_BUTTON_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("which"),        // 16 (SDL_JoystickID)
            JAVA_BYTE.withName("button"),      // 20
            JAVA_BOOLEAN.withName("down"),     // 21
            JAVA_BYTE.withName("padding1"),    // 22
            JAVA_BYTE.withName("padding2")     // 23..24
    );

    public static final StructLayout SDL_GAMEPAD_DEVICE_EVENT_LAYOUT = MemoryLayout.structLayout(
            JAVA_INT.withName("type"),         // 0
            JAVA_INT.withName("reserved"),     // 4
            JAVA_LONG.withName("timestamp"),   // 8
            JAVA_INT.withName("which")         // 16 (SDL_JoystickID)
    );

    public static final GroupLayout SDL_EVENT_LAYOUT = MemoryLayout.unionLayout(
            JAVA_INT.withName("type"),
            SDL_KEYBOARD_EVENT_LAYOUT.withName("key"),
            SDL_TEXT_INPUT_EVENT_LAYOUT.withName("text"),
            SDL_MOUSE_MOTION_EVENT_LAYOUT.withName("motion"),
            SDL_MOUSE_BUTTON_EVENT_LAYOUT.withName("button"),
            SDL_GAMEPAD_AXIS_EVENT_LAYOUT.withName("gaxis"),
            SDL_GAMEPAD_BUTTON_EVENT_LAYOUT.withName("gbutton"),
            SDL_GAMEPAD_DEVICE_EVENT_LAYOUT.withName("gdevice"),
            MemoryLayout.sequenceLayout(128, JAVA_BYTE)
    );

    // Must be initialized BEFORE any downcall(...) calls below
    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup SDL = loadSdlLibrary();

    private static SymbolLookup loadSdlLibrary() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String[] winCandidates = {
                    "SDL3.dll",
                    "native/win64/SDL3.dll",
                    "SDL3"
            };
            for (String candidate : winCandidates) {
                try {
                    if (candidate.endsWith(".dll")) {
                        Path p = Path.of(candidate).toAbsolutePath();
                        if (Files.exists(p)) {
                            return SymbolLookup.libraryLookup(p, Arena.global());
                        }
                    } else {
                        return SymbolLookup.libraryLookup(candidate, Arena.global());
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
            throw new UnsatisfiedLinkError(
                    "Could not load SDL3.dll. Place SDL3.dll in the project root ("
                            + Path.of("").toAbsolutePath() + ") or on your system PATH."
            );
        }

        String[] candidates = {
                "libSDL3.so.0",
                "libSDL3.so",
                "/usr/lib/libSDL3.so.0",
                "/usr/local/lib/libSDL3.so.0"
        };
        for (String candidate : candidates) {
            try {
                if (candidate.startsWith("/")) {
                    Path p = Path.of(candidate);
                    if (Files.exists(p)) {
                        return SymbolLookup.libraryLookup(p, Arena.global());
                    }
                } else {
                    return SymbolLookup.libraryLookup(candidate, Arena.global());
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        throw new UnsatisfiedLinkError(
                "Could not load SDL3 native library. Install it via `sudo pacman -S sdl3` (Arch) or place SDL3.dll on PATH."
        );
    }

    private static MethodHandle downcall(String name, FunctionDescriptor desc) {
        return LINKER.downcallHandle(
                SDL.find(name).orElseThrow(() -> new UnsatisfiedLinkError("Missing SDL3 symbol: " + name)),
                desc
        );
    }

    // Core & Hints
    public static final MethodHandle SDL_GetAudioDeviceFormat = downcall("SDL_GetAudioDeviceFormat",
            FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_SetHint = downcall("SDL_SetHint",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_Init = downcall("SDL_Init",
            FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT));
    public static final MethodHandle SDL_Quit = downcall("SDL_Quit",
            FunctionDescriptor.ofVoid());
    public static final MethodHandle SDL_GetError = downcall("SDL_GetError",
            FunctionDescriptor.of(ADDRESS));
    public static final MethodHandle SDL_GetCurrentVideoDriver = downcall("SDL_GetCurrentVideoDriver",
            FunctionDescriptor.of(ADDRESS));
    public static final MethodHandle SDL_Delay = downcall("SDL_Delay",
            FunctionDescriptor.ofVoid(JAVA_INT));

    // Window & Events
    public static final MethodHandle SDL_GetWindowProperties = downcall("SDL_GetWindowProperties",
            FunctionDescriptor.of(JAVA_INT, ADDRESS));
    public static final MethodHandle SDL_GetPointerProperty = downcall("SDL_GetPointerProperty",
            FunctionDescriptor.of(ADDRESS, JAVA_INT, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_CreateWindow = downcall("SDL_CreateWindow",
            FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_LONG));
    public static final MethodHandle SDL_DestroyWindow = downcall("SDL_DestroyWindow",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_ShowWindow = downcall("SDL_ShowWindow",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_GetDisplayForWindow = downcall("SDL_GetDisplayForWindow",
            FunctionDescriptor.of(JAVA_INT, ADDRESS));
    public static final MethodHandle SDL_GetDesktopDisplayMode = downcall("SDL_GetDesktopDisplayMode",
            FunctionDescriptor.of(ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetWindowFullscreenMode = downcall("SDL_SetWindowFullscreenMode",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_SyncWindow = downcall("SDL_SyncWindow",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_SetWindowFullscreen = downcall("SDL_SetWindowFullscreen",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_BOOLEAN));
    public static final MethodHandle SDL_GetWindowFlags = downcall("SDL_GetWindowFlags",
            FunctionDescriptor.of(JAVA_LONG, ADDRESS));
    public static final MethodHandle SDL_StopTextInput = downcall("SDL_StopTextInput",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_PollEvent = downcall("SDL_PollEvent",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_ConvertEventToRenderCoordinates = downcall("SDL_ConvertEventToRenderCoordinates",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));

    // Gamepad
    public static final MethodHandle SDL_OpenGamepad = downcall("SDL_OpenGamepad",
            FunctionDescriptor.of(ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_CloseGamepad = downcall("SDL_CloseGamepad",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_GetGamepadName = downcall("SDL_GetGamepadName",
            FunctionDescriptor.of(ADDRESS, ADDRESS));

    // 2D Hardware Renderer (D3D12 on Windows / Vulkan on Wayland)
    public static final MethodHandle SDL_FlushRenderer = downcall("SDL_FlushRenderer",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_CreateRenderer = downcall("SDL_CreateRenderer",
            FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_DestroyRenderer = downcall("SDL_DestroyRenderer",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_GetRendererName = downcall("SDL_GetRendererName",
            FunctionDescriptor.of(ADDRESS, ADDRESS));
    public static final MethodHandle SDL_GetCurrentRenderOutputSize = downcall("SDL_GetCurrentRenderOutputSize",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_SetRenderVSync = downcall("SDL_SetRenderVSync",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetRenderDrawBlendMode = downcall("SDL_SetRenderDrawBlendMode",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetRenderDrawColor = downcall("SDL_SetRenderDrawColor",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_BYTE, JAVA_BYTE, JAVA_BYTE, JAVA_BYTE));
    public static final MethodHandle SDL_RenderClear = downcall("SDL_RenderClear",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_RenderFillRect = downcall("SDL_RenderFillRect",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_RenderRect = downcall("SDL_RenderRect",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_SetRenderScale = downcall("SDL_SetRenderScale",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_FLOAT, JAVA_FLOAT));
    public static final MethodHandle SDL_RenderDebugText = downcall("SDL_RenderDebugText",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_FLOAT, JAVA_FLOAT, ADDRESS));
    public static final MethodHandle SDL_RenderPresent = downcall("SDL_RenderPresent",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
    public static final String SDL_PROP_RENDERER_MAX_TEXTURE_SIZE_NUMBER = "SDL.renderer.max_texture_size";
    public static final MethodHandle SDL_GetRendererProperties = downcallOptional("SDL_GetRendererProperties",
            FunctionDescriptor.of(JAVA_INT, ADDRESS));
    public static final MethodHandle SDL_GetNumberProperty = downcallOptional("SDL_GetNumberProperty",
            FunctionDescriptor.of(JAVA_LONG, JAVA_INT, ADDRESS, JAVA_LONG));
    // SDL_GPUShaderCreateInfo (56 bytes on 64-bit)
    public static final StructLayout SDL_GPU_SHADER_CREATE_INFO_LAYOUT = MemoryLayout.structLayout(
            JAVA_LONG.withName("code_size"),             // 0  (size_t)
            ADDRESS.withName("code"),                    // 8
            ADDRESS.withName("entrypoint"),              // 16
            JAVA_INT.withName("format"),                 // 24
            JAVA_INT.withName("stage"),                  // 28
            JAVA_INT.withName("num_samplers"),           // 32
            JAVA_INT.withName("num_storage_textures"),   // 36
            JAVA_INT.withName("num_storage_buffers"),    // 40
            JAVA_INT.withName("num_uniform_buffers"),    // 44
            JAVA_INT.withName("props"),                  // 48
            MemoryLayout.paddingLayout(4)                // 52..56
    );

    // SDL_GPURenderStateCreateInfo (64 bytes on 64-bit)
    public static final StructLayout SDL_GPU_RENDER_STATE_CREATE_INFO_LAYOUT = MemoryLayout.structLayout(
            ADDRESS.withName("fragment_shader"),         // 0
            JAVA_INT.withName("num_sampler_bindings"),   // 8
            MemoryLayout.paddingLayout(4),               // 12..16
            ADDRESS.withName("sampler_bindings"),        // 16
            JAVA_INT.withName("num_storage_textures"),   // 24
            MemoryLayout.paddingLayout(4),               // 28..32
            ADDRESS.withName("storage_textures"),        // 32
            JAVA_INT.withName("num_storage_buffers"),    // 40
            MemoryLayout.paddingLayout(4),               // 44..48
            ADDRESS.withName("storage_buffers"),         // 48
            JAVA_INT.withName("props"),                  // 56
            MemoryLayout.paddingLayout(4)                // 60..64
    );

    private static MethodHandle downcallOptional(String name, FunctionDescriptor desc) {
        return SDL.find(name).map(sym -> LINKER.downcallHandle(sym, desc)).orElse(null);
    }

    // 2D Textures (works on ALL renderers: D3D11, Vulkan, GPU, Software)
    public static final MethodHandle SDL_CreateTexture = downcall("SDL_CreateTexture",
            FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT));
    public static final MethodHandle SDL_DestroyTexture = downcall("SDL_DestroyTexture",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_UpdateTexture = downcall("SDL_UpdateTexture",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetTextureScaleMode = downcall("SDL_SetTextureScaleMode",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetTextureBlendMode = downcall("SDL_SetTextureBlendMode",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
    public static final MethodHandle SDL_SetTextureAlphaMod = downcall("SDL_SetTextureAlphaMod",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_BYTE));
    public static final MethodHandle SDL_SetRenderTarget = downcall("SDL_SetRenderTarget",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_RenderTexture = downcall("SDL_RenderTexture",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

    // SDL 3.4+ GPU Device & RenderState (optional handles -> graceful fallback on SDL 3.2)
    public static final MethodHandle SDL_CreateGPUDevice = downcallOptional("SDL_CreateGPUDevice",
            FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_BOOLEAN, ADDRESS));
    public static final MethodHandle SDL_DestroyGPUDevice = downcallOptional("SDL_DestroyGPUDevice",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_GetGPUDeviceDriver = downcallOptional("SDL_GetGPUDeviceDriver",
            FunctionDescriptor.of(ADDRESS, ADDRESS));
    public static final MethodHandle SDL_GetGPUShaderFormats = downcallOptional("SDL_GetGPUShaderFormats",
            FunctionDescriptor.of(JAVA_INT, ADDRESS));
    public static final MethodHandle SDL_CreateGPURenderer = downcallOptional("SDL_CreateGPURenderer",
            FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_GetGPURendererDevice = downcallOptional("SDL_GetGPURendererDevice",
            FunctionDescriptor.of(ADDRESS, ADDRESS));
    public static final MethodHandle SDL_CreateGPUShader = downcallOptional("SDL_CreateGPUShader",
            FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_ReleaseGPUShader = downcallOptional("SDL_ReleaseGPUShader",
            FunctionDescriptor.ofVoid(ADDRESS, ADDRESS));
    public static final MethodHandle SDL_CreateGPURenderState = downcallOptional("SDL_CreateGPURenderState",
            FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_DestroyGPURenderState = downcallOptional("SDL_DestroyGPURenderState",
            FunctionDescriptor.ofVoid(ADDRESS));
    public static final MethodHandle SDL_SetGPURenderState = downcallOptional("SDL_SetGPURenderState",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
    public static final MethodHandle SDL_SetGPURenderStateFragmentUniforms = downcallOptional("SDL_SetGPURenderStateFragmentUniforms",
            FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT));

    public static boolean hasGpuRenderStateApi() {
        return SDL_CreateGPUDevice != null
                && SDL_CreateGPURenderer != null
                && SDL_CreateGPUShader != null
                && SDL_CreateGPURenderState != null
                && SDL_SetGPURenderState != null
                && SDL_SetGPURenderStateFragmentUniforms != null;
    }

    private Sdl3Native() {}

    public static void setHint(Arena arena, String name, String value) throws Throwable {
        boolean ignored = (boolean) SDL_SetHint.invokeExact(
                arena.allocateFrom(name, StandardCharsets.UTF_8),
                arena.allocateFrom(value, StandardCharsets.UTF_8)
        );
    }

    public static String lastError() {
        try {
            MemorySegment ptr = (MemorySegment) SDL_GetError.invokeExact();
            return ptr.equals(MemorySegment.NULL) ? "Unknown SDL error" : ptr.reinterpret(1024).getString(0);
        } catch (Throwable t) {
            return t.getMessage();
        }
    }
}