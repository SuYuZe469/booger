package studio.booger.features.modules.misc;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

@Oa7hInclude
public class KeyPearlModule extends Module {
    private static boolean throwing;

    public KeyPearlModule() {
        super("KeyPearl", "Throws a pearl when enabled.", Category.COMBAT);
    }

    @Oa7hExclude
    @Override
    public void onEnable() {
        disable();

        if (nullCheck()) return;

        if (mc.player.getOffhandItem().is(Items.ENDER_PEARL)) {
            usePearl(InteractionHand.OFF_HAND);
            return;
        }

        AntiCheatModule settings = AntiCheatModule.getInstance();
        AntiCheatModule.SwitchMode mode = settings == null
                ? AntiCheatModule.SwitchMode.NORMAL
                : settings.switchMode.getValue();
        if (!Booger.switchManager.switchTo(stack -> stack.is(Items.ENDER_PEARL), mode)) return;

        try {
            usePearl(InteractionHand.MAIN_HAND);
        } finally {
            if (mode == AntiCheatModule.SwitchMode.SILENT || mode == AntiCheatModule.SwitchMode.INVENTORY) {
                Booger.switchManager.revert();
            }
        }
    }

    @Oa7hExclude
    public static boolean isThrowing() {
        return throwing;
    }

    private void usePearl(InteractionHand hand) {
        throwing = true;
        try {
            mc.gameMode.useItem(mc.player, hand);
        } finally {
            throwing = false;
        }
    }
}
