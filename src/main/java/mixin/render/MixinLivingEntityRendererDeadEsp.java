package mixin.render;

import studio.booger.features.modules.render.DeadESPModule;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(LivingEntityRenderer.class)
public abstract class MixinLivingEntityRendererDeadEsp {
    @Shadow
    protected abstract Identifier getTextureLocation(LivingEntityRenderState state);

    @Redirect(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void booger$applyDeadEspAlpha(SubmitNodeCollector collector, Model model, Object state,
                                            com.mojang.blaze3d.vertex.PoseStack pose, RenderType renderType,
                                            int light, int overlay, int tint, TextureAtlasSprite sprite,
                                            int outlineColor, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        Integer deadAlpha = DeadESPModule.getStateAlpha(state);
        if (deadAlpha != null) {
            if (deadAlpha <= 0) return;
            if (deadAlpha < 255 && state instanceof LivingEntityRenderState living) {
                renderType = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(
                        getTextureLocation(living), true);
            }
            tint = ARGB.multiply(tint, ARGB.color(deadAlpha, 255, 255, 255));
        }
        collector.submitModel(model, state, pose, renderType, light, overlay, tint, sprite, outlineColor, crumbling);
    }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL")
    )
    private void booger$cancelDeathAnimation(LivingEntity entity, LivingEntityRenderState state,
                                               float partialTick, CallbackInfo ci) {
        if (!DeadESPModule.shouldCancelDeathAnimation(entity)) return;
        state.deathTime = 0.0f;
        state.hasRedOverlay = false;
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void booger$hideRealCorpse(LivingEntityRenderState state,
                                         com.mojang.blaze3d.vertex.PoseStack pose,
                                         net.minecraft.client.renderer.SubmitNodeCollector collector,
                                         net.minecraft.client.renderer.state.CameraRenderState camera,
                                         CallbackInfo ci) {
        if (DeadESPModule.shouldHideDeathState(state)) {
            ci.cancel();
        }
    }
}
