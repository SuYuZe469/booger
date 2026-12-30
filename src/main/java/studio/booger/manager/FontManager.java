package studio.booger.manager;

import studio.booger.Booger;
import studio.booger.features.modules.client.FontModule;
import studio.booger.util.font.FontRenderer;
import java.awt.Font;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;

public class FontManager {
	private static final String FONT_DIR = "assets/booger/font/";
	private static final String FALLBACK_FONT = "next/mi-sans-regular.ttf";
	private static final String ICON_FONT = "next/material-symbols-rounded-fill.ttf";
	public static final float WORLD_FONT_OVERSAMPLE = 4.0f;

	private final Map<String, Font> fonts = new ConcurrentHashMap<>();
	private final Map<String, FontRenderer> renderers = new ConcurrentHashMap<>();
	private FontModule.Mode lastMode;
	private int lastPhysicalSize;
	private FontRenderer lastRenderer;

	public void init() {
		fonts.computeIfAbsent("default.ttf", this::load);
		fonts.computeIfAbsent("jura-light.ttf", this::load);
		fonts.computeIfAbsent("lexenddeca-regular.ttf", this::load);
		fonts.computeIfAbsent("next/mi-sans-regular.ttf", this::load);
		fonts.computeIfAbsent("next/google-sans-regular.ttf", this::load);
		fonts.computeIfAbsent("next/google-sans-medium.ttf", this::load);
		fonts.computeIfAbsent("next/google-sans-semibold.ttf", this::load);
		fonts.computeIfAbsent("next/google-sans-bold.ttf", this::load);
		fonts.computeIfAbsent("next/harmony.ttf", this::load);
		fonts.computeIfAbsent("next/lira.ttf", this::load);
		fonts.computeIfAbsent("next/regular.otf", this::load);
		fonts.computeIfAbsent("next/regular_medium.otf", this::load);
		fonts.computeIfAbsent("next/regular_semi.otf", this::load);
		fonts.computeIfAbsent("next/regular_bold.otf", this::load);
		fonts.computeIfAbsent("next/minecraft-regular.ttf", this::load);
		fonts.computeIfAbsent("next/minecraft-bold.otf", this::load);
		fonts.computeIfAbsent("next/minecraft-italic.otf", this::load);
	}

	public Font get(String fileName, float size) {
		Font font = fonts.computeIfAbsent(fileName, this::load);
		if (font == null) return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size));
		return font.deriveFont(size);
	}

	public FontRenderer renderer() {
		FontModule module = getFontModule();
		return renderer(module, logicalSize(module));
	}

	public FontRenderer worldRenderer() {
		FontModule module = getFontModule();
		return renderer(module, logicalSize(module) * WORLD_FONT_OVERSAMPLE);
	}

	public FontRenderer renderer(float logicalSize) {
		return renderer(getFontModule(), logicalSize);
	}

	public FontRenderer misansRenderer(float logicalSize) {
		int physicalSize = physicalFontSize(logicalSize);
		return renderers.computeIfAbsent("misans_pinned_" + physicalSize, ignored -> {
			Font misans = get(FontModule.Mode.MISANS.path(), physicalSize);
			return new FontRenderer(misans, misans, "misans_pinned", physicalSize);
		});
	}

	public FontRenderer iconRenderer(float logicalSize) {
		int physicalSize = physicalFontSize(logicalSize);
		return renderers.computeIfAbsent("icons_" + physicalSize, ignored -> {
			Font icons = get(ICON_FONT, physicalSize);
			return new FontRenderer(icons, icons, "icons", physicalSize);
		});
	}

	private FontRenderer renderer(FontModule module, float logicalSize) {
		FontModule.Mode mode = module == null ? FontModule.Mode.MISANS : module.mode.getValue();
		String file = mode.path();
		int physicalSize = physicalFontSize(logicalSize);
		if (mode == lastMode && physicalSize == lastPhysicalSize && lastRenderer != null) return lastRenderer;
		String key = mode.name().toLowerCase() + "_" + physicalSize;

		FontRenderer result = renderers.computeIfAbsent(key, ignored -> {
			Font primary = get(file, physicalSize);
			Font fallback = get(FALLBACK_FONT, physicalSize);
			return new FontRenderer(primary, fallback, mode.name().toLowerCase(), physicalSize);
		});
		lastMode = mode;
		lastPhysicalSize = physicalSize;
		lastRenderer = result;
		return result;
	}

	public boolean useMinecraftFont() {
		FontModule module = getFontModule();
		return module == null || !module.isEnabled();
	}

	public float offset() {
		FontModule module = getFontModule();
		if (module == null || !module.isEnabled()) {
			return 0.0f;
		}
		return module.offset.getValue().floatValue();
	}

	public float customOffset() {
		FontModule module = getFontModule();
		return module == null ? 0.0f : module.offset.getValue().floatValue();
	}

	private FontModule getFontModule() {
		if (Booger.moduleManager == null) return null;
		return Booger.moduleManager.getModuleByClass(FontModule.class);
	}

	private static float logicalSize(FontModule module) {
		return module == null ? 9.0f : module.sizeMode.getValue().pixels(module.size.getValue().floatValue());
	}

	private Font load(String fileName) {
		try (InputStream stream = FontManager.class.getClassLoader().getResourceAsStream(FONT_DIR + fileName)) {
			if (stream == null) return null;
			return Font.createFont(Font.TRUETYPE_FONT, stream);
		} catch (Exception ignored) {
			return null;
		}
	}

	private int physicalFontSize(float logicalSize) {
		double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		return Math.max(8, Math.min(96, Math.round(logicalSize * (float) Math.max(1.0, guiScale))));
	}
}
