package studio.booger.features.modules.player;

import net.minecraft.client.KeyMapping;
import studio.booger.features.modules.Module;

public class AutoWalkModule extends Module {
    private boolean forcingForward;

    public AutoWalkModule() {
        super("AutoWalk", "Automatically walks forward.", Category.PLAYER);
    }

    @Override
    public void onEnable() {
        forcingForward = false;
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null) {
            releaseForward();
            return;
        }
        // 打开界面时客户端仍会重置按键，所以每 tick 都重新按住前进
        mc.options.keyUp.setDown(true);
        forcingForward = true;
    }

    @Override
    public void onDisable() {
        releaseForward();
    }

    @Override
    public void onUnload() {
        releaseForward();
    }

    private void releaseForward() {
        if (!forcingForward) return;
        forcingForward = false;
        mc.options.keyUp.setDown(false);
        KeyMapping.setAll();
    }

    public boolean forward() {
        return isEnabled();
    }
}
