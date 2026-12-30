package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.features.modules.render.ShaderModule;
import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@MixinObfuscate
@Mixin(EntityRenderDispatcher.class)
public class MixinEntityRenderDispatcher {
    @Redirect(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitFlame(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lorg/joml/Quaternionf;)V"
            )
    )
    private void booger$skipFireForShaderEntities(SubmitNodeCollector collector, PoseStack poseStack,
                                                  EntityRenderState state, Quaternionf rotation) {
        NoRenderModule noRender = NoRenderModule.getInstance();
        boolean noEntityFire = noRender != null && NoRenderModule.option(noRender.entityFire);
        if (!noEntityFire && (!ShaderModule.isActive() || !state.appearsGlowing())) {
            collector.submitFlame(poseStack, state, rotation);
        }
    }
}
