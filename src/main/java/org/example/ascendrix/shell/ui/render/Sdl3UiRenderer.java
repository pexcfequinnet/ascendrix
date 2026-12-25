package org.example.ascendrix.shell.ui.render;

public interface Sdl3UiRenderer {

    enum Align { LEFT, CENTER, RIGHT }

    float VIRTUAL_WIDTH  = 1280f;
    float VIRTUAL_HEIGHT = 720f;

    // Shared Ascendrix UI Palette (0xRRGGBBAA)
    int BG_DARK         = 0x0B0E14FF;
    int CARD_BG         = 0x131823FF;
    int CARD_ELEVATED   = 0x1A2130FF;
    int BORDER_SUBTLE   = 0x2A3447FF;
    int BORDER_FOCUS    = 0x38BDF8FF;
    int ACCENT_CYAN     = 0x06B6D4FF;
    int ACCENT_BLUE     = 0x3B82F6FF;
    int ACCENT_GREEN    = 0x4ADE80FF;
    int ACCENT_RED      = 0xF87171FF;
    int ACCENT_GOLD     = 0xFACC15FF;
    int TEXT_PRIMARY    = 0xF1F5F9FF;
    int TEXT_SECONDARY  = 0x94A3B8FF;
    int TEXT_MUTED      = 0x64748BFF;

    /** Called once per frame with current swapchain pixel dimensions. */
    void beginFrame(float physicalWidth, float physicalHeight);

    /** Fills the entire physical swapchain regardless of aspect ratio (no black bars). */
    void fillBackdrop(int rgba);

    /** Draws the animated fractal backdrop across the physical swapchain. */
    default void drawFractalBackdrop(FractalPreset preset) {
        fillBackdrop(BG_DARK);
    }

    /** Draws in virtual 1280x720 coordinates, automatically scaled & centered to the window. */
    void fillRect(float vx, float vy, float vw, float vh, int rgba);
    void strokeRect(float vx, float vy, float vw, float vh, float thickness, int rgba);
    void drawText(String text, float vx, float vy, float sizePx, int rgba, Align align);
    float measureTextWidth(String text, float sizePx);

    /** Converts physical window mouse coordinates to virtual 1280x720 coordinates. */
    float toVirtualX(float physicalX);
    float toVirtualY(float physicalY);

    default void drawButton(String label, float vx, float vy, float vw, float vh,
                            int fillRgba, boolean hovered, boolean focused) {
        int bg = hovered ? brighten(fillRgba, 0.14f) : fillRgba;
        fillRect(vx, vy, vw, vh, bg);
        int border = (focused || hovered) ? TEXT_PRIMARY : BORDER_SUBTLE;
        strokeRect(vx, vy, vw, vh, focused ? 2.0f : 1.0f, border);
        drawText(label, vx + vw * 0.5f, vy + vh * 0.5f - 9f, 18f, TEXT_PRIMARY, Align.CENTER);
    }

    static boolean hitTest(float vx, float vy, float rx, float ry, float rw, float rh) {
        return vx >= rx && vx <= rx + rw && vy >= ry && vy <= ry + rh;
    }

    static int brighten(int rgba, float amount) {
        int r = Math.min(255, (int) (((rgba >>> 24) & 0xFF) * (1f + amount)));
        int g = Math.min(255, (int) (((rgba >>> 16) & 0xFF) * (1f + amount)));
        int b = Math.min(255, (int) (((rgba >>> 8) & 0xFF) * (1f + amount)));
        return (r << 24) | (g << 16) | (b << 8) | (rgba & 0xFF);
    }

    /** Utility for mapping physical swapchain pixels to centered virtual 1280x720 space. */
    final class ViewportTransform {
        public float physicalW = VIRTUAL_WIDTH;
        public float physicalH = VIRTUAL_HEIGHT;
        public float scale = 1f;
        public float offsetX = 0f;
        public float offsetY = 0f;

        public void update(float physW, float physH) {
            this.physicalW = Math.max(1f, physW);
            this.physicalH = Math.max(1f, physH);
            this.scale = Math.min(this.physicalW / VIRTUAL_WIDTH, this.physicalH / VIRTUAL_HEIGHT);
            this.offsetX = (this.physicalW - VIRTUAL_WIDTH * scale) * 0.5f;
            this.offsetY = (this.physicalH - VIRTUAL_HEIGHT * scale) * 0.5f;
        }

        public float toPhysicalX(float vx) { return offsetX + vx * scale; }
        public float toPhysicalY(float vy) { return offsetY + vy * scale; }
        public float toPhysicalSize(float vSize) { return vSize * scale; }
        public float toVirtualX(float px) { return (px - offsetX) / scale; }
        public float toVirtualY(float py) { return (py - offsetY) / scale; }
    }
}