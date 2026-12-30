package studio.booger.util.font;

import studio.booger.Booger;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import static studio.booger.util.traits.Util.mc;

public final class Fonts {

    private static final Style MISANS = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("booger", "misans")));

    private Fonts() {
    }

    public static Component text(String value) {
        return Component.literal(value == null ? "" : value).setStyle(MISANS);
    }

    public static int width(String value) {
        return mc.font.width(text(value));
    }

    public static int height() {
        return mc.font.lineHeight;
    }

    public static void draw(GuiGraphics graphics, String value, float x, float y, int argb, boolean shadow) {
        graphics.drawString(mc.font, text(value), Math.round(x), Math.round(y), argb, shadow);
    }

    public static void drawCentred(GuiGraphics graphics, String value, float centreX, float y, int argb, boolean shadow) {
        draw(graphics, value, centreX - width(value) / 2.0f, y, argb, shadow);
    }

    public static String ellipsize(String value, int maxWidth) {
        if (value == null || value.isEmpty()) return "";
        if (width(value) <= maxWidth) return value;

        int ellipsis = width("...");
        if (maxWidth <= ellipsis) return "";

        int budget = maxWidth - ellipsis;
        int end = 0;
        int used = 0;
        while (end < value.length()) {
            int codePoint = value.codePointAt(end);
            int size = Character.charCount(codePoint);
            int advance = width(value.substring(end, end + size));
            if (used + advance > budget) break;
            used += advance;
            end += size;
        }
        return value.substring(0, end) + "...";
    }

    public static void drawSized(GuiGraphics graphics, String value, float x, float y,
                                 float logicalSize, int argb, boolean shadow) {
        FontRenderer renderer = sized(logicalSize);
        if (renderer == null) {
            draw(graphics, value, x, y, argb, shadow);
            return;
        }
        renderer.drawImmediately(graphics, value, Math.round(x), Math.round(y), argb, shadow);
    }

    public static void drawSizedCentred(GuiGraphics graphics, String value, float centreX, float y,
                                        float logicalSize, int argb, boolean shadow) {
        drawSized(graphics, value, centreX - sizedWidth(value, logicalSize) / 2.0f, y,
                logicalSize, argb, shadow);
    }

    public static int sizedWidth(String value, float logicalSize) {
        FontRenderer renderer = sized(logicalSize);
        return renderer == null ? width(value) : renderer.width(value);
    }

    public static int sizedHeight(float logicalSize) {
        FontRenderer renderer = sized(logicalSize);
        return renderer == null ? height() : renderer.height();
    }

    public static FontRenderer sized(float logicalSize) {
        return Booger.fontManager == null ? null : Booger.fontManager.misansRenderer(logicalSize);
    }

    public static FontRenderer icons(float logicalSize) {
        return Booger.fontManager == null ? null : Booger.fontManager.iconRenderer(logicalSize);
    }

    public static int iconWidth(String glyph, float logicalSize) {
        FontRenderer renderer = icons(logicalSize);
        return renderer == null ? 0 : renderer.width(glyph);
    }

    public static void icon(GuiGraphics graphics, String glyph, float centreX, float centreY,
                            float logicalSize, int argb) {
        FontRenderer renderer = icons(logicalSize);
        if (renderer == null) return;
        renderer.drawImmediately(graphics, glyph,
                Math.round(centreX - renderer.width(glyph) / 2.0f),
                Math.round(centreY - renderer.height() / 2.0f),
                argb, false);
    }
}
