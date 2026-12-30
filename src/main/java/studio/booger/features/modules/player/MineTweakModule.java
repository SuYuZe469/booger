package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class MineTweakModule extends Module {
    public static MineTweakModule INSTANCE;

    public final Setting<Boolean> noMineAbort = bool("NoMineAbort", true);
    public final Setting<Boolean> noMineReset = bool("NoMineReset", true);
    public final Setting<Boolean> noMineDelay = bool("NoMineDelay", true);

    public MineTweakModule() {
        super("MineTweak", "Tweaks vanilla block-breaking behavior.", Category.PLAYER);
        INSTANCE = this;
    }

    public static boolean preventsAbort() {
        return INSTANCE != null
                && INSTANCE.isEnabled()
                && INSTANCE.noMineAbort.getValue()
                && !mc.options.keyUse.isDown();
    }

    public static boolean preventsReset() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.noMineReset.getValue();
    }

    public static boolean preventsDelay() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.noMineDelay.getValue();
    }
}
