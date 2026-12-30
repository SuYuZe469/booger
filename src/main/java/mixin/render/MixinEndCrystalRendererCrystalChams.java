package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.features.modules.render.CrystalChamsModule;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.object.crystal.EndCrystalModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(EndCrystalRenderer.class)
public class MixinEndCrystalRendererCrystalChams {
    @Shadow @Final private EndCrystalModel model;

    @Unique
    private static final Identifier BOOGER$END_CRYSTAL_TEXTURE =
            Identifier.withDefaultNamespace("textures/entity/end_crystal/end_crystal.png");

    @Unique
    private boolean booger$crystalChams;

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("HEAD"))
    private void booger$capture(EndCrystalRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                  net.minecraft.client.renderer.state.CameraRenderState camera, CallbackInfo ci) {
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        booger$crystalChams = module != null && module.isCrystalState(state);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("RETURN"))
    private void booger$release(EndCrystalRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                  net.minecraft.client.renderer.state.CameraRenderState camera, CallbackInfo ci) {
        booger$crystalChams = false;
    }

    @Redirect(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private void booger$scale(PoseStack pose, float x, float y, float z) {
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        if (booger$crystalChams && module != null) {
            float scale = module.getScale();
            pose.scale(x * scale, y * scale, z * scale);
        } else {
            pose.scale(x, y, z);
        }
    }

    @Redirect(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void booger$model(SubmitNodeCollector collector, Model model, Object state, PoseStack pose,
                                RenderType renderType, int light, int overlay, int tint,
                                ModelFeatureRenderer.CrumblingOverlay crumbling) {
        CrystalChamsModule module = CrystalChamsModule.INSTANCE;
        if (booger$crystalChams && module != null) {
            module.markBaseModel(state, model);

            boolean origBaseVis = this.model.base.visible;
            this.model.base.visible = module.renderBase.getValue() && ((EndCrystalRenderState) state).showsBottom;

            int alpha = module.getModelAlphaColor();
            if (ARGB.alpha(alpha) < 255) {
                renderType = RenderTypes.entityTranslucent(BOOGER$END_CRYSTAL_TEXTURE);
            }
            collector.submitModel(model, state, pose, renderType, light, overlay,
                    alpha, (TextureAtlasSprite) null, tint, crumbling);

            this.model.base.visible = origBaseVis;
        } else {
            collector.submitModel(model, state, pose, renderType, light, overlay, tint, crumbling);
        }
    }
}
