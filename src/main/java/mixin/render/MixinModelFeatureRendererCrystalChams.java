package mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import studio.booger.features.modules.render.CrystalChamsModule;
import studio.booger.util.render.Layers;
import studio.booger.util.render.CrystalChamsRenderQueue;
import org.joml.Matrix3f;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ModelFeatureRenderer.class)
public abstract class MixinModelFeatureRendererCrystalChams {
    @Shadow @Final private PoseStack poseStack;

    @Inject(method = "renderModel", at = @At("HEAD"), cancellable = true)
    private <S> void booger$renderChams(SubmitNodeStorage.ModelSubmit<S> submit, RenderType renderType,
                                          VertexConsumer vertexConsumer, OutlineBufferSource outlineBuffer,
                                          MultiBufferSource.BufferSource bufferSource, CallbackInfo ci) {
        CrystalChamsModule crystal = CrystalChamsModule.INSTANCE;
        boolean isCrystal = crystal != null && crystal.isEnabled() && crystal.isCrystalState(submit.state())
                && crystal.isBaseModel(submit.state(), submit.model());
        if (!isCrystal) return;
        if (CrystalChamsRenderQueue.isActive() && CrystalChamsRenderQueue.isShadowPass()) return;

        Model model = submit.model();
        poseStack.pushPose();
        poseStack.last().set(submit.pose());

        try {
            boolean deferred = CrystalChamsRenderQueue.isActive();
            if (deferred) {
                var modelView = RenderSystem.getModelViewStack();
                poseStack.last().pose().mulLocal(modelView);
                poseStack.last().normal().mulLocal(modelView.normal(new Matrix3f()));
            }
            model.setupAnim(submit.state());

            boolean fill = crystal.shouldFill();
            boolean outline = crystal.shouldOutline();
            boolean fillThroughWall = !crystal.shouldFillDepth();
            boolean outlineThroughWall = !crystal.shouldOutlineDepth();
            int fillColor = crystal.getFillColor();
            int outlineColor = crystal.getOutlineColor();

            if (fill) {
                renderFilled(model, deferred ? CrystalChamsRenderQueue.buffer(false, !fillThroughWall)
                                : bufferSource.getBuffer(fillThroughWall ? Layers.quads() : RenderTypes.debugQuads()),
                        fillColor, crystal);
            }
            if (outline) {
                renderOutline(model, deferred ? CrystalChamsRenderQueue.buffer(true, !outlineThroughWall)
                                : bufferSource.getBuffer(outlineThroughWall ? Layers.lines() : RenderTypes.lines()),
                        outlineColor, crystal.getLineWidth(), crystal);
            }
        } finally {
            poseStack.popPose();
        }

        if (crystal.shouldCancelVanilla()) {
            ci.cancel();
        }
    }

    private void renderFilled(Model model, VertexConsumer consumer, int color, CrystalChamsModule crystal) {
        if (ARGB.alpha(color) == 0) return;
        model.root().visit(poseStack, (pose, path, index, cube) -> {
            if (isPlayerOuterLayer(path)) return;
            if (shouldSkipFill(path, crystal)) return;
            float comp = getScaleCompensation(path, crystal);
            poseStack.pushPose();
            if (comp != 1.0f) {
                poseStack.scale(comp, comp, comp);
            }
            var currentPose = poseStack.last();

            for (ModelPart.Polygon polygon : cube.polygons) {
                for (ModelPart.Vertex vertex : polygon.vertices()) {
                    consumer.addVertex(currentPose, vertex.worldX(), vertex.worldY(), vertex.worldZ()).setColor(color);
                }
            }
            poseStack.popPose();
        });
    }

    private void renderOutline(Model model, VertexConsumer consumer, int color, float width, CrystalChamsModule crystal) {
        if (ARGB.alpha(color) == 0) return;
        model.root().visit(poseStack, (pose, path, index, cube) -> {
            if (isPlayerOuterLayer(path)) return;
            if (shouldSkipOutline(path, crystal)) return;

            float comp = getScaleCompensation(path, crystal);
            poseStack.pushPose();
            if (comp != 1.0f) {
                poseStack.scale(comp, comp, comp);
            }
            var currentPose = poseStack.last();

            for (ModelPart.Polygon polygon : cube.polygons) {
                ModelPart.Vertex[] vertices = polygon.vertices();
                for (int i = 0; i < vertices.length; i++) {
                    ModelPart.Vertex from = vertices[i];
                    ModelPart.Vertex to = vertices[(i + 1) % vertices.length];
                    float dx = to.worldX() - from.worldX();
                    float dy = to.worldY() - from.worldY();
                    float dz = to.worldZ() - from.worldZ();
                    float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (length == 0.0f) continue;
                    consumer.addVertex(currentPose, from.worldX(), from.worldY(), from.worldZ())
                            .setColor(color).setNormal(currentPose, dx / length, dy / length, dz / length).setLineWidth(width);
                    consumer.addVertex(currentPose, to.worldX(), to.worldY(), to.worldZ())
                            .setColor(color).setNormal(currentPose, dx / length, dy / length, dz / length).setLineWidth(width);
                }
            }
            poseStack.popPose();
        });
    }

    private static float getScaleCompensation(String path, CrystalChamsModule crystal) {
        if (crystal == null) return 1.0f;
        String p = path.toLowerCase(java.util.Locale.ROOT);

        if (p.endsWith("cube") && !crystal.renderCore.getValue()) {
            return Math.max(0.01f, crystal.coreScale.getValue()) / 0.00001f;
        }
        if (p.endsWith("inner_glass") && !crystal.renderInner.getValue()) {
            return Math.max(0.01f, crystal.innerScale.getValue()) / 0.00001f;
        }
        if (p.endsWith("outer_glass") && !crystal.renderOuter.getValue()) {
            return Math.max(0.01f, crystal.outerScale.getValue()) / 0.00001f;
        }
        if (p.contains("base") && !crystal.renderBase.getValue()) {
            return Math.max(0.01f, crystal.baseScale.getValue()) / 0.00001f;
        }

        return 1.0f;
    }

    private static boolean shouldSkipFill(String path, CrystalChamsModule crystal) {
        if (crystal == null) return false;
        String p = path.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("base")) return !crystal.fillBase.getValue();
        if (p.endsWith("cube")) return !crystal.fillCore.getValue();
        if (p.endsWith("inner_glass")) return !crystal.fillInner.getValue();
        if (p.endsWith("outer_glass")) return !crystal.fillOuter.getValue();
        return false;
    }

    private static boolean shouldSkipOutline(String path, CrystalChamsModule crystal) {
        if (crystal == null) return false;
        String p = path.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("base")) return !crystal.outlineBase.getValue();
        if (p.endsWith("cube")) return !crystal.outlineCore.getValue();
        if (p.endsWith("inner_glass")) return !crystal.outlineInner.getValue();
        if (p.endsWith("outer_glass")) return !crystal.outlineOuter.getValue();
        return false;
    }

    private static boolean isPlayerOuterLayer(String path) {
        String value = path.toLowerCase(java.util.Locale.ROOT);
        return value.contains("hat") || value.contains("jacket") || value.contains("sleeve") || value.contains("pants");
    }
}
