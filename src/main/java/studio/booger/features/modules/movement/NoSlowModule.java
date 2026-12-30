package studio.booger.features.modules.movement;

import studio.booger.event.impl.entity.SlowDownEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import net.minecraft.core.component.DataComponents;

public class NoSlowModule extends Module {
    public final studio.booger.features.settings.Setting<Boolean> sword = bool("Sword", true);
    public final studio.booger.features.settings.Setting<Boolean> food = bool("Food", true);
    public NoSlowModule() { super("NoSlow", "Disables consumable slowdown", Category.MOVEMENT); }
    @Subscribe public void onSlow(SlowDownEvent event) {
        if (nullCheck() || !mc.player.isUsingItem()) return;
        var stack = mc.player.getUseItem();
        boolean isSword = stack.has(DataComponents.WEAPON);
        boolean isFood = stack.has(DataComponents.FOOD);
        if ((isSword && sword.getValue()) || (isFood && food.getValue())) event.setFactor(1.0f);
    }
}
