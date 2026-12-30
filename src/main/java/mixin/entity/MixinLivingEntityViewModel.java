package mixin.entity;

import studio.booger.features.modules.render.ViewModelModule;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityViewModel {
    @Inject(method = "getCurrentSwingDuration", at = @At("HEAD"), cancellable = true)
    private void booger$swingDuration(CallbackInfoReturnable<Integer> cir) {
        ViewModelModule module = ViewModelModule.getInstance();
        if (module != null && module.isEnabled() && module.slowAnimation.getValue()) {
            cir.setReturnValue(module.slowAnimationVal.getValue());
        }
    }
}
