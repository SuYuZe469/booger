package studio.booger.features.modules.misc;

import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import mixin.inventory.AccessorAbstractContainerMenu;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class NoPacketModule extends Module {
    public static NoPacketModule INSTANCE;

    public final Setting<Boolean> closeScreen = bool("S2CCloseScreen", true);
    public final Setting<Boolean> serverRotate = bool("S2CRotate", true);
    public final Setting<Boolean> applyYaw = bool("ApplyYaw", true);
    public final Setting<Boolean> serverInventory = bool("S2CInventory", false);
    public final Setting<Long> timeout = num("Timeout", 500L, 0L, 1000L, 10L);
    public final Setting<Boolean> autoSync = bool("AutoSync", false);
    public final Setting<Long> delay = num("Delay", 2000L, 0L, 5000L, 50L);

    public final Setting<Boolean> antiDecodeKick = bool("AntiDecodeKick", true);
    public final Setting<Boolean> decodeLog = bool("DecodeLog", true);

    private final Timer clickTimer = new Timer();
    private final Timer syncTimer = new Timer();
    private boolean sendingSyncPacket;

    public NoPacketModule() {
        super("NoPacket", "Blocks selected server packet corrections.", Category.MISC);
        INSTANCE = this;
        applyYaw.setParent(serverRotate);
        timeout.setParent(serverInventory);
        autoSync.setParent(serverInventory);
        delay.setParent(autoSync);
        decodeLog.setParent(antiDecodeKick);

        antiDecodeKick.description("跨版本(ViaFabricPlus)时丢弃无法解析的服务端数据包，防止 DecoderException 导致断开连接。");
        decodeLog.description("丢弃数据包时在控制台输出原因。");
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (event.getPacket() instanceof ServerboundContainerClickPacket && !sendingSyncPacket) {
            clickTimer.reset();
            syncTimer.reset();
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck()) return;
        if (closeScreen.getValue() && event.getPacket() instanceof ClientboundContainerClosePacket && isInventoryContext()) {
            event.cancel();
            return;
        }
        if (!serverInventory.getValue() || mc.player.isCreative()) return;

        AbstractContainerMenu inventory = mc.player.inventoryMenu;
        if (event.getPacket() instanceof ClientboundContainerSetContentPacket packet) {
            if (packet.containerId() != inventory.containerId) return;
            applyContentSync(inventory, packet);
            event.cancel();
        } else if (event.getPacket() instanceof ClientboundContainerSetSlotPacket packet
                && packet.getContainerId() == inventory.containerId) {
            event.cancel();
        }
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || !serverInventory.getValue() || !autoSync.getValue() || mc.player.isCreative()) return;
        if (!clickTimer.passedMs(timeout.getValue()) || !syncTimer.passedMs(delay.getValue())) return;
        sendingSyncPacket = true;
        try {
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, -1, 0, ClickType.PICKUP, mc.player);
        } finally {
            sendingSyncPacket = false;
        }
        syncTimer.reset();
    }

    private void applyContentSync(AbstractContainerMenu inventory, ClientboundContainerSetContentPacket packet) {
        boolean allowSync = clickTimer.passedMs(timeout.getValue());
        List<ItemStack> items = packet.items();
        for (int index = 0; index < items.size() && index < inventory.slots.size(); index++) {
            Slot slot = inventory.getSlot(index);
            ItemStack incoming = items.get(index);
            ItemStack current = slot.getItem();
            if (allowSync || current.getItem() == incoming.getItem() || (incoming.isEmpty() && current.isStackable())) {
                slot.set(incoming);
            }
        }
        if (allowSync) {
            inventory.setCarried(packet.carriedItem());
            ((AccessorAbstractContainerMenu) inventory).booger$setStateId(packet.stateId());
            clickTimer.reset();
        }
    }

    private boolean isInventoryContext() {
        return mc.screen == null || mc.screen instanceof OptionsScreen || mc.screen instanceof ChatScreen
                || mc.screen instanceof InventoryScreen || mc.screen instanceof PauseScreen;
    }

    public static boolean blocksServerRotation() {
        NoPacketModule module = studio.booger.Booger.moduleManager == null ? null
                : studio.booger.Booger.moduleManager.getModuleByClass(NoPacketModule.class);
        return module != null && module.isEnabled() && module.serverRotate.getValue();
    }

    public static boolean applyServerYaw() {
        NoPacketModule module = studio.booger.Booger.moduleManager == null ? null
                : studio.booger.Booger.moduleManager.getModuleByClass(NoPacketModule.class);
        return module != null && module.isEnabled() && module.applyYaw.getValue();
    }

    public static boolean antiDecodeKick() {
        NoPacketModule module = INSTANCE;
        return module != null && module.isEnabled() && module.antiDecodeKick.getValue();
    }

    public static boolean decodeLog() {
        NoPacketModule module = INSTANCE;
        return module != null && module.decodeLog.getValue();
    }
}
