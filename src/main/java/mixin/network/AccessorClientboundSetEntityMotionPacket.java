package mixin.network;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinObfuscate
@Mixin(ClientboundSetEntityMotionPacket.class)
public interface AccessorClientboundSetEntityMotionPacket {
    @Accessor("movement")
    @Mutable
    void setMovement(Vec3 movement);
}
