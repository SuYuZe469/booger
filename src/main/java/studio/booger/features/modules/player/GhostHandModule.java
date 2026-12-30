package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class GhostHandModule extends Module {
    private static GhostHandModule INSTANCE;

    public final Setting<Boolean> entity = bool("Entity", true);
    public final Setting<Boolean> block = bool("Block", true);
    public final Setting<Boolean> bedRock = bool("BedRock", true);
    public final Setting<Boolean> web = bool("Web", true);

    public GhostHandModule() {
        super("GhostHand", "Ignores selected targets during the crosshair raycast.", Category.PLAYER);
        INSTANCE = this;

        bedRock.setParent(block);
        web.setParent(block);
    }

    public static boolean ignoresEntities() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.entity.getValue();
    }

    public static boolean ignoresBlocks() {
        return INSTANCE != null
                && INSTANCE.isEnabled()
                && INSTANCE.block.getValue()
                && (INSTANCE.bedRock.getValue() || INSTANCE.web.getValue());
    }

    public static boolean shouldIgnore(BlockState state) {
        if (!ignoresBlocks()) {
            return false;
        }

        return (INSTANCE.bedRock.getValue() && state.is(Blocks.BEDROCK))
                || (INSTANCE.web.getValue() && state.is(Blocks.COBWEB));
    }
}
