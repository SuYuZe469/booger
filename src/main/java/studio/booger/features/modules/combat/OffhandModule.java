package studio.booger.features.modules.combat;

import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.inventory.InventoryUtil;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class OffhandModule extends Module {
    private static final float CRYSTAL_RADIUS = 12.0f;
    private static final float HARD_BLOCK_RESISTANCE = 600.0f;

    public final Setting<OffhandItem> item = mode("Item", OffhandItem.TOTEM);

    public final Setting<Boolean> safe = bool("Safe", true);
    public final Setting<Double> safeHealth = num("Health", 36.0, 0.0, 36.0, 0.1);
    public final Setting<Boolean> lethalCrystal = bool("LethalCrystal", true);

    public final Setting<Boolean> gapSwitch = bool("GapSwitch", false);
    public final Setting<Boolean> always = bool("Always", false);
    public final Setting<Boolean> gapOnTotem = bool("Gap-Totem", false);
    public final Setting<Boolean> gapOnSword = bool("Gap-Sword", true);
    public final Setting<Boolean> gapOnPick = bool("Gap-Pickaxe", false);

    public final Setting<Boolean> mainHandTotem = bool("MainHandTotem", false);
    public final Setting<Integer> slot = num("Slot", 1, 1, 9);
    public final Setting<Boolean> forceUpdate = bool("ForceUpdate", false);
    public final Setting<Boolean> withOffhand = bool("WithOffhand", false);

    public final Setting<SwapMode> swapMode = mode("SwapMode", SwapMode.CLICK_SLOT);
    public final Setting<Long> delay = num("Delay", 50L, 0L, 500L, 1L);
    public final Setting<Timing> timing = mode("Timing", Timing.PRE);

    private final Timer timer = new Timer();

    public OffhandModule() {
        super("Offhand", "Manages offhand items using ForeverHack's safety rules.", Category.COMBAT);

        safeHealth.setParent(safe);
        lethalCrystal.setParent(safe);
        always.setParent(gapSwitch);
        gapOnTotem.setParent(gapSwitch);
        gapOnSword.setParent(gapSwitch);
        gapOnPick.setParent(gapSwitch);
        slot.setParent(mainHandTotem);
        forceUpdate.setParent(mainHandTotem);
        withOffhand.setParent(mainHandTotem);
        timer.reset();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (timing.getValue() != Timing.POST) {
            tick();
        }
    }

    @Override
    public void onTick() {
        if (timing.getValue() != Timing.PRE) {
            tick();
        }
    }

    @Subscribe
    public void onTotem(TotemEvent event) {
        if (nullCheck() || event.getPlayer() != mc.player) return;

        if (mc.player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
            mc.player.getInventory().removeItem(0, 1);
        } else if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            mc.player.getInventory().setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
        }
    }

    private void tick() {
        if (nullCheck() || mc.gameMode == null || !timer.passedMs(delay.getValue()) || !isInventoryContext()) {
            return;
        }

        if (mainHandTotem.getValue()) {
            int targetHotbarSlot = slot.getValue() - 1;

            if (!mc.player.getInventory().getItem(targetHotbarSlot).is(Items.TOTEM_OF_UNDYING)) {
                int totemSrc = findTotemToRestock(targetHotbarSlot);
                if (totemSrc != -1) {
                    moveToHotbar(totemSrc, targetHotbarSlot);
                    timer.reset();
                    return;
                }
            }
        }

        Item offhandTarget;
        if (shouldGapSwitch()) {
            offhandTarget = Items.GOLDEN_APPLE;
        } else {

            offhandTarget = switch (item.getValue()) {
                case NONE -> null;
                case TOTEM -> Items.TOTEM_OF_UNDYING;
                case CRYSTAL -> Items.END_CRYSTAL;
                case GAPPLE -> Items.GOLDEN_APPLE;
                case SHIELD -> Items.SHIELD;
                case CHORUS -> Items.CHORUS_FRUIT;
            };
        }

        if (offhandTarget != null && !isHoldingInOffhand(offhandTarget)) {
            if (swap(offhandTarget)) {
                timer.reset();
            }
        }

        if (mainHandTotem.getValue()) {

            if (safe.getValue()) {
                boolean unsafe = health() < safeHealth.getValue() || hasLethalCrystal();
                if (unsafe) {
                    int targetHotbarSlot = slot.getValue() - 1;
                    int currentSelected = mc.player.getInventory().getSelectedSlot();

                    int hotbarTotemSlot = mc.player.getInventory().getItem(targetHotbarSlot).is(Items.TOTEM_OF_UNDYING)
                            ? targetHotbarSlot
                            : findHotbarItem(Items.TOTEM_OF_UNDYING);

                    if (hotbarTotemSlot != -1 && (hotbarTotemSlot != currentSelected || forceUpdate.getValue())) {
                        InventoryUtil.swap(hotbarTotemSlot);
                    }
                }
            }
        }
    }

    private boolean isHoldingInOffhand(Item target) {
        ItemStack offhand = mc.player.getOffhandItem();
        if (offhand.is(target)) return true;
        return target == Items.GOLDEN_APPLE && offhand.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private boolean shouldGapSwitch() {
        if (!gapSwitch.getValue() || !mc.options.keyUse.isDown()) return false;

        Item main = mc.player.getMainHandItem().getItem();
        return (gapOnSword.getValue() && mc.player.getMainHandItem().is(ItemTags.SWORDS))
                || (always.getValue() && main != Items.GOLDEN_APPLE && main != Items.ENCHANTED_GOLDEN_APPLE)
                || (gapOnPick.getValue() && mc.player.getMainHandItem().is(ItemTags.PICKAXES))
                || (gapOnTotem.getValue() && main == Items.TOTEM_OF_UNDYING);
    }

    private boolean swap(Item target) {
        int source = target == Items.GOLDEN_APPLE ? getGAppleSlot() : findOffhandSwapSlot(target);
        if (source == -1) return false;

        switch (swapMode.getValue()) {
            case CLICK_SLOT -> {
                click(source, 0, ClickType.PICKUP);
                click(45, 0, ClickType.PICKUP);
                click(source, 0, ClickType.PICKUP);
            }
            case OFFHAND_SWAP -> click(source, 40, ClickType.SWAP);
            case PICK -> pickSwap(source);
        }
        return true;
    }

    private void moveToHotbar(int source, int targetHotbarSlot) {
        switch (swapMode.getValue()) {
            case CLICK_SLOT -> {
                click(source, 0, ClickType.PICKUP);
                click(targetHotbarSlot + 36, 0, ClickType.PICKUP);
                click(source, 0, ClickType.PICKUP);
            }
            case OFFHAND_SWAP, PICK -> click(source, targetHotbarSlot, ClickType.SWAP);
        }
    }

    private void pickSwap(int source) {
        int selected = mc.player.getInventory().getSelectedSlot();
        click(source, selected, ClickType.SWAP);
        mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
                net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                BlockPos.ZERO, Direction.DOWN
        ));
        click(source, selected, ClickType.SWAP);
    }

    private void click(int menuSlot, int button, ClickType type) {
        mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, menuSlot, button, type, mc.player);
    }

    private int getGAppleSlot() {
        int enchanted = findRawInventorySlot(Items.ENCHANTED_GOLDEN_APPLE);
        return enchanted != -1 ? enchanted : findRawInventorySlot(Items.GOLDEN_APPLE);
    }

    private int findOffhandSwapSlot(Item target) {
        if (isHoldingInOffhand(target)) return -1;
        return findRawInventorySlot(target);
    }

    private int findTotemToRestock(int excludeHotbarSlot) {

        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
                return slot;
            }
        }

        for (int slot = 0; slot < 9; slot++) {
            if (slot != excludeHotbarSlot && mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
                return slot + 36;
            }
        }
        return -1;
    }

    private int findRawInventorySlot(Item target) {
        for (int rawSlot = 35; rawSlot >= 0; rawSlot--) {
            if (mc.player.getInventory().getItem(rawSlot).is(target)) {
                return rawSlot < 9 ? rawSlot + 36 : rawSlot;
            }
        }
        return -1;
    }

    private int findHotbarItem(Item target) {
        for (int hotbarSlot = 0; hotbarSlot < 9; hotbarSlot++) {
            if (mc.player.getInventory().getItem(hotbarSlot).is(target)) {
                return hotbarSlot;
            }
        }
        return -1;
    }

    private float health() {
        return mc.player.getHealth() + mc.player.getAbsorptionAmount();
    }

    private boolean hasLethalCrystal() {
        if (!lethalCrystal.getValue() || mc.level == null) return false;

        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class,
                mc.player.getBoundingBox().inflate(CRYSTAL_RADIUS), EndCrystal::isAlive)) {
            if (calculateCrystalDamage(crystal.position(), mc.player, mc.player.getBoundingBox()) >= health()) {
                return true;
            }
        }
        return false;
    }

    private float calculateCrystalDamage(Vec3 explosionPos, LivingEntity target, AABB predictedBox) {
        if (target instanceof Player player && player.isCreative()) return 0.0f;

        Vec3 predictedFeet = new Vec3(
                Mth.lerp(0.5, predictedBox.minX, predictedBox.maxX),
                predictedBox.minY,
                Mth.lerp(0.5, predictedBox.minZ, predictedBox.maxZ)
        );
        double distance = predictedFeet.distanceTo(explosionPos);
        if (distance > CRYSTAL_RADIUS) return 0.0f;

        float exposure = exposure(explosionPos, predictedBox);
        double impact = (1.0 - distance / CRYSTAL_RADIUS) * exposure;
        float damage = (int) ((impact * impact + impact) / 2.0 * 7.0 * CRYSTAL_RADIUS + 1.0);
        return applyExplosionReductions(damage, target);
    }

    private float exposure(Vec3 explosionPos, AABB box) {
        double xStep = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double yStep = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double zStep = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        if (xStep <= 0.0 || yStep <= 0.0 || zStep <= 0.0) return 0.0f;

        double xOffset = (1.0 - Math.floor(1.0 / xStep) * xStep) * 0.5;
        double zOffset = (1.0 - Math.floor(1.0 / zStep) * zStep) * 0.5;
        int misses = 0;
        int samples = 0;

        for (double x = 0.0; x <= 1.0; x += xStep) {
            for (double y = 0.0; y <= 1.0; y += yStep) {
                for (double z = 0.0; z <= 1.0; z += zStep) {
                    Vec3 sample = new Vec3(
                            Mth.lerp(x, box.minX, box.maxX) + xOffset,
                            Mth.lerp(y, box.minY, box.maxY),
                            Mth.lerp(z, box.minZ, box.maxZ) + zOffset
                    );
                    if (raycast(sample, explosionPos) == HitResult.Type.MISS) misses++;
                    samples++;
                }
            }
        }
        return samples == 0 ? 0.0f : (float) misses / samples;
    }

    private HitResult.Type raycast(Vec3 start, Vec3 end) {
        BlockHitResult result = BlockGetter.traverseBlocks(start, end, mc.level,
                (level, pos) -> {
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock().getExplosionResistance() < HARD_BLOCK_RESISTANCE) return null;
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    return shape.clip(start, end, pos);
                },
                level -> null);
        return result == null ? HitResult.Type.MISS : result.getType();
    }

    private float applyExplosionReductions(float damage, LivingEntity target) {
        Difficulty difficulty = mc.level.getDifficulty();
        if (difficulty == Difficulty.EASY) {
            damage = Math.min(damage / 2.0f + 1.0f, damage);
        } else if (difficulty == Difficulty.HARD) {
            damage *= 1.5f;
        }

        float armor = (float) Math.floor(target.getAttributeValue(Attributes.ARMOR));
        float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float armorFactor = Mth.clamp(armor - damage / (2.0f + toughness / 4.0f), armor * 0.2f, 20.0f);
        damage *= 1.0f - armorFactor / 25.0f;

        MobEffectInstance resistance = target.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) {
            damage *= 1.0f - (resistance.getAmplifier() + 1) * 0.2f;
        }

        int protection = 0;
        for (EquipmentSlot equipmentSlot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = target.getItemBySlot(equipmentSlot);
            if (stack.isEmpty()) continue;
            for (var enchantment : stack.getEnchantments().entrySet()) {
                if (enchantment.getKey().is(Enchantments.BLAST_PROTECTION)) {
                    protection += enchantment.getIntValue() * 2;
                } else if (enchantment.getKey().is(Enchantments.PROTECTION)) {
                    protection += enchantment.getIntValue();
                }
            }
        }
        damage *= 1.0f - Mth.clamp(protection * 0.04f, 0.0f, 0.80f);
        return Math.max(damage, 0.0f);
    }

    private boolean isInventoryContext() {
        return mc.screen == null || mc.screen instanceof ChatScreen || mc.screen instanceof InventoryScreen
                || mc.screen instanceof OptionsScreen || mc.screen instanceof PauseScreen || mc.screen instanceof BoogerGui;
    }

    @Override
    public String getInfo() {
        return item.getValue().name();
    }

    public enum OffhandItem {
        NONE, TOTEM, CRYSTAL, GAPPLE, SHIELD, CHORUS
    }

    public enum SwapMode {
        CLICK_SLOT, OFFHAND_SWAP, PICK
    }

    public enum Timing {
        ALL, PRE, POST
    }
}
