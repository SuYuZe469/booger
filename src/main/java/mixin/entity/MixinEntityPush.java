package mixin.entity;

import studio.booger.event.impl.entity.PushEvent;
import studio.booger.features.modules.movement.NoPushModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(Entity.class)
public class MixinEntityPush {

    @Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
    private void booger$cancelEntityMomentum(double x, double y, double z, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer && NoPushModule.isActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "isPushable", at = @At("RETURN"), cancellable = true)
    private void booger$pushEvent(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || !((Object) this instanceof LocalPlayer)) return;
        PushEvent event = new PushEvent();
        if (EVENT_BUS.post(event) || event.isCancelled()) cir.setReturnValue(false);
    }
}
