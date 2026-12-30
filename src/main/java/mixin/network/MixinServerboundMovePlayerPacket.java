package mixin.network;

import studio.booger.ducks.network.IPlayerMovePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinObfuscate
@Mixin(ServerboundMovePlayerPacket.class)
public interface MixinServerboundMovePlayerPacket extends IPlayerMovePacket {
    @Override
    @Mutable
    @Accessor("onGround")
    void booger$setOnGround(boolean onGround);
}
