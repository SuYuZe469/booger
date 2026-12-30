package mixin.entity;

import studio.booger.Booger;
import studio.booger.event.Stage;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.entity.player.UpdateWalkingPlayerEvent;
import net.minecraft.client.player.LocalPlayer;
import studio.booger.features.modules.movement.NoSlowModule;
import studio.booger.features.modules.movement.NoPushModule;
import studio.booger.features.modules.player.GhostHandModule;
import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionTracker;
import studio.booger.event.impl.entity.SlowDownEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(LocalPlayer.class)
public class MixinClientPlayerEntity {

    @Inject(method = "raycastHitResult", at = @At("HEAD"), cancellable = true)
    private void booger$ghostHandEntity(float partialTick, Entity cameraEntity,
                                          CallbackInfoReturnable<HitResult> cir) {
        HitResult result = studio.booger.handler.PlayerHandler.handleGhostHandRaycast((LocalPlayer) (Object) this, cameraEntity, partialTick);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void booger$cancelBlockPush(double x, double z, CallbackInfo ci) {
        if (studio.booger.handler.PlayerHandler.handleBlockPush()) {
            ci.cancel();
        }
    }

    @Inject(method = "itemUseSpeedMultiplier", at = @At("RETURN"), cancellable = true)
    private void booger$noSlowMultiplier(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(studio.booger.handler.PlayerHandler.handleNoSlowMultiplier((LocalPlayer) (Object) this, cir.getReturnValue()));
    }

    @Inject(method = "isSlowDueToUsingItem", at = @At("RETURN"), cancellable = true)
    private void booger$noSlowFlag(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(studio.booger.handler.PlayerHandler.handleNoSlowFlag((LocalPlayer) (Object) this, cir.getReturnValue()));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void tickPreHook(CallbackInfo ci) {
        studio.booger.handler.PlayerHandler.handleTickPre((LocalPlayer) (Object) this);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void tickHook(CallbackInfo ci) {
        studio.booger.handler.PlayerHandler.handleTickPost();
    }

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void sendPositionPreHook(CallbackInfo ci) {
        studio.booger.handler.PlayerHandler.handleSendPositionPre((LocalPlayer) (Object) this);
    }

    @Inject(method = "sendPosition", at = @At("TAIL"))
    private void sendPositionPostHook(CallbackInfo ci) {
        studio.booger.handler.PlayerHandler.handleSendPositionPost((LocalPlayer) (Object) this);
    }
}
