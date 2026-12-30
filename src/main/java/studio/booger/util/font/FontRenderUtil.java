package studio.booger.util.font;

import studio.booger.Booger;
import studio.booger.manager.FontManager;
import studio.booger.util.render.ScissorUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.Optional;

import static studio.booger.util.traits.Util.mc;

public final class FontRenderUtil {
    private FontRenderUtil() {
    }

    private static boolean isWideScript(int codePoint) {
        return (codePoint >= 0x2E80 && codePoint <= 0x9FFF)
                || (codePoint >= 0xAC00 && codePoint <= 0xD7AF)
                || (codePoint >= 0xF900 && codePoint <= 0xFAFF)
                || (codePoint >= 0xFF00 && codePoint <= 0xFFEF);
    }

    private static boolean hasWideScript(String text) {
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            if (isWideScript(codePoint)) return true;
            i += Character.charCount(codePoint);
        }
        return false;
    }

    private static void eachRun(String text, java.util.function.BiConsumer<String, Boolean> sink) {
        int start = 0;
        Boolean runWide = null;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int step = Character.charCount(codePoint);
            boolean wide = isWideScript(codePoint);
            if (runWide == null) {
                runWide = wide;
            } else if (wide != runWide) {
                sink.accept(text.substring(start, i), runWide);
                start = i;
                runWide = wide;
            }
            i += step;
        }
        if (runWide != null) sink.accept(text.substring(start), runWide);
    }

    private static int vanillaBaseline(double y, FontManager manager) {
        return (int) y + Math.round((manager.renderer().height() - mc.font.lineHeight) / 2.0f);
    }

    public static void draw(GuiGraphics graphics, String text, double x, double y, int color, boolean shadow) {
        FontManager manager = Booger.fontManager;
        if (manager == null || manager.useMinecraftFont()) {
            graphics.drawString(mc.font, text, (int) x, (int) y, color, shadow);
            return;
        }
        if (!hasWideScript(text)) {
            drawCustom(graphics, manager, text, x, y, color, shadow);
            return;
        }

        double[] cursor = {x};
        eachRun(text, (run, wide) -> {
            if (wide) {
                graphics.drawString(mc.font, run, (int) cursor[0], vanillaBaseline(y, manager), color, shadow);
                cursor[0] += mc.font.width(run);
            } else {
                drawCustom(graphics, manager, run, cursor[0], y, color, shadow);
                cursor[0] += manager.renderer().width(run);
            }
        });
    }

    private static void drawCustom(GuiGraphics graphics, FontManager manager, String text,
                                   double x, double y, int color, boolean shadow) {
        int drawY = (int) y + Math.round(manager.customOffset());
        if (ScissorUtil.isEnabled()) {
            manager.renderer().drawImmediately(graphics, text, (int) x, drawY, color, shadow);
        } else {
            manager.renderer().draw(graphics, text, (int) x, drawY, color, shadow);
        }
    }

    public static void drawImmediately(GuiGraphics graphics, String text, double x, double y, int color, boolean shadow) {
        FontManager manager = Booger.fontManager;
        if (manager == null || manager.useMinecraftFont()) {
            graphics.drawString(mc.font, text, (int) x, (int) y, color, shadow);
            return;
        }
        if (!hasWideScript(text)) {
            manager.renderer().drawImmediately(graphics, text,
                    (int) x, (int) y + Math.round(manager.customOffset()), color, shadow);
            return;
        }

        double[] cursor = {x};
        eachRun(text, (run, wide) -> {
            if (wide) {
                graphics.drawString(mc.font, run, (int) cursor[0], vanillaBaseline(y, manager), color, shadow);
                cursor[0] += mc.font.width(run);
            } else {
                manager.renderer().drawImmediately(graphics, run,
                        (int) cursor[0], (int) y + Math.round(manager.customOffset()), color, shadow);
                cursor[0] += manager.renderer().width(run);
            }
        });
    }

    public static void draw(GuiGraphics graphics, Component component, double x, double y, int color, boolean shadow) {
        if (component == null) {
            return;
        }

        double[] cursor = {x};
        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                draw(graphics, text, cursor[0], y, colorFor(style, color), shadow);
                cursor[0] += width(text);
            }
            return Optional.<Void>empty();
        }, Style.EMPTY);
    }

    public static int width(String text) {
        FontManager manager = Booger.fontManager;
        if (manager == null || manager.useMinecraftFont()) return mc.font.width(text);
        if (!hasWideScript(text)) return manager.renderer().width(text);

        int[] total = {0};
        eachRun(text, (run, wide) ->
                total[0] += wide ? mc.font.width(run) : manager.renderer().width(run));
        return total[0];
    }

    public static int width(Component component) {
        return component == null ? 0 : width(component.getString());
    }

    public static int height() {
        FontManager manager = Booger.fontManager;
        return manager == null || manager.useMinecraftFont()
                ? mc.font.lineHeight
                : manager.renderer().height();
    }

    private static int colorFor(Style style, int fallbackColor) {
        if (style.getColor() == null) {
            return fallbackColor;
        }
        return (fallbackColor & 0xFF000000) | style.getColor().getValue();
    }
}
