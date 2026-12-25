package org.example.ascendrix.core.profile; // or core.profile if moved

import java.util.List;
import java.util.Locale;

public enum GraphicsBackend {
    // Windows: tries SDL_GPU (D3D12) -> SDL_GPU (Vulkan) -> DX11 -> Software
    // Linux:   tries SDL_GPU (Vulkan) -> Vulkan 2D -> Software
    AUTO("AUTO (DEFAULT)", null, null),

    // Windows Explicit Backends
    DIRECTX12("DIRECTX 12 (GPU SHADER)", null, "direct3d12"),
    VULKAN("VULKAN (GPU SHADER)", null, "vulkan"),
    DIRECTX11("DIRECTX 11 (COMPAT)", null, "direct3d11"),

    // Linux Explicit Backends
    WAYLAND_VULKAN("WAYLAND + VULKAN", "wayland,x11", "vulkan"),
    X11_VULKAN("X11 + VULKAN", "x11,wayland", "vulkan"),
    SOFTWARE("SOFTWARE (CPU FALLBACK)", "x11,wayland", "software");

    private static final List<GraphicsBackend> WINDOWS_OPTIONS = List.of(
            AUTO, DIRECTX12, VULKAN, DIRECTX11
    );

    private static final List<GraphicsBackend> LINUX_OPTIONS = List.of(
            AUTO, WAYLAND_VULKAN, X11_VULKAN, SOFTWARE
    );

    private final String displayName;
    private final String linuxVideoHint;
    private final String renderDriverHint;

    GraphicsBackend(String displayName, String linuxVideoHint, String renderDriverHint) {
        this.displayName = displayName;
        this.linuxVideoHint = linuxVideoHint;
        this.renderDriverHint = renderDriverHint;
    }

    public String getDisplayName() { return displayName; }
    public String getDisplayName(boolean isWindows) { return normalizeForOs(isWindows).displayName; }

    public String resolveVideoHint(boolean isWindows) {
        GraphicsBackend normalized = normalizeForOs(isWindows);
        return (isWindows || normalized == AUTO) ? null : normalized.linuxVideoHint;
    }

    public String resolveRenderHint() { return renderDriverHint; }

    public String resolveRenderHint(boolean isWindows) {
        GraphicsBackend normalized = normalizeForOs(isWindows);
        if (normalized == AUTO) {
            return isWindows ? "direct3d12" : "vulkan";
        }
        return normalized.renderDriverHint;
    }

    public GraphicsBackend normalizeForOs(boolean isWindows) {
        if (this == AUTO) return AUTO;
        if (isWindows) {
            return switch (this) {
                case DIRECTX12, VULKAN, DIRECTX11 -> this;
                case WAYLAND_VULKAN, X11_VULKAN -> VULKAN;
                default -> AUTO;
            };
        }
        return switch (this) {
            case WAYLAND_VULKAN, X11_VULKAN, SOFTWARE -> this;
            case VULKAN -> X11_VULKAN;
            default -> AUTO;
        };
    }

    public GraphicsBackend next(boolean isWindows) {
        List<GraphicsBackend> list = isWindows ? WINDOWS_OPTIONS : LINUX_OPTIONS;
        int idx = list.indexOf(normalizeForOs(isWindows));
        return list.get((idx + 1) % list.size());
    }

    public static GraphicsBackend defaultForOs(boolean isWindows) {
        return AUTO;
    }

    public static GraphicsBackend fromString(String raw) {
        boolean isWin = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        if (raw == null || raw.isBlank()) return defaultForOs(isWin);
        String key = raw.trim().toUpperCase(Locale.ROOT);
        // Migrate removed OpenGL / old DirectX entries gracefully
        if (key.equals("OPENGL") || key.equals("X11") || key.equals("WAYLAND")) {
            return defaultForOs(isWin);
        }
        if (key.equals("DIRECTX")) {
            return isWin ? DIRECTX11 : defaultForOs(false);
        }
        try {
            return valueOf(key).normalizeForOs(isWin);
        } catch (IllegalArgumentException ex) {
            return defaultForOs(isWin);
        }
    }
}