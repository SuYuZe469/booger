package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import net.minecraft.client.gui.screens.DeathScreen;

public class AutoRespawnModule extends Module {
    public AutoRespawnModule() {
        super("AutoRespawn", "Automatically respawns after death.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (mc.player == null || !(mc.screen instanceof DeathScreen)) {
            return;
        }

        mc.player.respawn();
        mc.setScreen(null);
    }
}
