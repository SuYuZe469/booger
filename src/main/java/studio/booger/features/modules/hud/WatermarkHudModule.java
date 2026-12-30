package studio.booger.features.modules.hud;

import io.github.humbleui.skija.Font;
import studio.booger.Booger;
import studio.booger.util.BuildConfig;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.font.HudIcons;
import studio.booger.util.models.Timer;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.render.RoundedRect;
import studio.booger.util.render.RenderUtil;
import studio.booger.util.render.skia.SkiaFonts;
import studio.booger.util.render.skia.SkiaRuntime;
import studio.booger.util.render.skia.SkiaTextGlow;

import java.awt.Color;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class WatermarkHudModule extends HudModule {
    private static final float MIN_FADE_OPACITY = 0.25f;

    public final Setting<Mode> mode = mode("Mode", Mode.MODERN);
    public final Setting<ColorMode> colorMode = mode("ColorMode", ColorMode.NORMAL);
    public final Setting<Color> color = color("Color", new Color(116, 222, 222, 255));
    public final Setting<Color> secondColor = color("SecondColor", new Color(136, 65, 219, 255));
    public final Setting<Double> rainbowSpeed = num("RainbowSpeed", 2.6, 0.1, 10.0, 0.1);
    public final Setting<Double> fadeSpeed = num("FadeSpeed", 1.0, 0.1, 10.0, 0.1);
    public final Setting<Double> doubleSpeed = num("DoubleSpeed", 0.7000000000000001, 0.1, 10.0, 0.1);

    public final Setting<Boolean> animation = bool("Animation", true);
    public final Setting<Double> animSpeed = num("AnimSpeed", 200.0, 50.0, 800.0, 10.0);

    public final Setting<IconStyle> icon = mode("Icon", IconStyle.BOLT);
    public final Setting<IconPosition> iconPosition = mode("IconPosition", IconPosition.OUTSIDE);
    public final Setting<Boolean> background = bool("Background", true);
    public final Setting<Color> bgColor = color("BgColor", new Color(12, 8, 8, 91));
    public final Setting<Double> leftRadius = num("LeftRadius", 5.0, 0.0, 20.0, 0.5);
    public final Setting<Double> rightRadius = num("RightRadius", 5.0, 0.0, 20.0, 0.5);
    public final Setting<Boolean> blur = bool("Blur", true);
    public final Setting<Integer> blurRadius = num("BlurRadius", 8, 1, 20);
    public final Setting<Boolean> bloom = bool("Bloom", true);
    public final Setting<Color> bloomColor = color("BloomColor", new Color(9, 11, 12, 110));
    public final Setting<Integer> bloomRadius = num("BloomRadius", 10, 2, 24);
    public final Setting<Boolean> glow = bool("Glow", true);
    public final Setting<Double> glowRadius = num("GlowRadius", 3.0, 1.0, 12.0, 0.5);

    public final Setting<Boolean> showVersion = bool("ShowVersion", true);
    public final Setting<Boolean> showFps = bool("ShowFPS", true);
    public final Setting<Boolean> showPing = bool("ShowPing", true);
    public final Setting<Double> modern2Radius = num("Modern2Radius", 2.0, 0.0, 12.0, 0.5);

    private long modern2StatsTime;
    private String modern2Fps = "0";
    private String modern2Ping = "--";

    private final Timer animTimer = new Timer();
    private int charIndex = 1;
    private boolean deleting = false;
    private long pauseEndTime = 0L;
    private final Set<String> reportedRenderFailures = ConcurrentHashMap.newKeySet();

    public WatermarkHudModule() {
        super("Watermark", "Displays client watermark.", 100.0f, 10.0f);
        secondColor.setVisibility(value -> colorMode.getValue() == ColorMode.DOUBLE);
        rainbowSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.RAINBOW);
        fadeSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.FADE);
        doubleSpeed.setVisibility(value -> colorMode.getValue() == ColorMode.DOUBLE);
        animSpeed.setVisibility(value -> animation.getValue());

        icon.setVisibility(value -> mode.getValue() == Mode.MODERN);
        iconPosition.setVisibility(value -> mode.getValue() == Mode.MODERN && icon.getValue() != IconStyle.NONE);
        background.setVisibility(value -> mode.getValue() != Mode.LEGACY);
        bgColor.setVisibility(value -> mode.getValue() != Mode.LEGACY && background.getValue());
        leftRadius.setVisibility(value -> mode.getValue() == Mode.MODERN && background.getValue());
        rightRadius.setVisibility(value -> mode.getValue() == Mode.MODERN && background.getValue());
        blur.setVisibility(value -> mode.getValue() != Mode.LEGACY && background.getValue());
        blurRadius.setVisibility(value -> mode.getValue() != Mode.LEGACY && background.getValue() && blur.getValue());
        bloom.setVisibility(value -> mode.getValue() == Mode.MODERN && background.getValue());
        bloomColor.setVisibility(value -> mode.getValue() == Mode.MODERN && bloom.getValue());
        bloomRadius.setVisibility(value -> mode.getValue() == Mode.MODERN && bloom.getValue());
        glow.setVisibility(value -> mode.getValue() == Mode.MODERN);
        glowRadius.setVisibility(value -> mode.getValue() == Mode.MODERN && glow.getValue());
        showVersion.setVisibility(value -> mode.getValue() == Mode.MODERN2);
        showFps.setVisibility(value -> mode.getValue() == Mode.MODERN2);
        showPing.setVisibility(value -> mode.getValue() == Mode.MODERN2);
        modern2Radius.setVisibility(value -> mode.getValue() == Mode.MODERN2 && background.getValue());
    }

    @Override
    protected void render(Render2DEvent event) {
        super.render(event);
        if (nullCheck()) return;

        if (mode.getValue() == Mode.MODERN2) {
            renderModern2(event);
            return;
        }

        if (mode.getValue() == Mode.MODERN && SkiaRuntime.isAvailable()
                && renderModern(event)) return;

        renderLegacy(event);
    }

    private void renderModern2(Render2DEvent event) {
        updateModern2Stats();
        String fullName = BuildConfig.NAME == null || BuildConfig.NAME.isEmpty() ? "Booger" : BuildConfig.NAME;
        String name = getAnimatedName();
        String version = "v" + BuildConfig.VERSION;
        float pad = 6.0f;
        float gap = 8.0f;
        float lineHeight = FontRenderUtil.height();
        float panelHeight = lineHeight + 8.0f;

        float brandWidth = FontRenderUtil.width(fullName);
        float versionWidth = showVersion.getValue() ? 5.0f + FontRenderUtil.width(version) : 0.0f;
        float digitWidth = 0.0f;
        for (int digit = 0; digit <= 9; digit++) {
            digitWidth = Math.max(digitWidth, FontRenderUtil.width(Integer.toString(digit)));
        }
        float fpsNumberWidth = Math.max(digitWidth * 4.0f, FontRenderUtil.width(modern2Fps));
        float pingNumberWidth = Math.max(digitWidth * 4.0f, FontRenderUtil.width(modern2Ping));
        float fpsWidth = showFps.getValue() ? fpsNumberWidth + 3.0f + FontRenderUtil.width("fps") : 0.0f;
        float pingWidth = showPing.getValue() ? pingNumberWidth + 3.0f + FontRenderUtil.width("ms") : 0.0f;
        boolean stats = showFps.getValue() || showPing.getValue();
        float statsWidth = fpsWidth + pingWidth + (showFps.getValue() && showPing.getValue() ? gap : 0.0f);
        float panelWidth = pad * 2.0f + brandWidth + versionWidth + (stats ? gap * 2.0f + 1.0f + statsWidth : 0.0f);
        setWidth(panelWidth);
        setHeight(panelHeight);

        float x = Math.round(getX());
        float y = Math.round(getY());
        var context = event.getContext();
        if (background.getValue()) {
            float radius = Math.min(modern2Radius.getValue().floatValue(), Math.min(panelWidth, panelHeight) * 0.5f);
            if (blur.getValue()) {
                StrinovaBlur.drawRoundedRect(context, blurRadius.getValue(), x, y,
                        panelWidth, panelHeight, radius, bgColor.getValue().getRGB());
            } else {
                RoundedRect.fill(context, x, y, panelWidth, panelHeight, radius, bgColor.getValue().getRGB());
            }
        }

        float textY = y + 4.0f;
        float cursor = x + pad;
        boolean shadow = !background.getValue();
        FontRenderUtil.draw(context, name, cursor, textY, colorFor(), shadow);
        cursor += brandWidth;
        if (showVersion.getValue()) {
            FontRenderUtil.draw(context, version, cursor + 5.0f, textY, 0xFF9DA5AE, shadow);
            cursor += versionWidth;
        }
        if (stats) {
            cursor += gap;
            RenderUtil.rect(context, cursor, y + 4.0f, cursor + 1.0f, y + panelHeight - 4.0f, 0x40FFFFFF);
            cursor += gap + 1.0f;
        }
        if (showFps.getValue()) {
            drawModern2Stat(event, modern2Fps, "fps", cursor, textY, fpsNumberWidth, shadow);
            cursor += fpsWidth + gap;
        }
        if (showPing.getValue()) {
            drawModern2Stat(event, modern2Ping, "ms", cursor, textY, pingNumberWidth, shadow);
        }
    }

    private void drawModern2Stat(Render2DEvent event, String value, String unit,
                                 float x, float y, float numberWidth, boolean shadow) {
        FontRenderUtil.draw(event.getContext(), value, x + numberWidth - FontRenderUtil.width(value), y,
                0xFFE8EBEF, shadow);
        FontRenderUtil.draw(event.getContext(), unit, x + numberWidth + 3.0f, y, 0xFF9DA5AE, shadow);
    }

    private void updateModern2Stats() {
        long now = System.nanoTime();
        if (modern2StatsTime != 0L && now - modern2StatsTime < 250_000_000L) return;
        modern2StatsTime = now;
        modern2Fps = Integer.toString(Math.max(0, mc.getFps()));
        var connection = mc.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(mc.player.getUUID());
        modern2Ping = info == null || info.getLatency() < 0 ? "--" : Integer.toString(info.getLatency());
    }

    private boolean renderModern(Render2DEvent event) {
        try {
            var window = mc.getWindow();
            float scale = window.getWidth() / (float) window.getGuiScaledWidth();
            if (scale <= 0.0f) return false;
            float invScale = 1.0f / scale;
            Font textFont = SkiaFonts.font(scale);

            String glyph = icon.getValue() == IconStyle.NONE ? null : glyphOf(icon.getValue());
            String name = getAnimatedName();
            String info = BuildConfig.HASH + " " + BuildConfig.VERSION;
            int textColor = colorFor();
            int textGlow = textColor;
            int infoColor = withAlpha(textColor, 190);
            float glowRadiusPx = glow.getValue() ? glowRadius.getValue().floatValue() : 0.0f;

            float lineHeight = FontRenderUtil.height();
            float iconGui = lineHeight * 1.7f;
            Font iconFont = SkiaFonts.iconFontAt(Math.max(6, Math.round(iconGui * scale)));

            float textBox = (textFont.getMetrics().getDescent() - textFont.getMetrics().getAscent()) * invScale;
            float iconBox = (iconFont.getMetrics().getDescent() - iconFont.getMetrics().getAscent()) * invScale;
            float gap = 3.0f;
            float padLeft = 4.0f;
            float padRight = 8.0f;
            float padY = 2.0f;

            float nameW = textFont.measureTextWidth(name) * invScale;
            float infoW = textFont.measureTextWidth(" " + info) * invScale;
            float iconW = glyph == null ? 0.0f : iconFont.measureTextWidth(glyph) * invScale;
            boolean iconInside = glyph != null
                    && iconPosition.getValue() == IconPosition.INSIDE;

            float panelX;
            float textX;
            float panelW;
            float totalW;
            if (glyph == null) {
                panelX = getX();
                textX = panelX + padLeft;
                panelW = padLeft + nameW + infoW + padRight;
                totalW = panelW;
            } else if (iconInside) {
                panelX = getX();
                textX = panelX + padLeft + iconW + gap;
                panelW = padLeft + iconW + gap + nameW + infoW + padRight;
                totalW = panelW;
            } else {
                panelX = getX() + iconW + gap;
                textX = panelX + padLeft;
                panelW = padLeft + nameW + infoW + padRight;
                totalW = iconW + gap + panelW;
            }
            float panelY = getY();
            float panelH = iconGui + padY * 2.0f;

            setWidth(totalW);
            setHeight(panelH);

            float cornerNear = leftRadius.getValue().floatValue();
            float cornerFar = rightRadius.getValue().floatValue();

            if (background.getValue()) {
                int bgArgb = bgColor.getValue().getRGB();
                if (bloom.getValue()) {
                    StrinovaBlur.drawBloom(event.getContext(), bloomRadius.getValue(),
                            bloomColor.getValue().getRGB(),
                            List.of(new StrinovaBlur.BloomRect(panelX, panelY, panelW, panelH,
                                    cornerNear, cornerFar, cornerFar, cornerNear)));
                }
                if (blur.getValue()) {
                    StrinovaBlur.drawRoundedRectCorners(event.getContext(), blurRadius.getValue(),
                            panelX, panelY, panelW, panelH,
                            cornerNear, cornerFar, cornerFar, cornerNear, bgArgb);
                } else {
                    RoundedRect.fillCorners(event.getContext(), panelX, panelY, panelW, panelH,
                            cornerNear, cornerFar, cornerFar, cornerNear, bgArgb);
                }
            }

            if (glyph != null) {
                float iconTop = panelY + (panelH - iconBox) * 0.5f;
                float iconX = iconInside ? panelX + padLeft : getX();
                SkiaTextGlow.drawText(event.getContext(), iconFont, glyph, iconX, iconTop,
                        textColor, textGlow, glowRadiusPx, 1.0f, scale, "icon");
            }

            float fontOffset = Booger.fontManager != null ? Booger.fontManager.offset() : 0.0f;
            float glyphTop = panelY + (panelH - textBox) * 0.5f + fontOffset;
            float legacyTop = panelY + (panelH - lineHeight) * 0.5f + fontOffset;
            float cursor = textX;
            if (glow.getValue()) {
                SkiaTextGlow.drawText(event.getContext(), name, cursor, glyphTop,
                        textColor, textGlow, glowRadiusPx, 1.0f, scale);
            } else {
                FontRenderUtil.draw(event.getContext(), name, cursor, legacyTop, textColor, true);
            }
            cursor += nameW;
            if (glow.getValue()) {
                SkiaTextGlow.drawText(event.getContext(), " " + info, cursor, glyphTop,
                        infoColor, infoColor, glowRadiusPx, 0.7f, scale);
            } else {
                FontRenderUtil.draw(event.getContext(), " " + info, cursor, legacyTop, infoColor, true);
            }
            return true;
        } catch (Throwable t) {
            if (reportedRenderFailures.add(t.toString())) {
                Booger.LOGGER.warn("Watermark modern path failed, falling back to legacy", t);
            }
            return false;
        }
    }

    private static String glyphOf(IconStyle style) {
        return switch (style) {
            case BOLT -> HudIcons.FLASH;
            case FLAME -> HudIcons.WHATSHOT;
            case FLARE -> HudIcons.FLARE;
            case EQUALIZER -> HudIcons.GRAPHIC_EQ;
            case SPEED -> HudIcons.SPEED;
            case STARS -> HudIcons.STARS;
            case SHIELD -> HudIcons.SECURITY;
            case INFINITY -> HudIcons.ALL_INCLUSIVE;
            case NONE -> null;
        };
    }

    private void renderLegacy(Render2DEvent event) {

        String clientName = getAnimatedName();
        String watermarkText = clientName + "_" + BuildConfig.HASH + " " + BuildConfig.VERSION;

        setWidth(FontRenderUtil.width(watermarkText));
        setHeight(FontRenderUtil.height());

        FontRenderUtil.draw(event.getContext(), watermarkText, getX(), getY(), colorFor(), true);
    }

    private String getAnimatedName() {
        String fullName = BuildConfig.NAME;
        if (fullName == null || fullName.isEmpty()) {
            fullName = "Booger";
        }

        if (!animation.getValue() || fullName.length() <= 1) {
            return fullName;
        }

        long now = System.currentTimeMillis();
        long stepDelay = animSpeed.getValue().longValue();

        if (animTimer.passedMs(stepDelay)) {

            if (now >= pauseEndTime) {
                if (deleting) {
                    charIndex--;

                    if (charIndex <= 1) {
                        charIndex = 1;
                        deleting = false;
                        pauseEndTime = now + (stepDelay * 3L);
                    }
                } else {
                    charIndex++;

                    if (charIndex >= fullName.length()) {
                        charIndex = fullName.length();
                        deleting = true;
                        pauseEndTime = now + (stepDelay * 6L);
                    }
                }
                animTimer.reset();
            }
        }

        int safeIndex = Math.max(1, Math.min(fullName.length(), charIndex));
        return fullName.substring(0, safeIndex);
    }

    private int colorFor() {
        Color first = color.getValue();
        Color second = secondColor.getValue();
        return switch (colorMode.getValue()) {
            case NORMAL -> first.getRGB();
            case RAINBOW -> {
                float hue = (float) ((System.currentTimeMillis() / 5000.0 * rainbowSpeed.getValue()) % 1.0);
                yield withAlpha(Color.HSBtoRGB(hue, 0.85f, 1.0f), first.getAlpha());
            }
            case FADE -> {
                float opacity = MIN_FADE_OPACITY
                        + (1.0f - MIN_FADE_OPACITY) * pulse(fadeSpeed.getValue());
                yield withAlpha(first.getRGB(), Math.round(opacity * 255.0f));
            }
            case DOUBLE -> blend(first, second, pulse(doubleSpeed.getValue()));
        };
    }

    private static float pulse(double speed) {
        double seconds = System.currentTimeMillis() / 1000.0;
        return (float) ((Math.sin(seconds * speed * Math.PI * 2.0) + 1.0) * 0.5);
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

    public enum Mode {
        LEGACY,
        MODERN,
        MODERN2
    }

    public enum IconStyle {
        BOLT,
        FLAME,
        FLARE,
        EQUALIZER,
        SPEED,
        STARS,
        SHIELD,
        INFINITY,
        NONE
    }

    public enum IconPosition {
        OUTSIDE,
        INSIDE
    }

    public enum ColorMode {
        NORMAL,
        RAINBOW,
        FADE,
        DOUBLE
    }
}
