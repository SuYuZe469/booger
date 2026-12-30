package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Timer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

public class ReplenishModule extends Module {
    public final Setting<Mode> mode = mode("Mode", Mode.QuickMove);
    public final Setting<Double> delay = num("Delay", 0.0, 0.0, 5.0, 0.01);
    public final Setting<Integer> min = num("Min", 50, 1, 100);
    public final Setting<Double> forceDelay = num("ForceDelay", 0.2, 0.0, 4.0, 0.01);
    public final Setting<Integer> forceMin = num("ForceMin", 31, 1, 100);

    private final Timer timer = new Timer();

    public ReplenishModule() {
        super("Replenish", "Refills partial hotbar stacks from the inventory.", Category.PLAYER);
        timer.reset();
    }

    @Override
    public void onTick() {
        if (nullCheck() || mc.gameMode == null) return;

        for (int slot = 0; slot < 9; slot++) {
            if (replenish(slot)) {
                timer.reset();
                return;
            }
        }
    }

    private boolean replenish(int hotbarSlot) {
        ItemStack stack = mc.player.getInventory().getItem(hotbarSlot);
        if (stack.isEmpty() || !stack.isStackable()) return false;

        int percent = (int) ((double) stack.getCount() / stack.getMaxStackSize() * 100.0);
        if (percent > min.getValue()) return false;

        for (int inventorySlot = 9; inventorySlot < 36; inventorySlot++) {
            ItemStack source = mc.player.getInventory().getItem(inventorySlot);
            if (!canMerge(stack, source)) continue;

            long requiredDelay = (long) ((percent > forceMin.getValue()
                    ? delay.getValue()
                    : forceDelay.getValue()) * 1000.0);
            if (!timer.passedMs(requiredDelay)) return false;

            if (mode.getValue() == Mode.QuickMove) {
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId,
                        inventorySlot, 0, ClickType.QUICK_MOVE, mc.player);
            } else {

                int hotbarMenuSlot = hotbarSlot + 36;
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId,
                        inventorySlot, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId,
                        hotbarMenuSlot, 0, ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId,
                        inventorySlot, 0, ClickType.PICKUP, mc.player);
            }
            return true;
        }

        return false;
    }

    private static boolean canMerge(ItemStack destination, ItemStack source) {
        return !source.isEmpty()
                && ItemStack.isSameItemSameComponents(destination, source)
                && destination.isStackable()
                && destination.getCount() < destination.getMaxStackSize();
    }

    public enum Mode {
        QuickMove,
        ClickSlot
    }
}
