package studio.booger.features.modules.misc;

import studio.booger.ducks.network.IPlayerMovePacket;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;

public class AntiHungerModule extends Module {
    public static AntiHungerModule INSTANCE;

    public final Setting<Boolean> sprint = bool("Sprint", false);
    public final Setting<Boolean> ground = bool("Ground", true);

    public AntiHungerModule() {
        super("AntiHunger", "Reduces hunger loss by spoofing sprint and ground state.", Category.MISC);
        INSTANCE = this;
    }

    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || mc.gameMode == null || KeyPearlModule.isThrowing()) return;

        if (sprint.getValue()
                && event.getPacket() instanceof ServerboundPlayerCommandPacket packet
                && packet.getAction() == ServerboundPlayerCommandPacket.Action.START_SPRINTING) {
            event.cancel();
            return;
        }

        if (ground.getValue()
                && event.getPacket() instanceof ServerboundMovePlayerPacket packet
                && mc.player.fallDistance <= 0.0F
                && !mc.gameMode.isDestroying()) {
            ((IPlayerMovePacket) packet).booger$setOnGround(false);
        }
    }
}
