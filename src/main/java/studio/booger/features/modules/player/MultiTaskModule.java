package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.features.modules.Module;

@Oa7hInclude
public class MultiTaskModule extends Module {
    private static MultiTaskModule INSTANCE;

    public MultiTaskModule() {
        super("MultiTask", "Allows mining while using an item.", Category.PLAYER);
        INSTANCE = this;
    }


    public static boolean isActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }
}
