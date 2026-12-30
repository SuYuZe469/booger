package studio.booger.util;

import mixin.network.AccessorServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;

public final class ServerboundInteractPacketFactory {
    private ServerboundInteractPacketFactory() {
    }

    public static ServerboundInteractPacket createAttack(int entityId, boolean usingSecondaryAction) {
        return AccessorServerboundInteractPacket.booger$create(
                entityId,
                usingSecondaryAction,
                AccessorServerboundInteractPacket.booger$attackAction());
    }
}
