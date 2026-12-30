package studio.booger.util.render.skia;

import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontEdging;
import io.github.humbleui.skija.FontStyle;
import io.github.humbleui.skija.Typeface;
import studio.booger.Booger;
import studio.booger.features.modules.client.FontModule;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SkiaFonts {
    private static final String FONT_DIR = "assets/booger/font/";

    private static final String ICON_FONT_PATH = "next/material-symbols-rounded-fill.ttf";

    private static final Map<String, Typeface> TYPEFACES = new ConcurrentHashMap<>();
    private static final Map<String, Font> FONTS = new ConcurrentHashMap<>();

    private SkiaFonts() {
    }

    public static Font font(float scale) {
        String path = currentPath();
        int px = Math.max(6, Math.round(logicalSize() * scale));
        return FONTS.computeIfAbsent(path + "@" + px, ignored -> make(path, px));
    }

    public static Font iconFontAt(int sizePx) {
        int px = Math.max(6, sizePx);
        return FONTS.computeIfAbsent("icon@" + px, ignored -> make(ICON_FONT_PATH, px));
    }

    public static Typeface typeface() {
        return typeface(currentPath());
    }

    public static Typeface typeface(String resourcePath) {
        Typeface typeface = TYPEFACES.computeIfAbsent(resourcePath, SkiaFonts::load);
        if (typeface != null) return typeface;
        typeface = TYPEFACES.computeIfAbsent("<system>", ignored -> Typeface.makeFromName("Segoe UI", FontStyle.NORMAL));
        if (typeface != null) return typeface;
        return TYPEFACES.values().stream().filter(java.util.Objects::nonNull).findFirst().orElseThrow(
                () -> new IllegalStateException("No Skia typeface available; assets/booger/font is broken"));
    }

    private static Font make(String path, int px) {
        Font font = new Font(typeface(path), px);
        font.setSubpixel(true);
        font.setEdging(FontEdging.ANTI_ALIAS);
        return font;
    }

    public static String currentPath() {
        FontModule module = fontModule();
        return module == null ? FontModule.Mode.MISANS.path() : module.mode.getValue().path();
    }

    private static float logicalSize() {
        FontModule module = fontModule();
        return module == null ? 9.0f : module.sizeMode.getValue().pixels(module.size.getValue().floatValue());
    }

    private static FontModule fontModule() {
        if (Booger.moduleManager == null) return null;
        return Booger.moduleManager.getModuleByClass(FontModule.class);
    }

    private static Typeface load(String resourcePath) {
        try (InputStream in = SkiaFonts.class.getClassLoader().getResourceAsStream(FONT_DIR + resourcePath)) {
            if (in == null) return null;
            return Typeface.makeFromData(Data.makeFromBytes(in.readAllBytes()));
        } catch (Exception e) {
            return null;
        }
    }
}
