package mixin.network;

import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@MixinObfuscate
@Mixin(ServerboundInteractPacket.class)
public interface AccessorServerboundInteractPacket {
    @Accessor("action")
    ServerboundInteractPacket.Action booger$getAction();

    @Accessor("entityId")
    int booger$getEntityId();

    @Invoker("<init>")
    static ServerboundInteractPacket booger$create(int entityId, boolean usingSecondaryAction,
                                                     ServerboundInteractPacket.Action action) {
        throw new AssertionError();
    }

    @Accessor("ATTACK_ACTION")
    static ServerboundInteractPacket.Action booger$attackAction() {
        throw new AssertionError();
    }

}
