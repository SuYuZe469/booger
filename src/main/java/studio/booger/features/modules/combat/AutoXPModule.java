package studio.booger.features.modules.combat;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.features.gui.BoogerGui;
import studio.booger.manager.SwitchManager;
import studio.booger.util.EnchantmentUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

public final class AutoXPModule extends Module {
    public static final int ROTATION_PRIORITY = 950;
    public static AutoXPModule INSTANCE;

    public final Setting<Boolean> autoMode = bool("AutoMode", true);
    public final Setting<Integer> minDurability = num("MinDurability", 50, 1, 99);
    public final Setting<Integer> maxDurability = num("MaxDurability", 82, 2, 100);

    public final Setting<Boolean> rotation = bool("Rotation", true);
    public final Setting<Boolean> instant = bool("Instant", false);
    public final Setting<Boolean> onlyBroken = bool("OnlyBroken", true);
    public final Setting<Integer> delay = num("Delay", 1, 0, 5);
    public final Setting<Boolean> inventorySwap = bool("InventorySwap", true);

    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);
    public final Setting<Boolean> usingPause = bool("UsingPause", false);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", false);
    public final Setting<Boolean> autoDisable = bool("AutoDisable", false);

    private final Timer delayTimer = new Timer();

    private boolean throwing;
    private boolean isRepairing;
    private int exp;

    public AutoXPModule() {
        super("AutoXP", "Automatically throws XP bottles to repair mending armor.", Category.COMBAT);
        INSTANCE = this;

        minDurability.setParent(autoMode);
        maxDurability.setParent(autoMode);
        instant.setParent(rotation);

        onlyBroken.setVisibility(v -> !autoMode.getValue());
        autoDisable.setVisibility(v -> !autoMode.getValue());
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? ROTATION_PRIORITY : 0;
    }

    @Override
    public void onEnable() {
        throwing = false;
        isRepairing = false;
        if (nullCheck()) {
            return;
        }

        exp = countExperienceBottles();
    }

    @Override
    public void onDisable() {
        throwing = false;
        isRepairing = false;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        exp = countExperienceBottles();

        updateAutoModeState();
        throwing = checkThrow();

        if (!inventorySwap.getValue() || isInventoryContext()) {
            if (canThrowNow()) {
                exp = Math.max(0, exp - 1);
                throwExperience();
            }
            if (!autoMode.getValue() && autoDisable.getValue() && !throwing) {
                disable();
            }
        }
    }

    private void updateAutoModeState() {
        if (!autoMode.getValue()) return;

        int lowest = getLowestMendingArmorDurability();
        if (!isRepairing) {
            if (lowest <= minDurability.getValue()) {
                isRepairing = true;
            }
        } else {
            if (lowest >= maxDurability.getValue() || lowest == 100) {
                isRepairing = false;
            }
        }
    }

    private int getLowestMendingArmorDurability() {
        int lowest = 100;
        boolean hasArmor = false;

        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack armor = mc.player.getItemBySlot(slot);
            if (!armor.isEmpty() && armor.isDamageableItem() && EnchantmentUtil.has(Enchantments.MENDING, armor)) {
                hasArmor = true;
                int percent = durabilityPercent(armor);
                if (percent < lowest) {
                    lowest = percent;
                }
            }
        }
        return hasArmor ? lowest : 100;
    }

    private void throwExperience() {
        float yaw = mc.player.getYRot();
        if (!rotation.getValue()) {
            throwExperience(yaw, mc.player.getXRot());
            return;
        }

        Angles down = new Angles(yaw, 88.0f);
        Runnable action = () -> {
            if (canThrowNow()) throwExperience(yaw, 88.0f);
        };

        if (Booger.rotationManager == null) {
            action.run();
        } else if (instant.getValue()) {
            Booger.rotationManager.rotateC06(down, ROTATION_PRIORITY, action);
        } else {
            Booger.rotationManager.sync(down, ROTATION_PRIORITY, action,
                    AntiCheatModule.globalRotateMode(), this, this::canThrowNow);
        }
    }

    private void throwExperience(float yaw, float pitch) {
        if (nullCheck() || mc.player.connection == null) return;

        SwitchManager.Lease lease = acquireExperienceBottle();
        if (lease == null || !lease.isUsable()) return;

        try {
            mc.player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 0, yaw, pitch));
            swing(InteractionHand.MAIN_HAND);
            delayTimer.reset();
        } finally {
            if (Booger.switchManager != null) Booger.switchManager.revert(lease);
        }
    }

    private SwitchManager.Lease acquireExperienceBottle() {
        if (Booger.switchManager == null) return null;

        if (inventorySwap.getValue() && findExperienceBottle(0, 36) != -1) {
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.EXPERIENCE_BOTTLE),
                    AntiCheatModule.SwitchMode.INVENTORY, this);
            if (lease.isUsable()) return lease;
        }

        if (findExperienceBottle(0, 9) != -1) {
            return Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.EXPERIENCE_BOTTLE),
                    AntiCheatModule.SwitchMode.SILENT, this);
        }

        return null;
    }

    private boolean checkThrow() {
        if (!isEnabled() || nullCheck()) return false;
        if (mc.screen != null) return false;
        if (usingPause.getValue() && mc.player.isUsingItem()) return false;

        boolean hasBottle = findExperienceBottle(0, 9) != -1
                || (inventorySwap.getValue() && findExperienceBottle(0, 36) != -1);
        if (!hasBottle) {
            if (autoMode.getValue()) isRepairing = false;
            return false;
        }
        if (autoMode.getValue()) {
            return isRepairing;
        }
        if (!onlyBroken.getValue()) return true;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack armor = mc.player.getItemBySlot(slot);
            if (!armor.isEmpty() && durabilityPercent(armor) < 100
                    && EnchantmentUtil.has(Enchantments.MENDING, armor)) {
                return true;
            }
        }
        return false;
    }

    private boolean canThrowNow() {
        return isEnabled()
                && checkThrow()
                && delayTimer.passedMs(delay.getValue() * 20L)
                && (!onlyGround.getValue() || mc.player.onGround());
    }

    private boolean isInventoryContext() {
        return mc.screen == null
                || mc.screen instanceof OptionsScreen
                || mc.screen instanceof ChatScreen
                || mc.screen instanceof InventoryScreen
                || mc.screen instanceof BoogerGui
                || mc.screen instanceof PauseScreen;
    }

    private int countExperienceBottles() {
        if (mc.player == null) return 0;
        int count = mc.player.getOffhandItem().is(Items.EXPERIENCE_BOTTLE)
                ? mc.player.getOffhandItem().getCount() : 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.EXPERIENCE_BOTTLE)) count += stack.getCount();
        }
        return count;
    }

    private int findExperienceBottle(int from, int to) {
        if (mc.player == null) return -1;
        for (int slot = from; slot < to; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.EXPERIENCE_BOTTLE)) return slot;
        }
        return -1;
    }

    private static int durabilityPercent(ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 100;
        if (stack.getDamageValue() == stack.getMaxDamage()) return 100;
        return (int) ((stack.getMaxDamage() - stack.getDamageValue())
                / Math.max(0.1, stack.getMaxDamage()) * 100.0);
    }
    private void swing(InteractionHand hand) {
        switch (swingMode.getValue()) {
            case NONE -> {}
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> mc.player.connection.send(new ServerboundSwingPacket(hand));
            case AUTO -> mc.player.swing(hand);
        }
    }

    @Override
    public String getInfo() {
        if (autoMode.getValue()) {
            return isRepairing ? "Mending" : "Idle";
        }
        return String.valueOf(exp);
    }

    @Override
    public String getDisplayInfo() {
        return getInfo();
    }

    public boolean isThrow() {
        return throwing;
    }
    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
