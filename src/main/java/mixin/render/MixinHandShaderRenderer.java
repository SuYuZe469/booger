package mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.Booger;
import studio.booger.features.modules.render.ShaderModule;
import studio.booger.util.render.IrisHandShaderCompat;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(ItemInHandRenderer.class)
public abstract class MixinHandShaderRenderer {
    @Unique
    private boolean booger$handMaskFailureLogged;

    @WrapMethod(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V")
    private void booger$renderShaderHands(float partialTick, PoseStack poseStack,
                                          SubmitNodeCollector collector, LocalPlayer player, int packedLight,
                                          Operation<Void> original) {
        ShaderModule module = ShaderModule.getInstance();
        boolean captureHands = module != null && module.isEnabled() && module.hands.getValue()
                && Booger.shaderManager != null;
        PoseStack maskPose = null;
        if (captureHands) {
            maskPose = new PoseStack();
            maskPose.last().set(poseStack.last());
        }

        original.call(partialTick, poseStack, collector, player, packedLight);

        if (!captureHands || !module.isEnabled() || !module.hands.getValue()) return;

        RenderTarget target = Booger.shaderManager.getHandMaskTarget();
        GpuTextureView colorTarget = target == null ? null : target.getColorTextureView();
        GpuTextureView depthTarget = target == null || !target.useDepth ? null : target.getDepthTextureView();
        if (colorTarget == null || target.useDepth && depthTarget == null) return;

        GpuTextureView previousColor = RenderSystem.outputColorTextureOverride;
        GpuTextureView previousDepth = RenderSystem.outputDepthTextureOverride;
        try (IrisHandShaderCompat.Scope ignored = IrisHandShaderCompat.pauseShaderOverrides()) {
            try {
                RenderSystem.outputColorTextureOverride = colorTarget;
                RenderSystem.outputDepthTextureOverride = depthTarget;

                original.call(partialTick, maskPose, collector, player, packedLight);
                Booger.shaderManager.markHandMaskReady();
            } finally {
                RenderSystem.outputColorTextureOverride = previousColor;
                RenderSystem.outputDepthTextureOverride = previousDepth;
            }
            booger$handMaskFailureLogged = false;
        } catch (Throwable throwable) {
            if (!booger$handMaskFailureLogged) {
                booger$handMaskFailureLogged = true;
                Booger.LOGGER.error("Failed to render the Earthhack hand shader mask", throwable);
            }
        }
    }
}
