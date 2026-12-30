package studio.booger.features.modules.render;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class WeatherModule extends Module {
    public final Setting<Boolean> snow = register(new Setting<>(
            "Snow", true, "Render snow instead of rain in every biome."));
    public final Setting<Integer> height = register(new Setting<>(
            "Height", 0, -64, 320, "Bottom Y level where weather columns stop rendering."));
    public final Setting<Float> strength = register(new Setting<>(
            "Strength", 0.8f, 0.1f, 2.0f, "Opacity/intensity multiplier for the weather columns."));

    public WeatherModule() {
        super("Weather", "Controls rain and snow rendering", Category.RENDER);
    }
}
