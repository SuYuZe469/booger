package mixin.entity;

import studio.booger.event.impl.entity.player.MoveEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(LocalPlayer.class)
public class MixinLocalPlayerMovement {
    @ModifyArg(
            method = "move",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
            ),
            index = 1
    )
    private Vec3 booger$moveEvent(Vec3 movement) {
        MoveEvent event = new MoveEvent(movement);
        EVENT_BUS.post(event);
        return event.isCancelled() ? movement : event.getVec();
    }
}
