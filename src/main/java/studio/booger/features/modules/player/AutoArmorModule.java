package studio.booger.features.modules.player;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.movement.ElytraFlyModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.EnchantmentUtil;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayDeque;
import java.util.Deque;

public class AutoArmorModule extends Module {
    public static AutoArmorModule INSTANCE;

    public final Setting<EnchantPriority> head = mode("Head", EnchantPriority.PROTECTION);
    public final Setting<EnchantPriority> body = mode("Body", EnchantPriority.PROTECTION);
    public final Setting<EnchantPriority> tights = mode("Tights", EnchantPriority.BLAST);
    public final Setting<FeetPriority> feet = mode("Feet", FeetPriority.BLAST);
    public final Setting<Boolean> ignoreCurse = bool("IgnoreCurse", true);
    public final Setting<Boolean> noMove = bool("NoMove", false);
    public final Setting<Integer> delay = num("Delay", 1, 0, 10);
    public final Setting<Boolean> autoElytra = bool("AutoElytra", true);
    public final Setting<HotbarSwapMode> hotbarSwap = mode("HotbarSwap", HotbarSwapMode.SWAP);
    public final Setting<InventorySwapMode> inventorySwap = mode("InventorySwap", InventorySwapMode.CLICK_SLOT);

    public final Setting<Boolean> antiBroken = bool("AntiBroken", false);
    public final Setting<Double> antiBrokenThreshold = num("Threshold", 5.0, 1.0, 10.0, 1.0);
    public final Setting<Double> safeRange = num("SafeRange", 20.0, 1.0, 20.0, 0.5);

    public final Setting<Boolean> switchArmor = bool("SwitchArmor", false);
    public final Setting<NotifyMode> notifyMode = mode("NotifyMode", NotifyMode.HUD);
    public final Setting<Double> hudX = num("HudX", 50.0, 0.0, 100.0, 0.1);
    public final Setting<Double> hudY = num("HudY", 85.0, 0.0, 100.0, 0.1);
    public final Setting<Boolean> autoSwitch = bool("AutoSwitch", false);
    public final Setting<AutoSwitchMode> switchMode = mode("SwitchMode", AutoSwitchMode.ITEM);
    public final Setting<Double> switchRange = num("EnemySwordRange", 10.0, 1.0, 20.0, 0.1);
    public final Setting<Bind> switchArmorKey = key("SwitchArmorKey", Bind.none());
    public final Setting<Boolean> switchHead = bool("SwitchHead", true);
    public final Setting<Boolean> switchChest = bool("SwitchChest", true);
    public final Setting<Boolean> switchLegs = bool("SwitchLegs", true);
    public final Setting<Boolean> switchFeet = bool("SwitchFeet", true);
    public final Setting<Integer> switchDelay = num("SwitchDelay", 1, 0, 5);

    private final Deque<SwitchTask> switchTasks = new ArrayDeque<>();
    private final Timer fullInventoryWarnTimer = new Timer();
    private int armorTickDelay;
    private int switchTickDelay;
    private boolean switchKeyPressed;
    private EnchantType switchTargetType = EnchantType.NONE;
    private EnchantType currentAutoSwitchType = EnchantType.NONE;
    private EnchantType currentDisplayType = EnchantType.NONE;

    public AutoArmorModule() {
        super("AutoArmor", "Automatically equips the best armor, switches protection sets, and prevents broken armor.", Category.PLAYER);
        INSTANCE = this;

        antiBrokenThreshold.setParent(antiBroken);
        safeRange.setParent(antiBroken);

        notifyMode.setParent(switchArmor);
        hudX.setParent(switchArmor);
        hudY.setParent(switchArmor);
        autoSwitch.setParent(switchArmor);
        switchMode.setParent(switchArmor);
        switchRange.setParent(switchArmor);
        switchArmorKey.setParent(switchArmor);
        switchHead.setParent(switchArmor);
        switchChest.setParent(switchArmor);
        switchLegs.setParent(switchArmor);
        switchFeet.setParent(switchArmor);
        switchDelay.setParent(switchArmor);

        hudX.setVisibility(value -> notifyMode.getValue() == NotifyMode.HUD);
        hudY.setVisibility(value -> notifyMode.getValue() == NotifyMode.HUD);
        switchMode.setVisibility(value -> autoSwitch.getValue());
        switchRange.setVisibility(value -> autoSwitch.getValue() && switchMode.getValue() == AutoSwitchMode.ITEM);
        switchArmorKey.setVisibility(value -> !autoSwitch.getValue());
    }

    @Override
    public void onDisable() {
        switchTasks.clear();
        armorTickDelay = 0;
        switchTickDelay = 0;
        switchKeyPressed = false;
        switchTargetType = EnchantType.NONE;
        currentAutoSwitchType = EnchantType.NONE;
        currentDisplayType = EnchantType.NONE;
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (antiBroken.getValue() && isInventoryContext() && isPlayerInventoryOpen()) {
            if (handleAntiBroken()) {
                armorTickDelay = delay.getValue();
                return;
            }
        }

        if (switchArmor.getValue()) {
            currentDisplayType = detectCurrentArmorType();
            handleSwitchBinding();
        } else {
            switchKeyPressed = false;
        }

        if (shouldHandleAutoElytra() || mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            switchTasks.removeIf(task -> task.slot() == EquipmentSlot.CHEST);
        }

        if (!switchTasks.isEmpty()) {
            tickSwitchQueue();
            return;
        }

        if (!isInventoryContext() || !isPlayerInventoryOpen()) return;
        if (noMove.getValue() && isMoving()) return;
        if (armorTickDelay-- > 0) return;
        armorTickDelay = delay.getValue();
        equipBestArmor();
    }

    private boolean handleAntiBroken() {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = mc.player.getItemBySlot(slot);
            if (!isDurabilityLow(worn)) continue;

            if (countArmorForSlot(slot) > 1) {
                continue;
            }

            if (!hasEnemyNearby()) {
                continue;
            }

            int emptySlot = findEmptyInventorySlot();
            if (emptySlot == -1) {
                if (fullInventoryWarnTimer.passedMs(2500L)) {
                    sendRedMessage("AntiBroken Failed.Inventory Fully！！！");
                    fullInventoryWarnTimer.reset();
                }
                return false;
            }

            int menuSlot = armorMenuSlot(slot);
            mc.gameMode.handleInventoryMouseClick(
                    mc.player.inventoryMenu.containerId,
                    menuSlot,
                    0,
                    ClickType.QUICK_MOVE,
                    mc.player
            );
            String itemName = worn.getHoverName().getString();
            sendRedMessage("Take Off " + itemName + " to void broken！");
            return true;
        }
        return false;
    }

    private int countArmorForSlot(EquipmentSlot slot) {
        int count = 0;
        ItemStack worn = mc.player.getItemBySlot(slot);
        if (!worn.isEmpty() && fitsSlot(worn, slot)) {
            count++;
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && fitsSlot(stack, slot)) {
                count++;
            }
        }
        return count;
    }

    private boolean isDurabilityLow(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return false;
        int max = stack.getMaxDamage();
        int cur = stack.getDamageValue();
        int percent = Math.round((max - cur) * 100.0f / max);
        return percent <= antiBrokenThreshold.getValue().intValue();
    }

    private boolean hasEnemyNearby() {
        if (mc.level == null || mc.player == null) return false;
        double rangeSq = safeRange.getValue() * safeRange.getValue();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;
            if (mc.player.distanceToSqr(player) <= rangeSq) {
                return true;
            }
        }
        return false;
    }

    private int findEmptyInventorySlot() {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private void sendRedMessage(String text) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("§c" + text), false);
        }
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (!switchArmor.getValue() || notifyMode.getValue() != NotifyMode.HUD || currentDisplayType == EnchantType.NONE) return;

        String text = "Armor: " + (currentDisplayType == EnchantType.PROTECTION ? "Protection" : "Blast Protection");
        int color = currentDisplayType == EnchantType.PROTECTION ? 0xFF55FF55 : 0xFFFF5555;
        int width = mc.font.width(text);
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int x = (int) (screenWidth * (hudX.getValue() / 100.0)) - width / 2;
        int y = (int) (screenHeight * (hudY.getValue() / 100.0));
        x = Math.max(0, Math.min(x, screenWidth - width));
        y = Math.max(0, Math.min(y, screenHeight - mc.font.lineHeight));
        event.getContext().drawString(mc.font, text, x, y, color, true);
    }

    private void handleSwitchBinding() {
        if (autoSwitch.getValue()) {
            handleAutoSwitch();
            return;
        }

        if (mc.screen != null || switchArmorKey.getValue().isEmpty()) {
            switchKeyPressed = false;
            return;
        }

        boolean pressed = switchArmorKey.getValue().isDown();
        if (pressed && !switchKeyPressed) startSwitchArmor(null);
        switchKeyPressed = pressed;
    }

    private void handleAutoSwitch() {
        if (!switchTasks.isEmpty() || !isPlayerInventoryOpen()) return;

        EnchantType desired = EnchantType.BLAST_PROTECTION;
        if (switchMode.getValue() == AutoSwitchMode.ITEM) {
            if (isHoldingWeapon() || isNearbyEnemyUsingSword()) desired = EnchantType.PROTECTION;
        } else if (isInsideBlock()) {
            desired = EnchantType.PROTECTION;
        }

        if (desired == currentAutoSwitchType) return;
        if (detectCurrentArmorType() == desired) {
            currentAutoSwitchType = desired;
            return;
        }

        currentAutoSwitchType = desired;
        startSwitchArmor(desired);
    }

    private void startSwitchArmor(EnchantType forcedType) {
        if (!isPlayerInventoryOpen()) return;
        switchTasks.clear();

        EnchantType target = forcedType != null
                ? forcedType
                : detectCurrentArmorType() == EnchantType.BLAST_PROTECTION
                ? EnchantType.PROTECTION : EnchantType.BLAST_PROTECTION;

        addSwitchTask(EquipmentSlot.HEAD, target, switchHead.getValue());
        addSwitchTask(EquipmentSlot.CHEST, target, switchChest.getValue());
        addSwitchTask(EquipmentSlot.LEGS, target, switchLegs.getValue());
        addSwitchTask(EquipmentSlot.FEET, target, switchFeet.getValue());

        if (switchTasks.isEmpty()) return;
        switchTargetType = target;
        switchTickDelay = 0;
        updatePriorities(target);
    }

    private void tickSwitchQueue() {
        if (!isPlayerInventoryOpen()) return;
        if (switchTickDelay-- > 0) return;

        SwitchTask task = switchTasks.pollFirst();
        if (task == null) return;
        equip(task.inventorySlot(), task.slot());
        switchTickDelay = switchDelay.getValue();

        if (switchTasks.isEmpty() && notifyMode.getValue() == NotifyMode.CHAT) {
            mc.player.displayClientMessage(Component.literal("[AutoArmor] Switched to " + displayName(switchTargetType)), false);
        }
    }

    private void addSwitchTask(EquipmentSlot slot, EnchantType target, boolean enabled) {
        if (!enabled || (slot == EquipmentSlot.CHEST && shouldHandleAutoElytra())) return;
        ItemStack worn = mc.player.getItemBySlot(slot);
        if (worn.is(Items.ELYTRA) || !isArmorForSlot(worn, slot)) return;
        if (mainEnchantType(worn) == target) return;

        int bestSlot = -1;
        int bestProtection = Integer.MIN_VALUE;
        for (int inventorySlot = 0; inventorySlot < 36; inventorySlot++) {
            ItemStack candidate = mc.player.getInventory().getItem(inventorySlot);
            if (candidate.is(Items.ELYTRA) || !isArmorForSlot(candidate, slot)) continue;
            if (mainEnchantType(candidate) != target || isCursed(candidate)) continue;

            if (antiBroken.getValue() && countArmorForSlot(slot) <= 1 && isDurabilityLow(candidate) && hasEnemyNearby()) continue;

            int protection = rawProtection(candidate);
            if (protection > bestProtection) {
                bestProtection = protection;
                bestSlot = inventorySlot;
            }
        }
        if (bestSlot != -1) switchTasks.addLast(new SwitchTask(slot, bestSlot));
    }

    private void updatePriorities(EnchantType target) {
        EnchantPriority priority = target == EnchantType.BLAST_PROTECTION
                ? EnchantPriority.BLAST : EnchantPriority.PROTECTION;
        if (switchHead.getValue()) head.setValue(priority);
        if (switchChest.getValue()) body.setValue(priority);
        if (switchLegs.getValue()) tights.setValue(priority);
        if (switchFeet.getValue()) feet.setValue(FeetPriority.PROTECTION);
    }

    private void equipBestArmor() {
        if (shouldHandleAutoElytra()) {
            int elytraSlot = findUsableElytraSlot();
            if (elytraSlot != -1 && !isUsableElytra(mc.player.getItemBySlot(EquipmentSlot.CHEST))) {
                equip(elytraSlot, EquipmentSlot.CHEST);
                return;
            }
        }

        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
            ItemStack worn = mc.player.getItemBySlot(slot);
            if (slot == EquipmentSlot.CHEST && (shouldHandleAutoElytra()
                    || (isElytraFlyActive() && worn.is(Items.ELYTRA)))) continue;

            int currentScore = protectionScore(worn);
            int candidateSlot = -1;
            int bestScore = currentScore;

            for (int inventorySlot = 0; inventorySlot < 36; inventorySlot++) {
                ItemStack candidate = mc.player.getInventory().getItem(inventorySlot);
                if (!fitsSlot(candidate, slot) || isCursed(candidate)) continue;

                if (antiBroken.getValue() && countArmorForSlot(slot) <= 1 && isDurabilityLow(candidate) && hasEnemyNearby()) {
                    continue;
                }

                int score = protectionScore(candidate);
                if (score > bestScore) {
                    bestScore = score;
                    candidateSlot = inventorySlot;
                }
            }

            if (candidateSlot != -1) {
                equip(candidateSlot, slot);
                return;
            }
        }
    }

    private int findUsableElytraSlot() {
        for (int inventorySlot = 0; inventorySlot < 36; inventorySlot++) {
            ItemStack candidate = mc.player.getInventory().getItem(inventorySlot);
            if (candidate.is(Items.ELYTRA) && isUsableElytra(candidate)) return inventorySlot;
        }
        return -1;
    }

    private void equip(int inventorySlot, EquipmentSlot armorSlot) {
        if (inventorySlot < 0 || inventorySlot >= 36 || !isPlayerInventoryOpen()) return;
        int armorMenuSlot = armorMenuSlot(armorSlot);
        if (armorMenuSlot < 0) return;

        if (inventorySlot < 9) {
            if (hotbarSwap.getValue() == HotbarSwapMode.SWAP) {
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, armorMenuSlot,
                        inventorySlot, ClickType.SWAP, mc.player);
            } else {
                useHotbarArmor(inventorySlot);
            }
            return;
        }

        if (inventorySwap.getValue() == InventorySwapMode.CLICK_SLOT) {
            int inventoryMenuSlot = inventorySlot;
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, inventoryMenuSlot,
                    0, ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, armorMenuSlot,
                    0, ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, inventoryMenuSlot,
                    0, ClickType.PICKUP, mc.player);
        } else {
            int selected = mc.player.getInventory().getSelectedSlot();
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, inventorySlot,
                    selected, ClickType.SWAP, mc.player);
            try {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            } finally {
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, inventorySlot,
                        selected, ClickType.SWAP, mc.player);
            }
        }
    }

    private void useHotbarArmor(int slot) {
        int previous = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(slot);
        mc.gameMode.ensureHasSentCarriedItem();
        try {
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        } finally {
            mc.player.getInventory().setSelectedSlot(previous);
            mc.gameMode.ensureHasSentCarriedItem();
        }
    }

    private int protectionScore(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        if (isCursed(stack)) return Integer.MIN_VALUE;
        if (stack.is(Items.ELYTRA)) return isUsableElytra(stack) && shouldHandleAutoElytra() ? 1 : 0;
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || !isHumanoidArmorSlot(equippable.slot())) return 0;

        int protectionMultiplier = priorityFor(equippable.slot()) == EnchantPriority.PROTECTION ? 2 : 1;
        int blastMultiplier = priorityFor(equippable.slot()) == EnchantPriority.BLAST ? 2 : 1;
        return armorValue(stack, equippable.slot())
                + EnchantmentUtil.getLevel(Enchantments.PROTECTION, stack) * protectionMultiplier
                + EnchantmentUtil.getLevel(Enchantments.BLAST_PROTECTION, stack) * blastMultiplier;
    }

    private int rawProtection(ItemStack stack) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || !isHumanoidArmorSlot(equippable.slot())) return 0;
        return armorValue(stack, equippable.slot())
                + EnchantmentUtil.getLevel(Enchantments.PROTECTION, stack)
                + EnchantmentUtil.getLevel(Enchantments.BLAST_PROTECTION, stack);
    }

    private EnchantType mainEnchantType(ItemStack stack) {
        int protection = EnchantmentUtil.getLevel(Enchantments.PROTECTION, stack);
        int blast = EnchantmentUtil.getLevel(Enchantments.BLAST_PROTECTION, stack);
        if (blast > protection) return EnchantType.BLAST_PROTECTION;
        if (protection > 0) return EnchantType.PROTECTION;
        if (blast > 0) return EnchantType.BLAST_PROTECTION;
        return EnchantType.NONE;
    }

    private EnchantType detectCurrentArmorType() {
        int protection = 0;
        int blast = 0;
        if (switchHead.getValue()) {
            EnchantType type = mainEnchantType(mc.player.getItemBySlot(EquipmentSlot.HEAD));
            if (type == EnchantType.PROTECTION) protection++;
            else if (type == EnchantType.BLAST_PROTECTION) blast++;
        }
        if (switchChest.getValue()) {
            EnchantType type = mainEnchantType(mc.player.getItemBySlot(EquipmentSlot.CHEST));
            if (type == EnchantType.PROTECTION) protection++;
            else if (type == EnchantType.BLAST_PROTECTION) blast++;
        }
        if (switchLegs.getValue()) {
            EnchantType type = mainEnchantType(mc.player.getItemBySlot(EquipmentSlot.LEGS));
            if (type == EnchantType.PROTECTION) protection++;
            else if (type == EnchantType.BLAST_PROTECTION) blast++;
        }
        if (switchFeet.getValue()) {
            EnchantType type = mainEnchantType(mc.player.getItemBySlot(EquipmentSlot.FEET));
            if (type == EnchantType.PROTECTION) protection++;
            else if (type == EnchantType.BLAST_PROTECTION) blast++;
        }
        return blast > protection ? EnchantType.BLAST_PROTECTION : EnchantType.PROTECTION;
    }

    private boolean fitsSlot(ItemStack stack, EquipmentSlot slot) {
        if (stack.is(Items.ELYTRA)) return slot == EquipmentSlot.CHEST && shouldHandleAutoElytra()
                && isUsableElytra(stack);
        return isArmorForSlot(stack, slot);
    }

    private boolean isCursed(ItemStack stack) {
        return ignoreCurse.getValue() && EnchantmentUtil.has(Enchantments.BINDING_CURSE, stack);
    }

    private EnchantPriority priorityFor(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> head.getValue();
            case CHEST -> body.getValue();
            case LEGS -> tights.getValue();
            case FEET -> feet.getValue() == FeetPriority.PROTECTION ? EnchantPriority.PROTECTION : EnchantPriority.BLAST;
            default -> EnchantPriority.PROTECTION;
        };
    }

    private static boolean isArmorForSlot(ItemStack stack, EquipmentSlot slot) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot() == slot && isHumanoidArmorSlot(slot);
    }

    private static boolean isHumanoidArmorSlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST
                || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
    }

    private static int armorValue(ItemStack stack, EquipmentSlot slot) {
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                ItemAttributeModifiers.EMPTY);
        return (int) Math.round(modifiers.compute(Attributes.ARMOR, 0.0, slot));
    }

    private static boolean isUsableElytra(ItemStack stack) {
        return stack.is(Items.ELYTRA)
                && (!stack.isDamageableItem() || stack.getDamageValue() < stack.getMaxDamage() - 1);
    }

    private boolean isHoldingWeapon() {
        ItemStack held = mc.player.getMainHandItem();
        return held.is(ItemTags.SWORDS) || held.is(ItemTags.AXES) || held.is(Items.MACE) || held.is(Items.TRIDENT);
    }

    private boolean isNearbyEnemyUsingSword() {
        if (!mc.player.isUsingItem()) return false;
        double maxDistance = switchRange.getValue() * switchRange.getValue();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || Booger.friendManager.isFriend(player)) continue;
            if (mc.player.distanceToSqr(player) > maxDistance) continue;
            if (player.getMainHandItem().is(ItemTags.SWORDS) || player.getOffhandItem().is(ItemTags.SWORDS)) return true;
        }
        return false;
    }

    private boolean shouldHandleAutoElytra() {
        ElytraFlyModule elytraFly = ElytraFlyModule.getInstance();
        return autoElytra.getValue() && elytraFly != null && elytraFly.isEnabled();
    }

    private boolean isElytraFlyActive() {
        ElytraFlyModule elytraFly = ElytraFlyModule.getInstance();
        return elytraFly != null && elytraFly.isEnabled();
    }

    private boolean isInsideBlock() {
        return mc.level.getBlockCollisions(mc.player, mc.player.getBoundingBox().deflate(1.0E-7)).iterator().hasNext();
    }

    private boolean isPlayerInventoryOpen() {
        return mc.player.containerMenu == mc.player.inventoryMenu;
    }

    private boolean isInventoryContext() {
        return mc.screen == null || mc.screen instanceof OptionsScreen || mc.screen instanceof ChatScreen
                || mc.screen instanceof InventoryScreen || mc.screen instanceof PauseScreen;
    }

    private boolean isMoving() {
        return mc.player.getDeltaMovement().horizontalDistanceSqr() > 1.0E-6;
    }

    private static int armorMenuSlot(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> 5;
            case CHEST -> 6;
            case LEGS -> 7;
            case FEET -> 8;
            default -> -1;
        };
    }

    private static String displayName(EnchantType type) {
        return type == EnchantType.BLAST_PROTECTION ? "Blast Protection" : "Protection";
    }

    @Override
    public String getInfo() {
        return switchArmor.getValue() && currentDisplayType != EnchantType.NONE ? displayName(currentDisplayType) : null;
    }

    private record SwitchTask(EquipmentSlot slot, int inventorySlot) {
    }

    public enum AutoSwitchMode { ITEM, INSIDE_BLOCK }
    public enum NotifyMode { CHAT, HUD, NONE }
    public enum HotbarSwapMode { SWAP, SWITCH }
    public enum InventorySwapMode { CLICK_SLOT, PICK }
    public enum EnchantPriority { BLAST, PROTECTION }
    public enum FeetPriority { BLAST, PROTECTION }
    private enum EnchantType { PROTECTION, BLAST_PROTECTION, NONE }
}
