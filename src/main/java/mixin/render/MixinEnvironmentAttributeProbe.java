package mixin.render;

import studio.booger.features.modules.render.AmbienceModule;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(EnvironmentAttributeProbe.class)
public class MixinEnvironmentAttributeProbe {
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true)
    private void booger$ambience(EnvironmentAttribute attribute, float partialTick,
                                CallbackInfoReturnable<Object> cir) {
        AmbienceModule module = AmbienceModule.INSTANCE;
        if (module != null && module.isEnabled() && attribute == EnvironmentAttributes.FOG_COLOR && module.fog.getValue()) {
            cir.setReturnValue(module.color(module.fogColor.getValue()));
        } else if (module != null && module.isEnabled() && attribute == EnvironmentAttributes.SKY_COLOR && module.sky.getValue()) {
            cir.setReturnValue(module.color(module.skyColor.getValue()));
        }
    }
}
