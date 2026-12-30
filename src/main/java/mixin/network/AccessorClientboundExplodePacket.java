package mixin.network;

import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Optional;

@MixinObfuscate
@Mixin(ClientboundExplodePacket.class)
public interface AccessorClientboundExplodePacket {
    @Accessor("playerKnockback")
    @Mutable
    void setPlayerKnockback(Optional<Vec3> playerKnockback);
}
