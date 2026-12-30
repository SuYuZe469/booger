package mixin.render;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.event.impl.render.RenderBlockOutlineEvent;
import studio.booger.features.modules.render.DeadESPModule;
import studio.booger.features.modules.render.ShaderModule;
import studio.booger.features.modules.render.AmbienceModule;
import studio.booger.util.render.ShaderSkyRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.SkyRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

import static studio.booger.util.traits.Util.EVENT_BUS;
import static studio.booger.util.traits.Util.mc;

@MixinObfuscate
@Mixin(LevelRenderer.class)
public class MixinLevelRenderer {
    private static final Identifier ENTITY_OUTLINE_POST_CHAIN = Identifier.fromNamespaceAndPath("minecraft", "entity_outline");

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void booger$captureSkyProjection(GraphicsResourceAllocator allocator, DeltaTracker tickCounter,
                                                boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix,
                                                Matrix4f matrix4f, Matrix4f projectionMatrix, GpuBufferSlice fogBuffer,
                                                Vector4f fogColor, boolean renderSky, CallbackInfo ci) {

        ShaderSkyRenderer.setViewProjection(positionMatrix, matrix4f);
    }

    @WrapMethod(method = "method_62215")
    private static void booger$renderPeakSky(GpuBufferSlice fogBuffer, SkyRenderState state,
                                              SkyRenderer renderer, Operation<Void> original) {
        AmbienceModule module = AmbienceModule.INSTANCE;
        if (module != null && module.isEnabled() && module.isNewSkySelected()) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFog(fogBuffer);
            if (ShaderSkyRenderer.renderNew(module, () -> original.call(fogBuffer, state, renderer))) return;
        }
        original.call(fogBuffer, state, renderer);
    }

    @Inject(method = "method_62215", at = @At("HEAD"), cancellable = true)
    private static void booger$renderShaderSky(GpuBufferSlice fogBuffer, SkyRenderState state,
                                                 SkyRenderer renderer, CallbackInfo ci) {
        AmbienceModule ambience = AmbienceModule.INSTANCE;
        if (ambience == null || !ambience.isEnabled() || !ambience.sky.getValue()
                || ambience.skyMode.getValue() == AmbienceModule.SkyMode.COLOR
                || ambience.skyMode.getValue() == AmbienceModule.SkyMode.New) {
            return;
        }
        if (ambience.skyMode.getValue() == AmbienceModule.SkyMode.TEXTURE && !ShaderSkyRenderer.isIrisActive()) {
            return;
        }

        if (ambience.skyMode.getValue() == AmbienceModule.SkyMode.SHADER
                && ambience.shaderStyle.getValue() == AmbienceModule.ShaderStyle.BLACKHOLE2) {
            ci.cancel();
            return;
        }

        if (ShaderSkyRenderer.render(ambience, ambience.skyMode.getValue() == AmbienceModule.SkyMode.SHADER)) {
            ci.cancel();
        }
    }

    @Inject(
            method = "method_62214",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void booger$renderBlackHoleAfterOpaqueTerrain(CallbackInfo ci) {
        AmbienceModule ambience = AmbienceModule.INSTANCE;
        if (ambience != null && ambience.isEnabled() && ambience.sky.getValue()
                && ambience.skyMode.getValue() == AmbienceModule.SkyMode.SHADER
                && ambience.shaderStyle.getValue() == AmbienceModule.ShaderStyle.BLACKHOLE2) {

            ShaderSkyRenderer.renderBlackHole2(ambience, null, null);
        }
    }

    @Inject(method = "submitEntities", at = @At("HEAD"))
    private void booger$submitDeadEspGhosts(PoseStack pose, LevelRenderState levelState,
                                              SubmitNodeCollector collector, CallbackInfo ci) {
        DeadESPModule.onSubmitEntities(pose, levelState.cameraRenderState, collector);
    }

    @Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
    public void renderBlockOutline(MultiBufferSource.BufferSource bufferSource, PoseStack poseStack, boolean bl, LevelRenderState levelRenderState, CallbackInfo ci) {
        if (EVENT_BUS.post(new RenderBlockOutlineEvent())) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void render(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline,
                        Camera camera, Matrix4f positionMatrix, Matrix4f matrix4f, Matrix4f projectionMatrix,
                        GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci, @Local ProfilerFiller profiler) {

        PoseStack stack = new PoseStack();
        stack.pushPose();
        stack.mulPose(Axis.XP.rotationDegrees(mc.gameRenderer.getMainCamera().xRot()));
        stack.mulPose(Axis.YP.rotationDegrees(mc.gameRenderer.getMainCamera().yRot() + 180f));

        profiler.push("booger-render-3d");

        Render3DEvent event = new Render3DEvent(stack, tickCounter.getGameTimeDeltaPartialTick(true));
        EVENT_BUS.post(event);
        stack.popPose();
        profiler.pop();

        AmbienceModule ambience = AmbienceModule.INSTANCE;
        if (ambience != null && ambience.isEnabled() && ambience.bloom.getValue()
                && Booger.shaderManager != null) {
            Booger.shaderManager.renderAmbienceBloom(ambience.blur.getValue(), ambience.intensity.getValue());
        }
    }

    @Redirect(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"
            )
    )
    private PostChain booger$skipVanillaOutlinePost(net.minecraft.client.renderer.ShaderManager shaderManager,
                                                      Identifier identifier, Set<Identifier> targets) {
        if (ENTITY_OUTLINE_POST_CHAIN.equals(identifier) && ShaderModule.isActive()) {
            return null;
        }
        return shaderManager.getPostChain(identifier, targets);
    }

    @Inject(method = "doEntityOutline", at = @At("HEAD"), cancellable = true)
    private void booger$renderEarthhackOutline(CallbackInfo ci) {
        ShaderModule module = ShaderModule.getInstance();
        if (module == null || !module.isEnabled() || Booger.shaderManager == null) {
            return;
        }

        LevelRenderer renderer = (LevelRenderer) (Object) this;
        RenderTarget target = ((AccessorLevelRenderer) renderer).booger$getPersistentEntityOutlineTarget();
        if (Booger.shaderManager.renderEntityOutline(module, target)) {
            ci.cancel();
        }
    }

}
