package studio.booger.features.modules.render;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

import java.awt.Color;

public class FullbrightModule extends Module {
    public static FullbrightModule INSTANCE;

    public final Setting<Boolean> modify = bool("Modify", true);
    public final Setting<Color> color = color("Color", Color.WHITE);

    public FullbrightModule() {
        super("Fullbright", "Removes shadows and optionally changes world light color.", Category.RENDER);
        INSTANCE = this;
        color.setVisibility(v -> modify.getValue());
    }

    public static boolean isFullbright() {
        return INSTANCE != null && INSTANCE.isEnabled() && !INSTANCE.modify.getValue();
    }

    public static boolean isModified() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.modify.getValue();
    }

    public static Color getColor() {
        return INSTANCE == null ? Color.WHITE : INSTANCE.color.getValue();
    }
}
