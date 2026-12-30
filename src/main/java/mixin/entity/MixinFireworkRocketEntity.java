package mixin.entity;

import studio.booger.event.impl.entity.FireworkShooterRotationEvent;
import studio.booger.event.impl.entity.RemoveFireworkEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static studio.booger.util.traits.Util.EVENT_BUS;

@Mixin(FireworkRocketEntity.class)
public class MixinFireworkRocketEntity {
    @Shadow
    private int life;

    @Inject(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;updateRotation()V", shift = At.Shift.AFTER),
            cancellable = true
    )
    private void hookTickPre(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        FireworkRocketEntity rocketEntity = (FireworkRocketEntity) (Object) this;
        RemoveFireworkEvent removeFireworkEvent = new RemoveFireworkEvent(rocketEntity);
        EVENT_BUS.post(removeFireworkEvent);

        if (removeFireworkEvent.isCancelled()) {
            ci.cancel();
            if (this.life == 0 && !rocketEntity.isSilent()) {
                mc.level.playLocalSound(
                        rocketEntity.getX(),
                        rocketEntity.getY(),
                        rocketEntity.getZ(),
                        SoundEvents.FIREWORK_ROCKET_LAUNCH,
                        SoundSource.AMBIENT,
                        3.0F,
                        1.0F,
                        false
                );
            }

            this.life++;
            if (mc.level.isClientSide()) {
                mc.level.addParticle(
                        ParticleTypes.FIREWORK,
                        rocketEntity.getX(),
                        rocketEntity.getY(),
                        rocketEntity.getZ(),
                        mc.level.random.nextGaussian() * 0.05,
                        -rocketEntity.getDeltaMovement().y * 0.5,
                        mc.level.random.nextGaussian() * 0.05
                );
            }
        }
    }

    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getLookAngle()Lnet/minecraft/world/phys/Vec3;"),
            require = 0
    )
    public Vec3 hookGetLookAngle(LivingEntity instance) {
        FireworkShooterRotationEvent event = new FireworkShooterRotationEvent(instance, instance.getYRot(), instance.getXRot());
        EVENT_BUS.post(event);
        return event.isCancelled() ? event.getRotationVector() : instance.getLookAngle();
    }
}
