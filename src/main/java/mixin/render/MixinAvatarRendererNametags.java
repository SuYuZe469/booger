package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.handler.RenderHandler;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(AvatarRenderer.class)
public class MixinAvatarRendererNametags {
    @Inject(
            method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void booger$submitNametag(AvatarRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                        CameraRenderState cameraState, CallbackInfo ci) {
        if (RenderHandler.handleNametag(state, pose, collector, cameraState)) {
            ci.cancel();
        }
    }
}
