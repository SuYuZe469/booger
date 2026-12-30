package studio.booger.features.modules.client;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class FontModule extends Module {
	public final Setting<Mode> mode = mode("Mode", Mode.ONYX_LEXEND);
	public final Setting<SizePreset> sizeMode = mode("SizeMode", SizePreset.CUSTOM);
	public final Setting<Double> size = num("CustomSize", 7.0, 6.0, 18.0, 1.0);
	public final Setting<Double> offset = num("Offset", 0.0, -5.0, 5.0, 0.5);
	public final Setting<Boolean> batchRendering = bool("BatchRendering", false);

	public FontModule() {
		super("Fonts", "Controls TrollHack Recode font preferences.", Category.CLIENT);
		size.setVisibility(value -> sizeMode.getValue() == SizePreset.CUSTOM);
	}

	public enum Mode {
		ONYX_JURA("jura-light.ttf"),
		ONYX_LEXEND("lexenddeca-regular.ttf"),
		MISANS("next/mi-sans-regular.ttf"),
		GOOGLE_SANS("next/google-sans-regular.ttf"),
		GOOGLE_SANS_MEDIUM("next/google-sans-medium.ttf"),
		GOOGLE_SANS_SEMI_BOLD("next/google-sans-semibold.ttf"),
		GOOGLE_SANS_BOLD("next/google-sans-bold.ttf"),
		HARMONY("next/harmony.ttf"),
		LIRA("next/lira.ttf"),
		REGULAR("next/regular.otf"),
		REGULAR_MEDIUM("next/regular_medium.otf"),
		REGULAR_SEMI("next/regular_semi.otf"),
		REGULAR_BOLD("next/regular_bold.otf"),
		MINECRAFT_REGULAR("next/minecraft-regular.ttf"),
		MINECRAFT_BOLD("next/minecraft-bold.otf"),
		MINECRAFT_ITALIC("next/minecraft-italic.otf");

		private final String path;

		Mode(String path) {
			this.path = path;
		}

		public String path() {
			return path;
		}
	}

	public enum SizePreset {
		SMALL(8.0f),
		NORMAL(9.0f),
		LARGE(11.0f),
		CUSTOM(-1.0f);

		private final float pixels;

		SizePreset(float pixels) {
			this.pixels = pixels;
		}

		public float pixels(float custom) {
			return this == CUSTOM ? custom : pixels;
		}
	}
}
