package mixin.entity;

import studio.booger.Booger;
import studio.booger.event.impl.entity.JumpDelayEvent;
import studio.booger.features.modules.movement.ElytraFlyModule;
import studio.booger.features.modules.movement.ScaffoldModule;
import studio.booger.features.modules.player.NoEffectModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(LivingEntity.class)
public class MixinLivingEntity {
    @Shadow private int noJumpDelay;

    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true)
    private void booger$noEffect(Holder<MobEffect> effect, CallbackInfoReturnable<Boolean> cir) {
        Boolean result = studio.booger.handler.PlayerHandler.handleHasEffect(this, effect);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "getFallFlyingTicks", at = @At("HEAD"), cancellable = true)
    private void booger$elytraFlyNoAnimationTicks(CallbackInfoReturnable<Integer> cir) {
        Integer result = studio.booger.handler.PlayerHandler.handleElytraFlyNoAnimationTicks(this);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void booger$elytraFlyNoAnimationDimensions(Pose pose,
                                                         CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions result = studio.booger.handler.PlayerHandler.handleElytraFlyNoAnimationDimensions(this);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void booger$jumpDelayTick(CallbackInfo ci) {
        noJumpDelay = studio.booger.handler.PlayerHandler.handleJumpDelayTick(this, noJumpDelay);
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void booger$syncJumpPre(CallbackInfo ci) {
        if (studio.booger.handler.PlayerHandler.handleSyncJumpPre(this)) {
            ci.cancel();
        }
    }

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void booger$syncJumpPost(CallbackInfo ci) {
        studio.booger.handler.PlayerHandler.handleSyncJumpPost(this);
    }
}
