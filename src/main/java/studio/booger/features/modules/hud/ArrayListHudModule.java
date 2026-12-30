package studio.booger.features.modules.hud;

import io.github.humbleui.skija.Font;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.gui.HudEditorScreen;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.RoundedRect;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.render.skia.SkiaFonts;
import studio.booger.util.render.skia.SkiaRuntime;
import studio.booger.util.render.skia.SkiaTextGlow;
import org.joml.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ArrayListHudModule extends HudModule {
    private static final long ANIMATION_MS = 180L;
    private static final float MIN_FADE_OPACITY = 0.25f;

    public final Setting<ColorMode> colorMode = mode("ColorMode", ColorMode.ASTOLFO);
    public final Setting<Color> color = color("Color", new Color(98, 228, 228, 255));
    public final Setting<Color> secondColor = color("SecondColor", new Color(116, 222, 222, 115));
    public final Setting<Double> rainbowSpeed = num("RainbowSpeed", 3.5000000000000004, 0.1, 10.0, 0.1);
    public final Setting<Double> fadeSpeed = num("FadeSpeed", 0.6, 0.1, 10.0, 0.1);
    public final Setting<Double> doubleSpeed = num("DoubleSpeed", 0.8, 0.1, 10.0, 0.1);
    public final Setting<AnimationMode> animationMode = mode("AnimationMode", AnimationMode.SLIDE);
    public final Setting<Double> spacing = num("Spacing", 0.0, 0.0, 10.0, 0.5);
    public final Setting<Boolean> rect = bool("Rect", true);
    public final Setting<Double> rectWidth = num("RectWidth", 1.0, 0.5, 5.0, 0.5);
    public final Setting<Boolean> glow = bool("Glow", true);
    public final Setting<Double> glowRadius = num("GlowRadius", 3.0, 1.0, 16.0, 0.5);
    public final Setting<Double> glowIntensity = num("GlowIntensity", 0.5, 0.1, 3.0, 0.1);
    public final Setting<Boolean> glowMatchText = bool("GlowMatchText", true);
    public final Setting<Color> glowColor = color("GlowColor", new Color(255, 255, 255, 160));
    public final Setting<SuffixColorMode> suffixColorMode = mode("SuffixColorMode", SuffixColorMode.CUSTOM);
    public final Setting<Color> suffixColor = color("SuffixColor", new Color(170, 170, 170, 255));

    public final Setting<Boolean> background = bool("Background", true);
    public final Setting<Color> bgColor = color("BgColor", new Color(0, 0, 0, 97));
    public final Setting<Double> bgRadius = num("BgRadius", 0.0, 0.0, 12.0, 0.5);
    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 8, 1, 20);
    public final Setting<Boolean> bloom = bool("Bloom", true);
    public final Setting<Color> bloomColor = color("BloomColor", new Color(10, 11, 12, 255));
    public final Setting<Integer> bloomRadius = num("BloomRadius", 11, 2, 24);

    private final Map<Module, Entry> entries = new IdentityHashMap<>();
    private final Set<String> reportedRenderFailures = ConcurrentHashMap.newKeySet();

    public ArrayListHudModule() {
        super("ArrayList", "Displays enabled modules from longest name to shortest.", 64.0f, 10.0f);
        pos.setValueNoEvent(new Vector2f(0.9458333f, 0.087037034f));
        secondColor.setVisibility(value -> colorMode.getValue() == ColorMode.DOUBLE);
        rainbowSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.RAINBOW || colorMode.getValue() == ColorMode.ASTOLFO);
        fadeSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.FADE);
        doubleSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.DOUBLE);
        rectWidth.setVisibility(value -> rect.getValue());
        glowRadius.setParent(glow);
        glowIntensity.setParent(glow);
        glowMatchText.setParent(glow);
        glowColor.setVisibility(value -> glow.getValue() && !glowMatchText.getValue());
        suffixColor.setVisibility(value -> suffixColorMode.getValue() == SuffixColorMode.CUSTOM);
        bgColor.setParent(background);
        bgRadius.setParent(background);
        blur.setParent(background);
        blurRadius.setParent(blur);
        bloom.setParent(background);
        bloomColor.setParent(bloom);
        bloomRadius.setParent(bloom);
    }

    @Override
    protected boolean isRightAligned() {
        return true;
    }

    @Override
    protected void render(Render2DEvent event) {
        List<Entry> visible = collectEntries();
        int lineHeight = FontRenderUtil.height();
        float rowSpacing = spacing.getValue().floatValue();
        float rowHeight = lineHeight + rowSpacing;
        float rWidth = rect.getValue() ? rectWidth.getValue().floatValue() : 0.0f;

        if (visible.isEmpty() && mc.screen instanceof HudEditorScreen) {
            String preview = "ArrayList";
            setWidth(FontRenderUtil.width(preview) + (int) Math.ceil(rWidth + 2));
            setHeight((int) Math.ceil(rowHeight));
            super.render(event);
            FontRenderUtil.draw(event.getContext(), preview, getX(), getY(), color.getValue().getRGB(), true);
            if (rect.getValue()) {
                float right = getX() + FontRenderUtil.width(preview) + 2.0f;
                event.getContext().fill((int) right, (int) getY(), (int) (right + rWidth), (int) (getY() + lineHeight), color.getValue().getRGB());
            }
            return;
        }

        boolean skiaPath = SkiaRuntime.isAvailable() && (glow.getValue() || background.getValue());
        if (skiaPath && renderModern(event, visible, lineHeight, rowHeight, rWidth)) return;

        renderLegacy(event, visible, lineHeight, rowHeight, rWidth);
    }

    private record RowLayout(Entry entry, float textWidth, float layoutX, int alpha, int textColor) {
    }

    private boolean renderModern(Render2DEvent event, List<Entry> visible, int lineHeight, float rowHeight, float rWidth) {
        try {
            var window = mc.getWindow();
            float scale = window.getWidth() / (float) window.getGuiScaledWidth();
            if (scale <= 0.0f) return false;
            Font font = SkiaFonts.font(scale);
            float invScale = 1.0f / scale;

            float glowRadiusPx = glow.getValue() ? glowRadius.getValue().floatValue() : 0.0f;
            float intensity = glow.getValue() ? glowIntensity.getValue().floatValue() : 0.0f;
            float insetX = 3.0f;
            float rectAllowance = rect.getValue() ? rWidth + 2.0f : 0.0f;
            float fontOffset = Booger.fontManager != null ? Booger.fontManager.offset() : 0.0f;

            int maxTextWidth = 0;
            for (Entry entry : visible) {
                maxTextWidth = Math.max(maxTextWidth, Math.round(font.measureTextWidth(entry.text) * invScale));
            }

            float x = getX();
            float y = getY();
            float contentWidth = maxTextWidth + rectAllowance;

            setWidth(Math.round(contentWidth));
            setHeight(Math.max(lineHeight, Math.round(rowHeight * visible.size())));
            super.render(event);

            float right = x + contentWidth - rectAllowance;
            int customGlow = glowColor.getValue().getRGB();

            List<RowLayout> rows = new ArrayList<>(visible.size());
            int firstDrawn = -1;
            int lastDrawn = -1;
            float rowY = y;
            for (Entry entry : visible) {
                if (entry.progress > 0.001f) {
                    float textWidth = font.measureTextWidth(entry.text) * invScale;
                    float layoutX = right - textWidth;
                    int alpha = 255;
                    if (animationMode.getValue() == AnimationMode.FADE) {
                        alpha = Math.round(255.0f * entry.progress);
                    }
                    int textColor = withAlpha(colorFor(rows.size()), alpha);
                    rows.add(new RowLayout(entry, textWidth, layoutX, alpha, textColor));
                    if (firstDrawn == -1) firstDrawn = rows.size() - 1;
                    lastDrawn = rows.size() - 1;
                }
                rowY += rowHeight;
            }

            if (background.getValue() && !rows.isEmpty()) {
                Color bgColorValue = bgColor.getValue();
                float cornerRadius = bgRadius.getValue().floatValue();
                rowY = y;
                List<StrinovaBlur.BloomRect> bloomRects = bloom.getValue() ? new ArrayList<>(rows.size()) : List.of();

                for (int index = 0; index < rows.size(); index++) {
                    RowLayout row = rows.get(index);
                    int bgAlpha = Math.round(bgColorValue.getAlpha() * (row.alpha() / 255.0f));
                    int bgArgb = withAlpha(bgColorValue.getRGB(), bgAlpha);
                    float bgX = row.layoutX() - insetX;

                    float bgWidth = row.textWidth() + rectAllowance + insetX + (rect.getValue() ? 0.0f : 2.0f);

                    float topLeft = cornerRadius;
                    float topRight = index == firstDrawn ? cornerRadius : 0.0f;
                    float bottomRight = index == lastDrawn ? cornerRadius : 0.0f;
                    float bottomLeft = cornerRadius;

                    if (blur.getValue()) {
                        StrinovaBlur.drawRoundedRectCorners(event.getContext(), blurRadius.getValue(),
                                bgX, rowY, bgWidth, rowHeight,
                                topLeft, topRight, bottomRight, bottomLeft, bgArgb);
                    } else {
                        RoundedRect.fillCorners(event.getContext(), bgX, rowY, bgWidth, rowHeight,
                                topLeft, topRight, bottomRight, bottomLeft, bgArgb);
                    }
                    if (bloomRects instanceof ArrayList<StrinovaBlur.BloomRect> list) {
                        list.add(new StrinovaBlur.BloomRect(bgX, rowY, bgWidth, rowHeight,
                                topLeft, topRight, bottomRight, bottomLeft));
                    }
                    rowY += rowHeight;
                }

                if (!bloomRects.isEmpty()) {
                    StrinovaBlur.drawBloom(event.getContext(), bloomRadius.getValue(),
                            bloomColor.getValue().getRGB(), bloomRects);
                }
            }

            rowY = y;
            for (int index = 0; index < rows.size(); index++) {
                RowLayout row = rows.get(index);
                float tx = row.layoutX();
                if (animationMode.getValue() == AnimationMode.SLIDE) {
                    tx += row.textWidth() * (1.0f - row.entry().progress);
                }
                int textColor = row.textColor();

                if (rect.getValue()) {
                    int barGlow = glowMatchText.getValue() ? textColor : withAlpha(customGlow, row.alpha());
                    SkiaTextGlow.drawBar(event.getContext(), right + 2.0f, rowY, rWidth, lineHeight,
                            rWidth * 0.5f, textColor, barGlow, glowRadiusPx, intensity, scale);
                }

                if (glow.getValue()) {
                    int nameGlow = glowMatchText.getValue() ? textColor : withAlpha(customGlow, row.alpha());
                    int suffixArgb = suffixColorMode.getValue() == SuffixColorMode.CUSTOM
                            ? withAlpha(suffixColor.getValue().getRGB(), row.alpha()) : textColor;
                    int suffixGlow = glowMatchText.getValue() ? suffixArgb : withAlpha(customGlow, row.alpha());
                    float glyphTop = SkiaTextGlow.glyphTop(font, scale, rowY, lineHeight, fontOffset);
                    float cursor = tx;
                    SkiaTextGlow.drawText(event.getContext(), row.entry().name, cursor, glyphTop,
                            textColor, nameGlow, glowRadiusPx, intensity, scale);
                    if (row.entry().suffix != null) {
                        cursor += font.measureTextWidth(row.entry().name) * invScale;
                        SkiaTextGlow.drawText(event.getContext(), row.entry().suffix, cursor, glyphTop,
                                suffixArgb, suffixGlow, glowRadiusPx, intensity, scale);
                    }
                } else {
                    int suffixArgb = suffixColorMode.getValue() == SuffixColorMode.CUSTOM
                            ? withAlpha(suffixColor.getValue().getRGB(), row.alpha()) : textColor;
                    float cursor = tx;
                    FontRenderUtil.draw(event.getContext(), row.entry().name, cursor, rowY + fontOffset, textColor, true);
                    if (row.entry().suffix != null) {
                        cursor += FontRenderUtil.width(row.entry().name);
                        FontRenderUtil.draw(event.getContext(), row.entry().suffix, cursor, rowY + fontOffset, suffixArgb, true);
                    }
                }
                rowY += rowHeight;
            }
            return true;
        } catch (Throwable t) {
            if (reportedRenderFailures.add(t.toString())) {
                Booger.LOGGER.warn("ArrayList modern path failed, falling back to legacy rendering", t);
            }
            return false;
        }
    }

    private void renderLegacy(Render2DEvent event, List<Entry> visible, int lineHeight, float rowHeight, float rWidth) {
        int maxTextWidth = 0;
        for (Entry entry : visible) {
            maxTextWidth = Math.max(maxTextWidth, FontRenderUtil.width(entry.text));
        }

        setWidth(maxTextWidth + (rect.getValue() ? (int) Math.ceil(rWidth + 2) : 0));
        setHeight(Math.max(lineHeight, (int) Math.ceil(rowHeight * visible.size())));
        super.render(event);

        float y = getY();

        float right = getX() + getWidth() - (rect.getValue() ? (rWidth + 2.0f) : 0.0f);

        for (int index = 0; index < visible.size(); index++) {
            Entry entry = visible.get(index);
            int textWidth = FontRenderUtil.width(entry.text);
            float progress = entry.progress;
            float x = right - textWidth;
            int alpha = 255;

            switch (animationMode.getValue()) {
                case FADE -> alpha = Math.round(255.0f * progress);
                case SLIDE -> x += textWidth * (1.0f - progress);
                case NONE -> {}
            }

            if (progress > 0.001f) {
                int currentColor = withAlpha(colorFor(index), alpha);

                if (background.getValue()) {
                    int bgAlpha = Math.round(bgColor.getValue().getAlpha() * (alpha / 255.0f));
                    int currentBg = withAlpha(bgColor.getValue().getRGB(), bgAlpha);
                    event.getContext().fill(
                            (int) (x - 2),
                            (int) y,
                            (int) (right + (rect.getValue() ? rWidth + 2.0f : 0.0f)),
                            (int) (y + lineHeight),
                            currentBg
                    );
                }

                FontRenderUtil.draw(event.getContext(), entry.text, x, y, currentColor, true);

                if (rect.getValue()) {
                    float rectX = right + 2.0f;
                    event.getContext().fill(
                            (int) rectX,
                            (int) y,
                            (int) (rectX + rWidth),
                            (int) (y + lineHeight),
                            currentColor
                    );
                }
            }

            y += rowHeight;
        }
    }

    private List<Entry> collectEntries() {
        long now = System.currentTimeMillis();
        if (Booger.moduleManager == null) return List.of();

        for (Module module : Booger.moduleManager.getModules()) {
            if (module == this) continue;

            Entry entry = entries.computeIfAbsent(module, Entry::new);
            entry.updateText(module);
            entry.update(module.isEnabled() && module.isDrawn() && !module.hidden,
                    animationMode.getValue(), now);
        }

        entries.entrySet().removeIf(entry -> entry.getKey() == this
                || !Booger.moduleManager.getModules().contains(entry.getKey())
                || !entry.getValue().active && entry.getValue().progress <= 0.001f);

        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.active || entry.progress > 0.001f) result.add(entry);
        }
        result.sort(Comparator.comparingInt((Entry entry) -> FontRenderUtil.width(entry.text)).reversed()
                .thenComparing(entry -> entry.text));
        return result;
    }

    private int colorFor(int index) {
        Color first = color.getValue();
        Color second = secondColor.getValue();
        return switch (colorMode.getValue()) {
            case NORMAL -> first.getRGB();

            case RAINBOW -> {
                float hue = (float) ((System.currentTimeMillis() / 5000.0 * rainbowSpeed.getValue()
                        + index * 0.075) % 1.0);
                int rgb = Color.HSBtoRGB(hue, 0.85f, 1.0f);
                yield withAlpha(rgb, first.getAlpha());
            }

            case ASTOLFO -> {
                double speed = Math.max(0.1, rainbowSpeed.getValue()) * 1000.0;
                float hue = (float) (((System.currentTimeMillis() + (index * 130L)) % (int) speed) / speed);
                if (hue > 0.5f) {
                    hue = 1.0f - hue;
                }
                hue += 0.5f;
                int rgb = Color.HSBtoRGB(hue, 0.65f, 1.0f);
                yield withAlpha(rgb, first.getAlpha());
            }

            case FADE -> {
                float pulse = pulse(fadeSpeed.getValue(), 0.0f);
                float opacity = MIN_FADE_OPACITY + (1.0f - MIN_FADE_OPACITY) * pulse;
                yield withAlpha(first.getRGB(), Math.round(opacity * 255.0f));
            }
            case DOUBLE -> blend(first, second, pulse(doubleSpeed.getValue(), index * 0.16f));
        };
    }

    private static float pulse(double speed, float offset) {
        double seconds = System.currentTimeMillis() / 1000.0;
        return (float) ((Math.sin((seconds * speed + offset) * Math.PI * 2.0) + 1.0) * 0.5);
    }

    private static int blend(Color first, Color second, float amount) {
        float progress = Math.max(0.0f, Math.min(1.0f, amount));
        int red = Math.round(first.getRed() + (second.getRed() - first.getRed()) * progress);
        int green = Math.round(first.getGreen() + (second.getGreen() - first.getGreen()) * progress);
        int blue = Math.round(first.getBlue() + (second.getBlue() - first.getBlue()) * progress);
        int alpha = Math.round(first.getAlpha() + (second.getAlpha() - first.getAlpha()) * progress);
        return new Color(red, green, blue, alpha).getRGB();
    }

    private static int withAlpha(int color, int alphaMultiplier) {
        int originalAlpha = color >>> 24;
        int alpha = Math.round(originalAlpha * Math.max(0, Math.min(255, alphaMultiplier)) / 255.0f);
        return color & 0x00FFFFFF | alpha << 24;
    }

    public enum ColorMode {
        NORMAL,
        RAINBOW,
        ASTOLFO,
        FADE,
        DOUBLE
    }

    public enum AnimationMode {
        NONE,
        FADE,
        SLIDE
    }

    public enum SuffixColorMode {
        FOLLOW,
        CUSTOM
    }

    private static final class Entry {
        private String text;
        private String name;
        private String suffix;
        private boolean active;
        private float progress;
        private long lastUpdate;

        private Entry(Module module) {
            updateText(module);
            lastUpdate = System.currentTimeMillis();
        }

        private void updateText(Module module) {
            name = module.getDisplayName();
            String info = module.getDisplayInfo();
            suffix = info == null || info.isBlank() ? null : " [" + info + "]";
            text = suffix == null ? name : name + suffix;
        }

        private void update(boolean targetActive, AnimationMode animation, long now) {
            long elapsed = Math.max(0L, now - lastUpdate);
            lastUpdate = now;
            active = targetActive;

            float target = targetActive ? 1.0f : 0.0f;
            if (animation == AnimationMode.NONE) {
                progress = target;
                return;
            }

            float step = Math.min(1.0f, elapsed / (float) ANIMATION_MS);
            if (progress < target) progress = Math.min(target, progress + step);
            else if (progress > target) progress = Math.max(target, progress - step);
        }
    }
}
