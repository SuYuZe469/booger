package mixin.render;

import studio.booger.features.modules.render.AmbienceModule;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.LightningBoltRenderer;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@MixinObfuscate
@Mixin(LightningBoltRenderer.class)
public class MixinLightningBoltRenderer {
    @Redirect(
            method = "quad",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(FFFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private static VertexConsumer booger$lightningColor(VertexConsumer consumer,
                                                        float red, float green, float blue, float alpha) {
        AmbienceModule module = AmbienceModule.INSTANCE;
        if (module == null || !module.isEnabled() || !module.lightning.getValue()) {
            return consumer.setColor(red, green, blue, alpha);
        }
        var color = module.lightningColor.getValue();
        return consumer.setColor(color.getRed() / 255.0f, color.getGreen() / 255.0f,
                color.getBlue() / 255.0f, color.getAlpha() / 255.0f);
    }
}
