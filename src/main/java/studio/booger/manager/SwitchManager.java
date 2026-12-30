package studio.booger.manager;

import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.util.traits.Util;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

public final class SwitchManager implements Util {
    private static final int HOTBAR_SIZE = 9;
    private static final int MAIN_INVENTORY_SIZE = 27;
    private static final int HOTBAR_CONTAINER_OFFSET = 36;

    private final Deque<SwitchState> switchStack = new ArrayDeque<>();

    private static class SwitchState {
        final int originalSlot;
        final int swappedContainerSlot;
        final boolean containerSwap;
        final AntiCheatModule.SwitchMode mode;
        final Object owner;

        SwitchState(int originalSlot, int swappedContainerSlot, boolean containerSwap, AntiCheatModule.SwitchMode mode, Object owner) {
            this.originalSlot = originalSlot;
            this.swappedContainerSlot = swappedContainerSlot;
            this.containerSwap = containerSwap;
            this.mode = mode;
            this.owner = owner;
        }
    }

    public boolean isSwitched() {
        return !switchStack.isEmpty();
    }

    public boolean switchTo(Predicate<ItemStack> matcher) {
        return switchTo(matcher, AntiCheatModule.globalSwitchMode());
    }

    public boolean switchTo(Predicate<ItemStack> matcher, AntiCheatModule.SwitchMode mode) {
        if (mc.player == null || matcher == null) return false;
        if (matcher.test(mc.player.getInventory().getItem(mc.player.getInventory().getSelectedSlot()))) {
            return true;
        }
        return switchToInternal(matcher, mode, null) != null;
    }

    public Lease switchToOwned(Predicate<ItemStack> matcher, AntiCheatModule.SwitchMode mode, Object owner) {
        if (owner == null || mc.player == null || matcher == null) return Lease.UNAVAILABLE;

        if (matcher.test(mc.player.getInventory().getItem(mc.player.getInventory().getSelectedSlot()))) {
            return Lease.HELD;
        }

        for (SwitchState state : switchStack) {
            if (state.owner == owner) {
                if (matcher.test(mc.player.getInventory().getItem(mc.player.getInventory().getSelectedSlot()))) {
                    return Lease.HELD;
                }
                revertOwned(owner);
                break;
            }
        }

        Lease lease = switchToInternal(matcher, mode, owner);
        return lease == null ? Lease.UNAVAILABLE : lease;
    }

    private Lease switchToInternal(Predicate<ItemStack> matcher, AntiCheatModule.SwitchMode mode, Object owner) {
        if (mc.player == null || mc.gameMode == null || matcher == null) return null;

        int selected = mc.player.getInventory().getSelectedSlot();
        if (matcher.test(mc.player.getInventory().getItem(selected))) return Lease.HELD;
        if (mode == AntiCheatModule.SwitchMode.NONE) return null;

        if (mode == AntiCheatModule.SwitchMode.INVENTORY) {
            int slot = findSlot(matcher, 0, HOTBAR_SIZE + MAIN_INVENTORY_SIZE);
            if (slot == -1) return null;

            int swappedContainerSlot = toContainerSlot(slot);
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, swappedContainerSlot,
                    selected, ClickType.SWAP, mc.player);

            switchStack.push(new SwitchState(selected, swappedContainerSlot, true, mode, owner));
            return new Lease(owner, true);
        }

        int hotbarSlot = findSlot(matcher, 0, HOTBAR_SIZE);
        if (hotbarSlot == -1) return null;

        if (mode == AntiCheatModule.SwitchMode.NORMAL) {
            boolean alreadyHasState = false;
            if (owner != null) {
                for (SwitchState state : switchStack) {
                    if (state.owner == owner) {
                        alreadyHasState = true;
                        break;
                    }
                }
            }
            if (!alreadyHasState) {
                switchStack.push(new SwitchState(selected, -1, false, mode, owner));
            }

            mc.player.getInventory().setSelectedSlot(hotbarSlot);
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(hotbarSlot));
            return new Lease(owner, owner == null);
        }

        switchStack.push(new SwitchState(selected, -1, false, mode, owner));
        mc.player.getInventory().setSelectedSlot(hotbarSlot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(hotbarSlot));
        return new Lease(owner, true);
    }

    public void revert() {
        if (!isSwitched()) return;
        if (!switchStack.isEmpty() && switchStack.peek().owner != null) return;
        revertInternal();
    }

    private void revertInternal() {
        if (switchStack.isEmpty()) return;
        SwitchState state = switchStack.pop();
        revertState(state);
    }

    private void revertState(SwitchState state) {
        if (mc.player == null || mc.player.connection == null) return;

        if (state.containerSwap) {
            int hotbarSlot = mc.player.getInventory().getSelectedSlot();
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, state.swappedContainerSlot,
                    hotbarSlot, ClickType.SWAP, mc.player);
        } else {

            mc.player.getInventory().setSelectedSlot(state.originalSlot);
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(state.originalSlot));
        }
    }

    public void revertOwned(Object owner) {
        if (owner == null) return;
        switchStack.removeIf(state -> {
            if (state.owner == owner) {
                revertState(state);
                return true;
            }
            return false;
        });
    }

    public void revert(Lease lease) {
        if (lease == null || !lease.ownsSwitch) return;
        switchStack.removeIf(state -> {
            if (state.owner == lease.owner) {
                revertState(state);
                return true;
            }
            return false;
        });
    }

    private int toContainerSlot(int rawIndex) {
        return rawIndex < HOTBAR_SIZE ? rawIndex + HOTBAR_CONTAINER_OFFSET : rawIndex;
    }

    private int findSlot(Predicate<ItemStack> matcher, int from, int to) {
        for (int slot = from; slot < to; slot++) {
            if (matcher.test(mc.player.getInventory().getItem(slot))) return slot;
        }
        return -1;
    }

    public static final class Lease {
        private static final Lease UNAVAILABLE = new Lease(null, false);
        private static final Lease HELD = new Lease(null, false);

        private final Object owner;
        private final boolean ownsSwitch;

        private Lease(Object owner, boolean ownsSwitch) {
            this.owner = owner;
            this.ownsSwitch = ownsSwitch;
        }

        public boolean isUsable() {
            return this != UNAVAILABLE;
        }
    }
}
