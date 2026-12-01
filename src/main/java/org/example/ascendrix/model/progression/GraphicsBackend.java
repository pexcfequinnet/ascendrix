package org.example.ascendrix.model.progression;

import java.util.Locale;

public enum GraphicsBackend {
    X11("X11 (OPENGL)", "x11,wayland", null),
    X11_VULKAN("X11 + VULKAN", "x11,wayland", "vulkan"),
    WAYLAND("WAYLAND (OPENGL)", "wayland,x11", null),
    WAYLAND_VULKAN("WAYLAND + VULKAN", "wayland,x11", "vulkan"),
    SOFTWARE("X11 + SOFTWARE (CPU)", "x11,wayland", "software"),
    WAYLAND_SOFTWARE("WAYLAND + SOFTWARE (CPU)", "wayland,x11", "software"),
    AUTO("AUTO (OS DEFAULT)", null, null);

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

    public String resolveVideoHint(boolean isWindows) {
        return isWindows ? null : linuxVideoHint;
    }

    public String resolveRenderHint() {
        return renderDriverHint;
    }

    public GraphicsBackend next() {
        GraphicsBackend[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static GraphicsBackend fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return X11_VULKAN;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return X11_VULKAN;
        }
    }
}