package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class ReachModule extends Module {
    private static ReachModule INSTANCE;

    public final Setting<Double> blockRange = num("BlockRange", 4.0, 0.0, 15.0, 0.1);
    public final Setting<Double> entityRange = num("EntityRange", 4.0, 0.0, 15.0, 0.1);

    public ReachModule() {
        super("Reach", "Extends client-side block and entity interaction range.", Category.PLAYER);
        INSTANCE = this;
    }

    public static ReachModule getInstance() {
        return INSTANCE;
    }
}
