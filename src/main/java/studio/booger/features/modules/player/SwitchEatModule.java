package studio.booger.features.modules.player;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;

public class SwitchEatModule extends Module {
    public static SwitchEatModule INSTANCE;

    public final Setting<Boolean> sword = bool("Sword", true);
    public final Setting<Boolean> mace = bool("Mace", true);
    public final Setting<Boolean> pickAxe = bool("PickAxe", true);
    public final Setting<Boolean> crystal = bool("Crystal", true);
    public final Setting<Boolean> totem = bool("Totem", true);
    public final Setting<Boolean> antiFakeEat = bool("AntiFakeEat", false);

    private int originalSlot = -1;
    private boolean switched;
    private int eatingSlot = -1;
    private int initialAppleCount = -1;
    private long lastEatFinishTime = 0L;
    private static int LIVING_FLAGS_ID = -1;

    static {
        try {
            for (Field f : LivingEntity.class.getDeclaredFields()) {
                if (f.getType() == EntityDataAccessor.class) {
                    f.setAccessible(true);
                    EntityDataAccessor<?> accessor = (EntityDataAccessor<?>) f.get(null);
                    if (accessor != null && accessor.serializer() == net.minecraft.network.syncher.EntityDataSerializers.BYTE) {
                        LIVING_FLAGS_ID = accessor.id();
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
            LIVING_FLAGS_ID = 8;
        }
    }

    public SwitchEatModule() {
        super("SwitchEat", "Temporarily switches selected combat tools to a golden apple with precise Anti-Fake-Eat.", Category.PLAYER);
        INSTANCE = this;
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            restore();
            return;
        }

        if (switched) {
            if (mc.player.isUsingItem() && mc.player.getTicksUsingItem() >= 31) {
                lastEatFinishTime = System.currentTimeMillis();
            }

            updateActiveSwitch();
        }
    }

    @Override
    public void onDisable() {
        restore();
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (!isEnabled() || !antiFakeEat.getValue() || !switched || mc.player == null) return;

        if (!mc.player.isUsingItem()) return;

        Packet<?> packet = event.getPacket();

        if (packet instanceof ClientboundSetEntityDataPacket dataPacket) {
            if (dataPacket.id() == mc.player.getId()) {
                for (SynchedEntityData.DataValue<?> item : dataPacket.packedItems()) {
                    if (item.id() == LIVING_FLAGS_ID && item.value() instanceof Byte flags) {
                        boolean serverUsingItem = (flags & 0x01) != 0;
                        if (!serverUsingItem && mc.player.isUsingItem()) {
                            if (System.currentTimeMillis() - lastEatFinishTime < 1000L) {
                                return;
                            }
                            int currentCount = 0;
                            if (eatingSlot >= 0 && eatingSlot < 9) {
                                ItemStack stack = mc.player.getInventory().getItem(eatingSlot);
                                if (isGoldenApple(stack)) {
                                    currentCount = stack.getCount();
                                }
                            }
                            if (initialAppleCount > 0 && currentCount < initialAppleCount) {
                                initialAppleCount = currentCount;
                                return;
                            }
                            int usedTicks = mc.player.getTicksUsingItem();
                            if (usedTicks < 28) {
                                triggerFakeEatRestart();
                                return;
                            }
                        }
                    }
                }
            }
        }
    }
    private void triggerFakeEatRestart() {
        if (!switched || mc.player == null) return;

        mc.execute(() -> {
            if (mc.player == null) return;
            if (mc.gui != null && mc.gui.getChat() != null) {
                mc.gui.getChat().addMessage(
                        Component.literal("Detected FakeEat!！！  Restart！").withStyle(ChatFormatting.RED)
                );
            }
            mc.player.stopUsingItem();

            mc.rightClickDelay = 0;

            if (!mc.options.keyUse.isDown()) {
                restore();
            }
        });
    }

    public static boolean isEating() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.switched;
    }

    public static boolean tryStartEating() {
        SwitchEatModule module = INSTANCE;
        return module != null && module.isEnabled() && module.startEating();
    }

    private boolean startEating() {
        if (nullCheck() || mc.gameMode == null || mc.gameMode.isDestroying() || mc.player.isHandsBusy()) {
            return false;
        }

        if (switched || isGoldenApple(mc.player.getOffhandItem()) || !canSwitchFrom(mc.player.getMainHandItem())) {
            return false;
        }

        int appleSlot = findGoldenApple();
        if (appleSlot == -1) {
            return false;
        }

        originalSlot = mc.player.getInventory().getSelectedSlot();
        switched = true;
        eatingSlot = appleSlot;
        initialAppleCount = mc.player.getInventory().getItem(appleSlot).getCount();

        selectSlot(appleSlot);
        mc.rightClickDelay = 4;
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        return true;
    }

    private void updateActiveSwitch() {
        if (!mc.options.keyUse.isDown()) {
            restore();
            return;
        }

        if (isGoldenApple(mc.player.getMainHandItem())) {
            return;
        }

        int appleSlot = findGoldenApple();
        if (appleSlot == -1) {
            restore();
        } else {
            selectSlot(appleSlot);
            eatingSlot = appleSlot;
            initialAppleCount = mc.player.getInventory().getItem(appleSlot).getCount();
        }
    }

    private boolean canSwitchFrom(ItemStack stack) {
        return sword.getValue() && stack.is(ItemTags.SWORDS)
                || mace.getValue() && stack.is(Items.MACE)
                || pickAxe.getValue() && stack.is(ItemTags.PICKAXES)
                || crystal.getValue() && stack.is(Items.END_CRYSTAL)
                || totem.getValue() && stack.is(Items.TOTEM_OF_UNDYING);
    }

    public static int findGoldenApple() {
        if (mc.player == null) return -1;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
                return slot;
            }
        }

        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.GOLDEN_APPLE)) {
                return slot;
            }
        }

        return -1;
    }

    public static boolean isGoldenApple(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.is(Items.ENCHANTED_GOLDEN_APPLE) || stack.is(Items.GOLDEN_APPLE);
    }

    public void selectSlot(int slot) {
        if (mc.player.getInventory().getSelectedSlot() == slot) {
            return;
        }

        mc.player.getInventory().setSelectedSlot(slot);
        if (mc.gameMode != null) {
            mc.gameMode.ensureHasSentCarriedItem();
        }
    }

    public void restore() {
        if (!switched) {
            return;
        }

        if (mc.player != null && originalSlot >= 0) {
            selectSlot(originalSlot);
        }

        originalSlot = -1;
        switched = false;
        eatingSlot = -1;
        initialAppleCount = -1;
    }
}
