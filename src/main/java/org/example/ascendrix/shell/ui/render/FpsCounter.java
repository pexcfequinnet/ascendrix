package org.example.ascendrix.shell.ui.render;

import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer.Align;

public final class FpsCounter {
    private static final long SAMPLE_WINDOW_NS = 500_000_000L; // update every 0.5s
    private static final float FONT_SIZE = 14f;
    private static final float PADDING   = 10f;

    private long accumNs = 0L;
    private int frames = 0;
    private String fpsText = "0";

    public void recordFrame(long dtNs) {
        if (dtNs <= 0L) return;
        accumNs += dtNs;
        frames++;

        if (accumNs >= SAMPLE_WINDOW_NS) {
            int fps = (int) Math.round((frames * 1_000_000_000.0) / accumNs);
            fpsText = Integer.toString(fps);
            accumNs = 0L;
            frames = 0;
        }
    }

    public void render(Sdl3UiRenderer ui, float physH) {
        float x = ui.toVirtualX(0f) + PADDING;
        float y = ui.toVirtualY(physH) - FONT_SIZE - PADDING;
        ui.drawText(fpsText, x, y, FONT_SIZE, Sdl3UiRenderer.TEXT_MUTED, Align.LEFT);
    }
}