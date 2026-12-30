package mixin.entity;

import studio.booger.features.modules.player.GhostHandModule;
import studio.booger.util.GhostHandClipContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(Entity.class)
public class MixinEntityGhostHand {
    @Inject(method = "pick", at = @At("HEAD"), cancellable = true)
    private void booger$ghostHandBlocks(double range, float partialTick, boolean includeFluids,
                                       CallbackInfoReturnable<HitResult> cir) {
        if (!GhostHandModule.ignoresBlocks()) {
            return;
        }

        Entity entity = (Entity) (Object) this;
        if (entity != Minecraft.getInstance().getCameraEntity()) {
            return;
        }

        Vec3 from = entity.getEyePosition(partialTick);
        Vec3 look = entity.getViewVector(partialTick);
        Vec3 to = from.add(look.x * range, look.y * range, look.z * range);
        cir.setReturnValue(entity.level().clip(new GhostHandClipContext(from, to, includeFluids, entity)));
    }
}
