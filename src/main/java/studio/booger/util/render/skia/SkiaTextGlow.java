package studio.booger.util.render.skia;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.humbleui.skija.Bitmap;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontMetrics;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.Rect;
import io.github.humbleui.types.RRect;
import studio.booger.Booger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class SkiaTextGlow {
    private static final int MAX_CACHE = 128;
    private static final AtomicLong TEXTURE_SERIAL = new AtomicLong();
    private static final Set<String> REPORTED_FAILURES = ConcurrentHashMap.newKeySet();

    private static final LinkedHashMap<String, MaskPair> CACHE = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, MaskPair> eldest) {
            if (size() <= MAX_CACHE) return false;

            PENDING_RELEASE.add(eldest.getValue());
            return true;
        }
    };

    private static final List<MaskPair> PENDING_RELEASE = new ArrayList<>();

    private static final Map<String, MaskPair> ICON_CACHE = new java.util.HashMap<>();

    private static void releasePending() {
        if (PENDING_RELEASE.isEmpty()) return;
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        for (MaskPair pair : PENDING_RELEASE) {
            if (pair.glowId() != null) textures.release(pair.glowId());
            if (pair.coreId() != null) textures.release(pair.coreId());
        }
        PENDING_RELEASE.clear();
    }

    private record MaskPair(Identifier glowId, Identifier coreId, int width, int height, int pad, float scale) {
    }

    private interface Shape {
        void draw(Canvas canvas, Paint paint);
    }

    private SkiaTextGlow() {
    }

    public static void drawText(GuiGraphics graphics, String text, float x, float glyphBoxTop,
                                int textColor, int glowColor, float glowRadius, float glowIntensity, float scale) {
        drawText(graphics, SkiaFonts.font(scale), text, x, glyphBoxTop,
                textColor, glowColor, glowRadius, glowIntensity, scale, SkiaFonts.currentPath());
    }

    public static void drawText(GuiGraphics graphics, Font font, String text, float x, float glyphBoxTop,
                                int textColor, int glowColor, float glowRadius, float glowIntensity,
                                float scale, String fontKey) {
        if (!SkiaRuntime.isAvailable() || text == null || text.isEmpty()) return;
        releasePending();
        try {
            float intensity = clampIntensity(glowIntensity);

            boolean iconFace = "icon".equals(fontKey);
            Font face = iconFace ? font : SkiaFonts.font(scale);
            String key = (iconFace ? "icon|" : "text|") + text + '|' + fontKey + '|' + Math.round(face.getSize())
                    + '|' + parameterKey(glowRadius, intensity, scale);
            MaskPair pair = iconFace ? ICON_CACHE.get(key) : CACHE.get(key);
            if (pair == null) {
                pair = rasterizeText(key, font, text, glowRadius, intensity, scale);
                if (pair == null) return;
                if (iconFace) {
                    if (ICON_CACHE.size() >= 24) {
                        TextureManager textures = Minecraft.getInstance().getTextureManager();
                        for (MaskPair stale : ICON_CACHE.values()) {
                            if (stale.glowId() != null) textures.release(stale.glowId());
                            if (stale.coreId() != null) textures.release(stale.coreId());
                        }
                        ICON_CACHE.clear();
                    }
                    ICON_CACHE.put(key, pair);
                } else {
                    CACHE.put(key, pair);
                }
            }
            blitPair(graphics, pair, x, glyphBoxTop, textColor, glowColor);
        } catch (Throwable t) {
            reportFailure(t);
        }
    }

    public static void drawBar(GuiGraphics graphics, float x, float y, float width, float height, float radius,
                               int color, int glowColor, float glowRadius, float glowIntensity, float scale) {
        if (!SkiaRuntime.isAvailable() || width <= 0.0f || height <= 0.0f) return;
        releasePending();
        try {
            float intensity = clampIntensity(glowIntensity);
            String key = "bar|" + Math.round(width * scale) + 'x' + Math.round(height * scale)
                    + '|' + Math.round(radius * 100.0f)
                    + '|' + parameterKey(glowRadius, intensity, scale);
            MaskPair pair = CACHE.get(key);
            if (pair == null) {
                pair = rasterizeBar(key, width, height, radius, glowRadius, intensity, scale);
                if (pair == null) return;
                CACHE.put(key, pair);
            }
            blitPair(graphics, pair, x, y, color, glowColor);
        } catch (Throwable t) {
            reportFailure(t);
        }
    }

    public static void drawStarProgress(GuiGraphics graphics, float centerX, float centerY, float radiusGui,
                                        float fillFraction, int fillColor, int trackColor, int glowColor,
                                        float glowRadius, float glowIntensity, float scale) {
        if (!SkiaRuntime.isAvailable() || radiusGui <= 0.0f) return;
        releasePending();
        try {
            float intensity = clampIntensity(glowIntensity);
            float radius = radiusGui * scale;
            float sigma = Math.max(0.5f, glowRadius * scale);
            int pad = (int) Math.ceil(sigma * 3.0f) + 2;
            int content = Math.max(1, (int) Math.ceil(radius * 2.0f));
            int width = content + pad * 2;
            int height = content + pad * 2;
            float cx = width * 0.5f;
            float cy = height * 0.5f;

            String base = "star|" + Math.round(radius) + "|" + parameterKey(glowRadius, intensity, scale);
            MaskPair full = CACHE.get(base);
            if (full == null) {
                full = rasterizeMasks(base, width, height, pad, scale, glowRadius, intensity,
                        (canvas, paint) -> drawStarPath(canvas, paint, cx, cy, radius));
                if (full == null) return;
                CACHE.put(base, full);
            }

            int steps = 240;
            float fill = Math.max(0.0f, Math.min(1.0f, fillFraction));
            int step = Math.round(fill * steps);
            Identifier fillCore = null;
            if (step > 0) {
                float sweep = step / (float) steps * 360.0f;
                String fillKey = "starFill|" + Math.round(radius) + "|" + step + "|"
                        + parameterKey(glowRadius, intensity, scale);
                MaskPair fillPair = CACHE.get(fillKey);
                if (fillPair == null) {
                    Identifier core = rasterizeMask(fillKey + "|core", false, width, height, pad, scale,
                            glowRadius, intensity, (canvas, paint) -> {
                                canvas.save();
                                Path wedge = new Path();
                                wedge.moveTo(cx, cy);
                                wedge.arcTo(Rect.makeLTRB(cx - radius * 1.5f, cy - radius * 1.5f,
                                        cx + radius * 1.5f, cy + radius * 1.5f), -90.0f, sweep, false);
                                wedge.closePath();
                                canvas.clipPath(wedge, true);
                                drawStarPath(canvas, paint, cx, cy, radius);
                                canvas.restore();
                                wedge.close();
                            });
                    if (core == null) return;
                    fillPair = new MaskPair(null, core, width, height, pad, scale);
                    CACHE.put(fillKey, fillPair);
                }
                fillCore = fillPair.coreId();
            }

            float invScale = 1.0f / scale;
            int w = Math.round(width * invScale);
            int h = Math.round(height * invScale);
            int bx = Math.round(centerX - width * 0.5f * invScale);
            int by = Math.round(centerY - height * 0.5f * invScale);
            if (full.glowId() != null && intensity > 0.0f) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, full.glowId(), bx, by, 0.0f, 0.0f,
                        w, h, width, height, width, height, glowColor);
            }
            graphics.blit(RenderPipelines.GUI_TEXTURED, full.coreId(), bx, by, 0.0f, 0.0f,
                    w, h, width, height, width, height, trackColor);
            if (fillCore != null) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, fillCore, bx, by, 0.0f, 0.0f,
                        w, h, width, height, width, height, fillColor);
            }
        } catch (Throwable t) {
            reportFailure(t);
        }
    }

    private static void drawStarPath(Canvas canvas, Paint paint, float cx, float cy, float radius) {
        Path path = new Path();
        for (int i = 0; i < 12; i++) {
            double angle = Math.toRadians(-90.0 + i * 30.0);
            float r = (i % 2 == 0) ? radius : radius * 0.5774f;
            float x = cx + (float) Math.cos(angle) * r;
            float y = cy + (float) Math.sin(angle) * r;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.closePath();
        canvas.drawPath(path, paint);
        path.close();
    }

    public static float glyphTop(Font font, float scale, float rowTop, float rowHeight, float fontOffset) {
        FontMetrics metrics = font.getMetrics();
        float glyphBox = (metrics.getDescent() - metrics.getAscent()) / scale;
        return rowTop + Math.max(0.0f, (rowHeight - glyphBox) * 0.5f) + fontOffset;
    }

    private static void blitPair(GuiGraphics graphics, MaskPair pair, float x, float y, int coreColor, int glowColor) {
        float invScale = 1.0f / pair.scale();
        int w = Math.round(pair.width() * invScale);
        int h = Math.round(pair.height() * invScale);
        int bx = Math.round(x - pair.pad() * invScale);
        int by = Math.round(y - pair.pad() * invScale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, pair.glowId(), bx, by, 0.0f, 0.0f,
                w, h, pair.width(), pair.height(), pair.width(), pair.height(), glowColor);
        graphics.blit(RenderPipelines.GUI_TEXTURED, pair.coreId(), bx, by, 0.0f, 0.0f,
                w, h, pair.width(), pair.height(), pair.width(), pair.height(), coreColor);
    }

    private static MaskPair rasterizeText(String key, Font font, String text,
                                          float glowRadius, float intensity, float scale) {
        float textWidth = font.measureTextWidth(text);
        FontMetrics metrics = font.getMetrics();
        float textHeight = metrics.getDescent() - metrics.getAscent();
        float sigma = Math.max(0.5f, glowRadius * scale);
        int pad = (int) Math.ceil(sigma * 3.0f) + 2;
        int width = Math.max(1, (int) Math.ceil(textWidth) + pad * 2);
        int height = Math.max(1, (int) Math.ceil(textHeight) + pad * 2);

        float baseline = pad - metrics.getAscent();
        return rasterizeMasks(key, width, height, pad, scale, glowRadius, intensity,
                (canvas, paint) -> canvas.drawString(text, pad, baseline, font, paint));
    }

    private static MaskPair rasterizeBar(String key, float guiWidth, float guiHeight, float guiRadius,
                                         float glowRadius, float intensity, float scale) {
        float sigma = Math.max(0.5f, glowRadius * scale);
        int pad = (int) Math.ceil(sigma * 3.0f) + 2;
        int barWidth = Math.max(1, Math.round(guiWidth * scale));
        int barHeight = Math.max(1, Math.round(guiHeight * scale));
        float radius = Math.max(0.0f, Math.min(guiRadius, Math.min(guiWidth, guiHeight) * 0.5f)) * scale;
        RRect bar = RRect.makeLTRB(pad, pad, pad + barWidth, pad + barHeight, radius);
        return rasterizeMasks(key, barWidth + pad * 2, barHeight + pad * 2, pad, scale, glowRadius, intensity,
                (canvas, paint) -> canvas.drawRRect(bar, paint));
    }

    private static MaskPair rasterizeMasks(String key, int width, int height, int pad, float scale,
                                           float glowRadius, float intensity, Shape shape) {
        Identifier glowId = rasterizeMask(key + "|glow", true, width, height, pad, scale, glowRadius, intensity, shape);
        Identifier coreId = rasterizeMask(key + "|core", false, width, height, pad, scale, glowRadius, intensity, shape);
        if (glowId == null || coreId == null) {
            TextureManager textures = Minecraft.getInstance().getTextureManager();
            if (glowId != null) textures.release(glowId);
            if (coreId != null) textures.release(coreId);
            return null;
        }
        return new MaskPair(glowId, coreId, width, height, pad, scale);
    }

    private static Identifier rasterizeMask(String key, boolean glowPass, int width, int height, int pad,
                                            float scale, float glowRadius, float intensity, Shape shape) {
        float sigma = Math.max(0.5f, glowRadius * scale);
        int snap = Math.max(1, Math.round(scale));
        width = (width + snap - 1) / snap * snap;
        height = (height + snap - 1) / snap * snap;
        ImageInfo info = new ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL, null);

        Identifier id;
        try (Surface surface = Surface.makeRaster(info)) {
            Canvas canvas = surface.getCanvas();
            canvas.clear(0x00000000);
            if (glowPass) {
                if (intensity > 0.0f) {

                    int passes = intensity > 1.0f ? 2 : 1;
                    try (Paint outer = new Paint()) {
                        outer.setAntiAlias(true);
                        outer.setColor(0xFFFFFFFF);
                        outer.setAlphaf(Math.min(1.0f, intensity));
                        outer.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, sigma * 1.25f));
                        for (int i = 0; i < passes; i++) {
                            shape.draw(canvas, outer);
                        }
                    }
                    try (Paint inner = new Paint()) {
                        inner.setAntiAlias(true);
                        inner.setColor(0xFFFFFFFF);
                        inner.setAlphaf(Math.min(1.0f, intensity * 0.8f));
                        inner.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, sigma));
                        shape.draw(canvas, inner);
                    }
                }
            } else {
                try (Paint fill = new Paint()) {
                    fill.setAntiAlias(true);
                    fill.setColor(0xFFFFFFFF);
                    shape.draw(canvas, fill);
                }
            }
            id = uploadMask(surface, info, glowPass ? "glow" : "core");
        }
        return id;
    }

    private static Identifier uploadMask(Surface surface, ImageInfo info, String label) {
        byte[] pixels;
        Bitmap bitmap = new Bitmap();
        try {
            if (!bitmap.allocPixels(info)) return null;
            if (!surface.readPixels(bitmap, 0, 0)) return null;
            pixels = bitmap.readPixels();
        } finally {
            bitmap.close();
        }
        if (pixels == null) return null;

        NativeImage image = new NativeImage(info.getWidth(), info.getHeight(), false);
        writeStraight(pixels, image);

        Identifier id = Identifier.fromNamespaceAndPath("booger",
                "skia_glow/" + label + "-" + TEXTURE_SERIAL.incrementAndGet());

        Minecraft.getInstance().getTextureManager().register(id,
                new DynamicTexture(() -> "Booger Skia " + label + " mask", image));
        return id;
    }

    private static void writeStraight(byte[] premul, NativeImage target) {
        long pointer = target.getPointer();
        int count = target.getWidth() * target.getHeight();
        for (int i = 0, p = 0; i < count; i++, p += 4) {
            int a = premul[p + 3] & 0xFF;
            int r, g, b;
            if (a == 0) {
                r = 0;
                g = 0;
                b = 0;
            } else if (a == 255) {
                r = premul[p] & 0xFF;
                g = premul[p + 1] & 0xFF;
                b = premul[p + 2] & 0xFF;
            } else {
                r = Math.min(255, (premul[p] & 0xFF) * 255 / a);
                g = Math.min(255, (premul[p + 1] & 0xFF) * 255 / a);
                b = Math.min(255, (premul[p + 2] & 0xFF) * 255 / a);
            }
            MemoryUtil.memPutInt(pointer + (long) i * 4L, (a << 24) | (b << 16) | (g << 8) | r);
        }
    }

    private static String parameterKey(float glowRadius, float intensity, float scale) {
        return Math.round(glowRadius * 100.0f) + "|" + Math.round(intensity * 100.0f)
                + "|" + Math.round(scale * 100.0f);
    }

    private static float clampIntensity(float glowIntensity) {
        return Math.max(0.0f, Math.min(3.0f, glowIntensity));
    }

    private static void reportFailure(Throwable t) {
        if (REPORTED_FAILURES.add(t.toString())) {
            Booger.LOGGER.warn("Skia glow rendering failed, suppressing repeats", t);
        }
    }
}
