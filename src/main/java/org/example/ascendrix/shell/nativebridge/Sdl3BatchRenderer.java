package org.example.ascendrix.shell.nativebridge;

import org.example.ascendrix.shell.ui.render.FractalPreset;
import org.example.ascendrix.shell.ui.render.Sdl3UiRenderer;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;

import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static org.example.ascendrix.shell.nativebridge.Sdl3Native.*;

public final class Sdl3BatchRenderer implements Sdl3UiRenderer {

    private static final float BASE_GLYPH_PX = 8.0f;

    private final MemorySegment renderer;
    private final MemorySegment rectBuf;
    private final FractalBackgroundEngine fractalEngine;
    private final ViewportTransform viewport = new ViewportTransform();

    public Sdl3BatchRenderer(MemorySegment renderer, Arena hostArena, FractalBackgroundEngine fractalEngine) {
        this.renderer = renderer;
        this.rectBuf = hostArena.allocate(SDL_FRECT_LAYOUT);
        this.fractalEngine = fractalEngine;
    }

    @Override
    public void beginFrame(float physicalWidth, float physicalHeight) {
        viewport.update(physicalWidth, physicalHeight);
        try {
            boolean ignoredScale = (boolean) SDL_SetRenderScale.invokeExact(renderer, 1.0f, 1.0f);
            boolean ignoredBlend = (boolean) SDL_SetRenderDrawBlendMode.invokeExact(renderer, SDL_BLENDMODE_BLEND);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    @Override
    public void fillBackdrop(int rgba) {
        try {
            setColor(rgba);
            boolean ignored = (boolean) SDL_RenderClear.invokeExact(renderer);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    @Override
    public void drawFractalBackdrop(FractalPreset preset) {
        fillBackdrop(BG_DARK);
        if (fractalEngine != null) {
            fractalEngine.render(
                    (preset != null) ? preset : FractalPreset.MENU,
                    viewport.physicalW,
                    viewport.physicalH
            );
        }
    }

    @Override
    public void fillRect(float vx, float vy, float vw, float vh, int rgba) {
        if (vw <= 0f || vh <= 0f) return;
        float px = viewport.toPhysicalX(vx);
        float py = viewport.toPhysicalY(vy);
        float pw = viewport.toPhysicalSize(vw);
        float ph = viewport.toPhysicalSize(vh);

        try {
            setColor(rgba);
            writeRect(px, py, pw, ph);
            boolean ignored = (boolean) SDL_RenderFillRect.invokeExact(renderer, rectBuf);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    @Override
    public void strokeRect(float vx, float vy, float vw, float vh, float thickness, int rgba) {
        if (vw <= 0f || vh <= 0f) return;
        float px = viewport.toPhysicalX(vx);
        float py = viewport.toPhysicalY(vy);
        float pw = viewport.toPhysicalSize(vw);
        float ph = viewport.toPhysicalSize(vh);
        float t = Math.max(1f, viewport.toPhysicalSize(thickness));

        try {
            setColor(rgba);
            if (t <= 1.25f) {
                writeRect(px, py, pw, ph);
                boolean ignored = (boolean) SDL_RenderRect.invokeExact(renderer, rectBuf);
            } else {
                // Top, Bottom, Left, Right border strips
                fillPhysicalRect(px, py, pw, t);
                fillPhysicalRect(px, py + ph - t, pw, t);
                fillPhysicalRect(px, py + t, t, Math.max(0f, ph - 2f * t));
                fillPhysicalRect(px + pw - t, py + t, t, Math.max(0f, ph - 2f * t));
            }
        } catch (Throwable t1) {
            throw new RuntimeException(t1);
        }
    }

    @Override
    public void drawText(String text, float vx, float vy, float sizePx, int rgba, Align align) {
        if (text == null || text.isEmpty()) return;

        float widthV = measureTextWidth(text, sizePx);
        float alignedVx = switch (align) {
            case LEFT -> vx;
            case CENTER -> vx - widthV * 0.5f;
            case RIGHT -> vx - widthV;
        };

        float px = viewport.toPhysicalX(alignedVx);
        float py = viewport.toPhysicalY(vy);
        float renderScale = Math.max(1.0f, viewport.toPhysicalSize(sizePx) / BASE_GLYPH_PX);

        try (Arena scratch = Arena.ofConfined()) {
            setColor(rgba);
            boolean ignoredScale = (boolean) SDL_SetRenderScale.invokeExact(renderer, renderScale, renderScale);
            MemorySegment cStr = scratch.allocateFrom(text, StandardCharsets.UTF_8);
            boolean ignoredText = (boolean) SDL_RenderDebugText.invokeExact(
                    renderer,
                    px / renderScale,
                    py / renderScale,
                    cStr
            );
            boolean ignoredReset = (boolean) SDL_SetRenderScale.invokeExact(renderer, 1.0f, 1.0f);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private float effectiveGlyphSizeV(float sizePx) {
        float physScale = Math.max(1.0f, viewport.toPhysicalSize(sizePx) / BASE_GLYPH_PX);
        return (physScale * BASE_GLYPH_PX) / Math.max(0.0001f, viewport.scale);
    }

    @Override
    public float measureTextWidth(String text, float sizePx) {
        if (text == null || text.isEmpty()) return 0f;
        return text.length() * effectiveGlyphSizeV(sizePx);
    }

    @Override
    public float toVirtualX(float physicalX) {
        return viewport.toVirtualX(physicalX);
    }

    @Override
    public float toVirtualY(float physicalY) {
        return viewport.toVirtualY(physicalY);
    }

    private void setColor(int rgba) throws Throwable {
        byte r = (byte) ((rgba >>> 24) & 0xFF);
        byte g = (byte) ((rgba >>> 16) & 0xFF);
        byte b = (byte) ((rgba >>> 8) & 0xFF);
        byte a = (byte) (rgba & 0xFF);
        boolean ignored = (boolean) SDL_SetRenderDrawColor.invokeExact(renderer, r, g, b, a);
    }

    private void writeRect(float x, float y, float w, float h) {
        rectBuf.set(JAVA_FLOAT, 0, x);
        rectBuf.set(JAVA_FLOAT, 4, y);
        rectBuf.set(JAVA_FLOAT, 8, w);
        rectBuf.set(JAVA_FLOAT, 12, h);
    }

    private void fillPhysicalRect(float x, float y, float w, float h) throws Throwable {
        if (w <= 0f || h <= 0f) return;
        writeRect(x, y, w, h);
        boolean ignored = (boolean) SDL_RenderFillRect.invokeExact(renderer, rectBuf);
    }
}