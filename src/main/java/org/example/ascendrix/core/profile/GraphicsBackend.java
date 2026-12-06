package org.example.ascendrix.core.profile;

import java.util.List;
import java.util.Locale;

public enum GraphicsBackend {
    // Windows Backends
    DIRECTX("DIRECTX 11 (DEFAULT)", null, "direct3d11"),
    VULKAN("VULKAN", null, "vulkan"),
    OPENGL("OPENGL", null, "opengl"),

    // Linux Backends
    X11("OPENGL (X11)", "x11,wayland", null),
    X11_VULKAN("VULKAN (X11)", "x11,wayland", "vulkan"),
    WAYLAND("OPENGL (WAYLAND)", "wayland,x11", null),
    WAYLAND_VULKAN("VULKAN (WAYLAND)", "wayland,x11", "vulkan"),
    SOFTWARE("SOFTWARE (CPU)", "x11,wayland", "software"),
    WAYLAND_SOFTWARE("SOFTWARE (CPU)", "wayland,x11", "software"),

    // Cross-platform OS Default
    AUTO("AUTO (OS DEFAULT)", null, null);

    private static final List<GraphicsBackend> WINDOWS_OPTIONS = List.of(
            DIRECTX, VULKAN, OPENGL, AUTO
    );

    private static final List<GraphicsBackend> LINUX_OPTIONS = List.of(
            X11, X11_VULKAN, WAYLAND, WAYLAND_VULKAN, SOFTWARE, WAYLAND_SOFTWARE, AUTO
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
        return isWindows ? null : normalizeForOs(false).linuxVideoHint;
    }

    public String resolveRenderHint() {
        return renderDriverHint;
    }

    public String resolveRenderHint(boolean isWindows) {
        return normalizeForOs(isWindows).renderDriverHint;
    }

    public GraphicsBackend normalizeForOs(boolean isWindows) {
        if (isWindows) {
            return switch (this) {
                case DIRECTX, VULKAN, OPENGL, AUTO -> this;
                case X11_VULKAN, WAYLAND_VULKAN -> VULKAN;
                case X11, WAYLAND, SOFTWARE, WAYLAND_SOFTWARE -> DIRECTX;
            };
        } else {
            return switch (this) {
                case X11, X11_VULKAN, WAYLAND, WAYLAND_VULKAN, SOFTWARE, WAYLAND_SOFTWARE, AUTO -> this;
                case VULKAN -> X11_VULKAN;
                case DIRECTX, OPENGL -> X11;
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
        return isWindows ? DIRECTX : X11_VULKAN;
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