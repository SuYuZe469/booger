package studio.booger.features.modules.player;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.ducks.network.IPlayerMovePacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

public class PacketEatModule extends Module {
    public static PacketEatModule INSTANCE;

    public final Setting<Boolean> deSync = bool("DeSync", false);
    public final Setting<Boolean> noRelease = bool("NoRelease", true);

    public PacketEatModule() {
        super("PacketEat", "Sends eating packets directly, bypassing the client animation state.", Category.PLAYER);
        INSTANCE = this;
    }

    @Oa7hExclude
    @Override
    public void onTick() {
        if (nullCheck() || mc.getConnection() == null) return;
        if (!deSync.getValue() || !mc.player.isUsingItem()) return;
        if (!mc.player.getUseItem().has(DataComponents.FOOD)) return;

        var predictions = ((mixin.render.AccessorClientLevel) mc.level)
                .booger$getBlockStatePredictionHandler().startPredicting();
        try {
            mc.getConnection().send(new ServerboundUseItemPacket(
                    mc.player.getUsedItemHand(),
                    predictions.currentSequence(),
                    Booger.rotationManager.getServerYaw(),
                    Booger.rotationManager.getServerPitch()));
        } finally {
            predictions.close();
        }
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) return;
        if (!noRelease.getValue()) return;
        if (!(event.getPacket() instanceof ServerboundPlayerActionPacket packet)) return;
        if (packet.getAction() != ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) return;
        if (!mc.player.isUsingItem() || !mc.player.getUseItem().has(DataComponents.FOOD)) return;
        event.cancel();
    }
}
