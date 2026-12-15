package org.example.ascendrix.core.profile;

import java.util.List;
import java.util.Locale;

public enum GraphicsBackend {
    // Default Cross-Platform Option:
    // - Windows: DirectX 12 / 11
    // - Linux:   Auto-detect Wayland/X11 protocol + OpenGL
    AUTO("AUTO (DEFAULT)", null, null),

    // Windows Explicit Backends
    DIRECTX("DIRECTX 11", null, "direct3d11"),
    VULKAN("VULKAN", null, "vulkan"),
    OPENGL("OPENGL", null, "opengl"),

    // Linux Explicit Backends
    X11("OPENGL (X11)", "x11,wayland", "opengl"),
    X11_VULKAN("VULKAN (X11)", "x11,wayland", "vulkan"),
    WAYLAND("OPENGL (WAYLAND)", "wayland,x11", "opengl"),
    WAYLAND_VULKAN("VULKAN (WAYLAND)", "wayland,x11", "vulkan"),
    SOFTWARE("SOFTWARE (X11)", "x11,wayland", "software"),
    WAYLAND_SOFTWARE("SOFTWARE (WAYLAND)", "wayland,x11", "software");

    private static final List<GraphicsBackend> WINDOWS_OPTIONS = List.of(
            AUTO, DIRECTX, VULKAN, OPENGL
    );

    private static final List<GraphicsBackend> LINUX_OPTIONS = List.of(
            AUTO, X11, X11_VULKAN, WAYLAND, WAYLAND_VULKAN, SOFTWARE, WAYLAND_SOFTWARE
    );

    private final String displayName;
    private final String linuxVideoHint;
    private final String renderDriverHint;

    GraphicsBackend(String displayName, String linuxVideoHint, String renderDriverHint) {
        this.displayName = displayName;
        this.linuxVideoHint = linuxVideoHint;
        this.renderDriverHint = renderDriverHint;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDisplayName(boolean isWindows) {
        return normalizeForOs(isWindows).displayName;
    }

    public String resolveVideoHint(boolean isWindows) {
        GraphicsBackend normalized = normalizeForOs(isWindows);
        if (isWindows || normalized == AUTO) {
            return null; // Let OS / SDL3 auto-detect windowing protocol
        }
        return normalized.linuxVideoHint;
    }

    public String resolveRenderHint() {
        return renderDriverHint;
    }

    public String resolveRenderHint(boolean isWindows) {
        GraphicsBackend normalized = normalizeForOs(isWindows);
        if (normalized == AUTO) {
            return isWindows ? "direct3d12,direct3d11" : "opengl";
        }
        return normalized.renderDriverHint;
    }

    public GraphicsBackend normalizeForOs(boolean isWindows) {
        if (this == AUTO) {
            return AUTO;
        }
        if (isWindows) {
            return switch (this) {
                case DIRECTX, VULKAN, OPENGL -> this;
                case X11_VULKAN, WAYLAND_VULKAN -> VULKAN;
                case X11, WAYLAND -> OPENGL;
                case SOFTWARE, WAYLAND_SOFTWARE -> DIRECTX;
                default -> AUTO;
            };
        } else {
            return switch (this) {
                case X11, X11_VULKAN, WAYLAND, WAYLAND_VULKAN, SOFTWARE, WAYLAND_SOFTWARE -> this;
                case VULKAN -> X11_VULKAN;
                case OPENGL -> X11;
                default -> AUTO;
            };
        }
    }

    public GraphicsBackend next() {
        GraphicsBackend[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public GraphicsBackend next(boolean isWindows) {
        List<GraphicsBackend> list = isWindows ? WINDOWS_OPTIONS : LINUX_OPTIONS;
        GraphicsBackend current = normalizeForOs(isWindows);
        int idx = list.indexOf(current);
        return list.get((idx + 1) % list.size());
    }

    public static GraphicsBackend defaultForOs(boolean isWindows) {
        return AUTO;
    }

    public static GraphicsBackend fromString(String raw) {
        boolean isWin = System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT)
                .contains("win");
        if (raw == null || raw.isBlank()) {
            return defaultForOs(isWin);
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT)).normalizeForOs(isWin);
        } catch (IllegalArgumentException ex) {
            return defaultForOs(isWin);
        }
    }
}