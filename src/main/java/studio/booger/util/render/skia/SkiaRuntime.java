package studio.booger.util.render.skia;

import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Surface;
import studio.booger.Booger;

public final class SkiaRuntime {
    private static boolean probed;
    private static boolean available;

    private SkiaRuntime() {
    }

    public static boolean isAvailable() {
        if (!probed) {
            probed = true;
            try {
                Surface probe = Surface.makeRaster(new ImageInfo(1, 1, ColorType.RGBA_8888, ColorAlphaType.PREMUL, null));
                probe.close();
                available = true;
            } catch (Throwable t) {
                available = false;
                if (Booger.LOGGER != null) {
                    Booger.LOGGER.warn("Skia backend unavailable, Skia HUD features fall back to legacy rendering", t);
                }
            }
        }
        return available;
    }
}
