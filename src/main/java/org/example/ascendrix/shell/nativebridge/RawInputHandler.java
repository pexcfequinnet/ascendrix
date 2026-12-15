package org.example.ascendrix.shell.nativebridge;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.example.ascendrix.shell.nativebridge.Sdl3Native.SDL_GetPointerProperty;
import static org.example.ascendrix.shell.nativebridge.Sdl3Native.SDL_GetWindowProperties;

public final class RawInputHandler {

    private RawInputHandler() {}

    /**
     * Call BEFORE SDL_Init() so Linux toolkits/X11/Wayland skip IBus/Fcitx IM initialization.
     */
    public static void disableLinuxImeEnvironment() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) return;

        try {
            Linker linker = Linker.nativeLinker();
            SymbolLookup stdlib = linker.defaultLookup();
            MethodHandle setenv = linker.downcallHandle(
                    stdlib.find("setenv").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
            );

            try (Arena arena = Arena.ofConfined()) {
                setEnvVar(setenv, arena, "GTK_IM_MODULE", "none");
                setEnvVar(setenv, arena, "QT_IM_MODULE", "none");
                setEnvVar(setenv, arena, "XMODIFIERS", "@im=none");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setEnvVar(MethodHandle setenv, Arena arena, String key, String value) throws Throwable {
        MemorySegment k = arena.allocateFrom(key, StandardCharsets.UTF_8);
        MemorySegment v = arena.allocateFrom(value, StandardCharsets.UTF_8);
        int ignored = (int) setenv.invokeExact(k, v, 1);
    }

    /**
     * Detaches the Windows IMM32 IME context directly from the SDL3 window's Win32 HWND.
     */
    public static void disableWindowsWindowIme(MemorySegment sdlWindow) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) return;

        try {
            Linker linker = Linker.nativeLinker();
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            SymbolLookup imm32 = SymbolLookup.libraryLookup("imm32", Arena.global());

            MethodHandle getActiveWindow = linker.downcallHandle(
                    user32.find("GetActiveWindow").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.ADDRESS)
            );
            MethodHandle immAssociateContext = linker.downcallHandle(
                    imm32.find("ImmAssociateContext").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
            );

            MemorySegment hwnd = resolveWin32Hwnd(sdlWindow);
            if (hwnd == null || hwnd.equals(MemorySegment.NULL)) {
                hwnd = (MemorySegment) getActiveWindow.invokeExact();
            }

            if (hwnd != null && !hwnd.equals(MemorySegment.NULL)) {
                MemorySegment ignored = (MemorySegment) immAssociateContext.invokeExact(hwnd, MemorySegment.NULL);
            }
        } catch (Throwable ignored) {
        }
    }

    private static MemorySegment resolveWin32Hwnd(MemorySegment sdlWindow) {
        if (sdlWindow == null || sdlWindow.equals(MemorySegment.NULL)) {
            return MemorySegment.NULL;
        }
        try (Arena arena = Arena.ofConfined()) {
            int propsId = (int) SDL_GetWindowProperties.invokeExact(sdlWindow);
            if (propsId == 0) return MemorySegment.NULL;

            MemorySegment propName = arena.allocateFrom("SDL.window.win32.hwnd", StandardCharsets.UTF_8);
            return (MemorySegment) SDL_GetPointerProperty.invokeExact(propsId, propName, MemorySegment.NULL);
        } catch (Throwable ignored) {
            return MemorySegment.NULL;
        }
    }
}