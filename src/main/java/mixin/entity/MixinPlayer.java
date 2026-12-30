package mixin.entity;

import studio.booger.Booger;
import studio.booger.features.modules.player.ReachModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(Player.class)
public class MixinPlayer {
    @Inject(method = "blockInteractionRange", at = @At("HEAD"), cancellable = true)
    private void booger$reachBlockRange(CallbackInfoReturnable<Double> cir) {
        ReachModule module = ReachModule.getInstance();
        if ((Object) this instanceof LocalPlayer && module != null && module.isEnabled()) {
            cir.setReturnValue(module.blockRange.getValue());
        }
    }

    @Inject(method = "entityInteractionRange", at = @At("HEAD"), cancellable = true)
    private void booger$reachEntityRange(CallbackInfoReturnable<Double> cir) {
        ReachModule module = ReachModule.getInstance();
        if ((Object) this instanceof LocalPlayer && module != null && module.isEnabled()) {
            cir.setReturnValue(module.entityRange.getValue());
        }
    }

    @Inject(method = "travel", at = @At("HEAD"))
    private void booger$syncTravelPre(Vec3 travelVector, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && Booger.rotationManager != null) {
            Booger.rotationManager.pushMoveFixRotation(player);
        }
    }

    @Inject(method = "travel", at = @At("TAIL"))
    private void booger$syncTravelPost(Vec3 travelVector, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && Booger.rotationManager != null) {
            Booger.rotationManager.popMoveFixRotation(player);
        }
    }
}
