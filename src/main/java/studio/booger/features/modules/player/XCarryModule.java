package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.combat.AutoRegearModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@Oa7hInclude
public class XCarryModule extends Module {
    public static XCarryModule INSTANCE;

    private Screen lastScreen = null;

    public final Setting<Boolean> sorter = bool("Sorter", true);
    public final Setting<Integer> sorterDelay = num("Delay", 50, 0, 500);
    public final Setting<Boolean> useKitPosition = bool("UseKitPosition", false);
    public final Setting<String> kitName = new Setting<>("KitName", "default");

    public final Setting<Boolean> slot1Enable = bool("Slot1", true);
    public final Setting<SlotItem> slot1Item = mode("Slot1Item", SlotItem.Crystal);
    public final Setting<Integer> slot1Amount = num("Slot1Amount", 4, 0, 10);

    public final Setting<Boolean> slot2Enable = bool("Slot2", true);
    public final Setting<SlotItem> slot2Item = mode("Slot2Item", SlotItem.TurtlePotion);
    public final Setting<Integer> slot2Amount = num("Slot2Amount", 4, 0, 10);

    public final Setting<Boolean> slot3Enable = bool("Slot3", true);
    public final Setting<SlotItem> slot3Item = mode("Slot3Item", SlotItem.Totem);
    public final Setting<Integer> slot3Amount = num("Slot3Amount", 2, 0, 10);

    public final Setting<Boolean> slot4Enable = bool("Slot4", true);
    public final Setting<SlotItem> slot4Item = mode("Slot4Item", SlotItem.NetheriteHelmet);
    public final Setting<Integer> slot4Amount = num("Slot4Amount", 2, 0, 10);

    public enum SlotItem {
        Crystal, TurtlePotion, ExpBottle, Cobweb, Totem,
        NetheriteHelmet, NetheriteChestplate, NetheriteLeggings, NetheriteBoots, ShulkerBox
    }

    private final Timer sorterTimer = new Timer();
    private final Map<Integer, Item> loadedKit = new HashMap<>();
    private String lastLoadedKitName = "";

    public XCarryModule() {
        super("XCarry", "Stores items in crafting slots and auto-sorts inventory.", Category.PLAYER);
        INSTANCE = this;

        sorterDelay.setParent(sorter);
        useKitPosition.setParent(sorter);
        kitName.setParent(useKitPosition);

        slot1Item.setParent(slot1Enable);
        slot1Amount.setParent(slot1Enable);

        slot2Item.setParent(slot2Enable);
        slot2Amount.setParent(slot2Enable);

        slot3Item.setParent(slot3Enable);
        slot3Amount.setParent(slot3Enable);

        slot4Item.setParent(slot4Enable);
        slot4Amount.setParent(slot4Enable);
    }


    @Override
    public void onDisable() {
        lastScreen = null;
        loadedKit.clear();
        lastLoadedKitName = "";
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (mc.screen != null
                && !(mc.screen instanceof PauseScreen)
                && !(mc.screen instanceof ChatScreen)
                && !(mc.screen instanceof BoogerGui)) {
            lastScreen = mc.screen;
        }

        if (!sorter.getValue()) return;
        if (mc.player.containerMenu != mc.player.inventoryMenu) return;

        if (useKitPosition.getValue()) {
            String currentKitName = kitName.getValue();
            if (!currentKitName.equals(lastLoadedKitName)) {
                loadKit(currentKitName);
                lastLoadedKitName = currentKitName;
            }
        }

        if (sorterTimer.passedMs(sorterDelay.getValue())) {
            if (tickSorter()) {
                sorterTimer.reset();
            }
        }
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) return;
        if (lastScreen instanceof InventoryScreen && event.getPacket() instanceof ServerboundContainerClosePacket) {
            event.cancel();
        }
    }

    private void loadKit(String name) {
        loadedKit.clear();
        if (name == null || name.isEmpty()) return;

        Path path = AutoRegearModule.getKitPath(name);
        if (path == null || !Files.isRegularFile(path)) return;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split(":");
                if (parts.length >= 3) {
                    try {
                        int slot = Integer.parseInt(parts[0].trim());
                        if (slot >= 0 && slot < 36) {
                            String idStr = parts[1].trim() + ":" + parts[2].trim();
                            Identifier identifier = Identifier.parse(idStr);

                            Item item = BuiltInRegistries.ITEM.get(identifier)
                                    .map(Holder.Reference::value)
                                    .orElse(Items.AIR);

                            if (item != Items.AIR) {
                                loadedKit.put(slot, item);
                            }
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private boolean tickSorter() {
        Setting<Boolean>[] enables = new Setting[]{slot1Enable, slot2Enable, slot3Enable, slot4Enable};
        Setting<SlotItem>[] items = new Setting[]{slot1Item, slot2Item, slot3Item, slot4Item};
        Setting<Integer>[] amounts = new Setting[]{slot1Amount, slot2Amount, slot3Amount, slot4Amount};

        for (int idx = 0; idx < 4; idx++) {
            if (!enables[idx].getValue()) continue;
            int craftSlot = idx + 1;
            SlotItem type = items[idx].getValue();
            int amount = amounts[idx].getValue();
            if (handleSlot(craftSlot, type, amount)) return true;
        }

        return false;
    }

    private boolean handleSlot(int craftSlot, SlotItem type, int amount) {
        return switch (type) {
            case Crystal -> handleStackableItem(craftSlot, Items.END_CRYSTAL, amount);
            case ExpBottle -> handleStackableItem(craftSlot, Items.EXPERIENCE_BOTTLE, amount);
            case Cobweb -> handleStackableItem(craftSlot, Items.COBWEB, amount);
            case TurtlePotion -> handleTurtlePotion(craftSlot, amount);
            case Totem -> handleTotem(craftSlot, amount);
            case NetheriteHelmet -> handleArmor(craftSlot, Items.NETHERITE_HELMET, amount);
            case NetheriteChestplate -> handleArmor(craftSlot, Items.NETHERITE_CHESTPLATE, amount);
            case NetheriteLeggings -> handleArmor(craftSlot, Items.NETHERITE_LEGGINGS, amount);
            case NetheriteBoots -> handleArmor(craftSlot, Items.NETHERITE_BOOTS, amount);
            case ShulkerBox -> handleShulkerBox(craftSlot, amount);
        };
    }

    private boolean retrieveFromCraft(int craftSlot, Item item) {
        if (!useKitPosition.getValue() || loadedKit.isEmpty()) {
            shiftClick(craftSlot);
            return true;
        }

        for (Map.Entry<Integer, Item> entry : loadedKit.entrySet()) {
            if (entry.getValue() != item) continue;
            int uiSlot = invIndexToUiSlot(entry.getKey());
            if (uiSlot == -1) continue;
            if (mc.player.inventoryMenu.getSlot(uiSlot).getItem().isEmpty()) {
                moveFromCraftToSlot(craftSlot, uiSlot);
                return true;
            }
        }

        shiftClick(craftSlot);
        return true;
    }

    private boolean handleArmor(int craftSlot, Item targetItem, int amount) {
        ItemStack craftStack = getCraftStack(craftSlot);
        int armorSlot = getArmorSlotForItem(targetItem);
        if (armorSlot == -1) return false;

        if (armorSlot == 6) {
            int chestEquipped = countChestEquipmentInSlot();
            if (chestEquipped == 0) {
                int srcInBag = findItemInInv(targetItem);
                if (srcInBag != -1) {
                    moveToArmorSlot(srcInBag, armorSlot);
                    return true;
                }
                if (craftStack.is(targetItem)) {
                    moveToArmorSlot(craftSlot, armorSlot);
                    return true;
                }
                if (!craftStack.isEmpty()) {
                    shiftClick(craftSlot);
                    return true;
                }
                return false;
            }
        } else {
            int equippedCount = countInRange(targetItem, 5, 8);
            if (equippedCount == 0) {
                int srcInBag = findItemInInv(targetItem);
                if (srcInBag != -1) {
                    moveToArmorSlot(srcInBag, armorSlot);
                    return true;
                }
                if (craftStack.is(targetItem)) {
                    moveToArmorSlot(craftSlot, armorSlot);
                    return true;
                }
                if (!craftStack.isEmpty()) {
                    shiftClick(craftSlot);
                    return true;
                }
                return false;
            }
        }
        int bagCount = countInRange(targetItem, 9, 44);

        if (amount == 0) {
            if (bagCount > 0) {
                if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                    shiftClick(craftSlot);
                    return true;
                }
                if (craftStack.isEmpty()) {
                    int src = findItemInInv(targetItem);
                    if (src != -1) {
                        moveToCraft(src, craftSlot);
                        return true;
                    }
                }
            } else {
                if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                    shiftClick(craftSlot);
                    return true;
                }
            }
        } else {
            if (bagCount < amount) {
                if (craftStack.is(targetItem)) {
                    return retrieveFromCraft(craftSlot, targetItem);
                }
                if (!craftStack.isEmpty()) {
                    shiftClick(craftSlot);
                    return true;
                }
            } else if (bagCount > amount) {
                if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                    shiftClick(craftSlot);
                    return true;
                }
                if (craftStack.isEmpty()) {
                    int src = findItemInInv(targetItem);
                    if (src != -1) {
                        moveToCraft(src, craftSlot);
                        return true;
                    }
                }
            } else {
                if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                    shiftClick(craftSlot);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isChestEquipment(Item item) {
        return item == Items.LEATHER_CHESTPLATE || item == Items.CHAINMAIL_CHESTPLATE ||
                item == Items.IRON_CHESTPLATE || item == Items.GOLDEN_CHESTPLATE ||
                item == Items.DIAMOND_CHESTPLATE || item == Items.NETHERITE_CHESTPLATE ||
                item == Items.ELYTRA;
    }

    private int countChestEquipmentInSlot() {
        ItemStack stack = mc.player.inventoryMenu.getSlot(6).getItem();
        return isChestEquipment(stack.getItem()) ? 1 : 0;
    }

    private int getArmorSlotForItem(Item item) {
        if (item == Items.LEATHER_HELMET || item == Items.CHAINMAIL_HELMET ||
                item == Items.IRON_HELMET || item == Items.GOLDEN_HELMET ||
                item == Items.DIAMOND_HELMET || item == Items.NETHERITE_HELMET ||
                item == Items.TURTLE_HELMET) {
            return 5;
        }
        if (isChestEquipment(item)) {
            return 6;
        }
        if (item == Items.LEATHER_LEGGINGS || item == Items.CHAINMAIL_LEGGINGS ||
                item == Items.IRON_LEGGINGS || item == Items.GOLDEN_LEGGINGS ||
                item == Items.DIAMOND_LEGGINGS || item == Items.NETHERITE_LEGGINGS) {
            return 7;
        }
        if (item == Items.LEATHER_BOOTS || item == Items.CHAINMAIL_BOOTS ||
                item == Items.IRON_BOOTS || item == Items.GOLDEN_BOOTS ||
                item == Items.DIAMOND_BOOTS || item == Items.NETHERITE_BOOTS) {
            return 8;
        }
        return -1;
    }

    private void moveToArmorSlot(int srcSlot, int armorSlot) {
        int id = mc.player.inventoryMenu.containerId;
        mc.gameMode.handleInventoryMouseClick(id, srcSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(id, armorSlot, 0, ClickType.PICKUP, mc.player);
    }

    private boolean handleStackableItem(int craftSlot, Item targetItem, int keepStacks) {
        int targetCount = keepStacks * 64;
        int total = countTotalInInv(targetItem);
        ItemStack craftStack = getCraftStack(craftSlot);

        if (total < targetCount) {
            if (craftStack.is(targetItem)) {
                return retrieveFromCraft(craftSlot, targetItem);
            }
            if (!craftStack.isEmpty()) {
                shiftClick(craftSlot);
                return true;
            }
        } else if (total > targetCount) {
            if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                shiftClick(craftSlot);
                return true;
            }
            if (craftStack.isEmpty()) {
                int src = findSafeStackToPush(targetItem, total, targetCount);
                if (src != -1) {
                    moveToCraft(src, craftSlot);
                    return true;
                }
            } else if (craftStack.getCount() < craftStack.getMaxStackSize()) {
                int src = findSafeStackToPush(targetItem, total, targetCount, craftStack);
                if (src != -1) {
                    mergeToCraft(src, craftSlot);
                    return true;
                }
            }
        } else {
            if (!craftStack.isEmpty() && !craftStack.is(targetItem)) {
                shiftClick(craftSlot);
                return true;
            }
        }
        return false;
    }

    private boolean handleTurtlePotion(int craftSlot, int keepCount) {
        int count = countTurtlePotionInInv();
        ItemStack craftStack = getCraftStack(craftSlot);
        boolean isTurtle = isTurtlePotion(craftStack);

        if (count < keepCount) {
            if (isTurtle) {
                return retrieveFromCraft(craftSlot, Items.POTION);
            }
            if (!craftStack.isEmpty()) {
                shiftClick(craftSlot);
                return true;
            }
        } else if (count > keepCount) {
            if (!craftStack.isEmpty() && !isTurtle) {
                shiftClick(craftSlot);
                return true;
            }
            if (craftStack.isEmpty()) {
                int src = findTurtlePotionInInv();
                if (src != -1) {
                    moveToCraft(src, craftSlot);
                    return true;
                }
            }
        } else {
            if (!craftStack.isEmpty() && !isTurtle) {
                shiftClick(craftSlot);
                return true;
            }
        }
        return false;
    }

    private boolean handleTotem(int craftSlot, int keepCount) {
        int count = countInRange(Items.TOTEM_OF_UNDYING, 9, 44);
        ItemStack craftStack = getCraftStack(craftSlot);
        boolean isTotem = craftStack.is(Items.TOTEM_OF_UNDYING);

        if (count < keepCount) {
            if (isTotem) {
                return retrieveFromCraft(craftSlot, Items.TOTEM_OF_UNDYING);
            }
            if (!craftStack.isEmpty()) {
                shiftClick(craftSlot);
                return true;
            }
        } else if (count > keepCount) {
            if (!craftStack.isEmpty() && !isTotem) {
                shiftClick(craftSlot);
                return true;
            }
            if (craftStack.isEmpty()) {
                int src = findItemInInv(Items.TOTEM_OF_UNDYING);
                if (src != -1) {
                    moveToCraft(src, craftSlot);
                    return true;
                }
            }
        } else {
            if (!craftStack.isEmpty() && !isTotem) {
                shiftClick(craftSlot);
                return true;
            }
        }
        return false;
    }

    private boolean handleShulkerBox(int craftSlot, int keepCount) {
        int count = countShulkerBoxInInv();
        ItemStack craftStack = getCraftStack(craftSlot);
        boolean isShulker = isShulkerBox(craftStack.getItem());

        if (count < keepCount) {
            if (isShulker) {
                return retrieveFromCraft(craftSlot, craftStack.getItem());
            }
            if (!craftStack.isEmpty()) {
                shiftClick(craftSlot);
                return true;
            }
        } else if (count > keepCount) {
            if (!craftStack.isEmpty() && !isShulker) {
                shiftClick(craftSlot);
                return true;
            }
            if (craftStack.isEmpty()) {
                int src = findShulkerBoxInInv();
                if (src != -1) {
                    moveToCraft(src, craftSlot);
                    return true;
                }
            }
        } else {
            if (!craftStack.isEmpty() && !isShulker) {
                shiftClick(craftSlot);
                return true;
            }
        }
        return false;
    }

    private int invIndexToUiSlot(int invIndex) {
        if (invIndex < 0 || invIndex > 35) return -1;
        if (invIndex < 9) return 36 + invIndex;
        return invIndex;
    }

    private void moveFromCraftToSlot(int craftSlot, int targetUiSlot) {
        int id = mc.player.inventoryMenu.containerId;
        mc.gameMode.handleInventoryMouseClick(id, craftSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(id, targetUiSlot, 0, ClickType.PICKUP, mc.player);
    }

    private ItemStack getCraftStack(int craftSlot) {
        return mc.player.inventoryMenu.getSlot(craftSlot).getItem();
    }

    private void shiftClick(int slot) {
        mc.gameMode.handleInventoryMouseClick(
                mc.player.inventoryMenu.containerId,
                slot, 0, ClickType.QUICK_MOVE, mc.player);
    }

    private void moveToCraft(int invSlot, int craftSlot) {
        int id = mc.player.inventoryMenu.containerId;
        mc.gameMode.handleInventoryMouseClick(id, invSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(id, craftSlot, 0, ClickType.PICKUP, mc.player);
    }

    private void mergeToCraft(int invSlot, int craftSlot) {
        int id = mc.player.inventoryMenu.containerId;
        mc.gameMode.handleInventoryMouseClick(id, invSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(id, craftSlot, 0, ClickType.PICKUP, mc.player);
        mc.gameMode.handleInventoryMouseClick(id, invSlot, 0, ClickType.PICKUP, mc.player);
    }

    private int countTotalInInv(Item item) {
        int total = 0;
        for (int i = 9; i <= 44; i++) {
            ItemStack s = mc.player.inventoryMenu.getSlot(i).getItem();
            if (s.is(item)) total += s.getCount();
        }
        return total;
    }

    private int countInRange(Item item, int from, int to) {
        int count = 0;
        for (int i = from; i <= to; i++) {
            if (mc.player.inventoryMenu.getSlot(i).getItem().is(item)) count++;
        }
        return count;
    }

    private int countTurtlePotionInInv() {
        int count = 0;
        for (int i = 9; i <= 44; i++) {
            if (isTurtlePotion(mc.player.inventoryMenu.getSlot(i).getItem())) count++;
        }
        return count;
    }

    private int countShulkerBoxInInv() {
        int count = 0;
        for (int i = 9; i <= 44; i++) {
            if (isShulkerBox(mc.player.inventoryMenu.getSlot(i).getItem().getItem())) count++;
        }
        return count;
    }

    private int findItemInInv(Item item) {
        for (int i = 9; i <= 44; i++) {
            if (mc.player.inventoryMenu.getSlot(i).getItem().is(item)) return i;
        }
        return -1;
    }

    private int findTurtlePotionInInv() {
        for (int i = 9; i <= 44; i++) {
            if (isTurtlePotion(mc.player.inventoryMenu.getSlot(i).getItem())) return i;
        }
        return -1;
    }

    private int findShulkerBoxInInv() {
        for (int i = 9; i <= 44; i++) {
            if (isShulkerBox(mc.player.inventoryMenu.getSlot(i).getItem().getItem())) return i;
        }
        return -1;
    }

    private int findSafeStackToPush(Item item, int total, int targetCount) {
        return findSafeStackToPush(item, total, targetCount, null);
    }

    private int findSafeStackToPush(Item item, int total, int targetCount, ItemStack mergeTarget) {
        int bestSlot = -1, maxCount = -1;
        for (int i = 9; i <= 44; i++) {
            ItemStack s = mc.player.inventoryMenu.getSlot(i).getItem();
            if (s.is(item)
                    && canMoveStackToCraft(s, mergeTarget)
                    && total - s.getCount() >= targetCount) {
                if (s.getCount() > maxCount) {
                    maxCount = s.getCount();
                    bestSlot = i;
                }
            }
        }
        return bestSlot;
    }

    private boolean canMoveStackToCraft(ItemStack stack, ItemStack mergeTarget) {
        return mergeTarget == null
                || mergeTarget.isEmpty()
                || ItemStack.isSameItemSameComponents(stack, mergeTarget);
    }
    private boolean isTurtlePotion(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION)
                && !stack.is(Items.LINGERING_POTION)) return false;

        PotionContents comp = stack.get(DataComponents.POTION_CONTENTS);
        if (comp == null) return false;
        for (net.minecraft.world.effect.MobEffectInstance effect : comp.getAllEffects()) {
            if (effect.getEffect() == net.minecraft.world.effect.MobEffects.RESISTANCE
                    || effect.getEffect().value() == net.minecraft.world.effect.MobEffects.RESISTANCE.value()) {
                return true;
            }
        }
        return false;
    }
    private boolean isShulkerBox(Item item) {
        return item instanceof BlockItem blockItem && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }
}
