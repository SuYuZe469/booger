package studio.booger.util.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.Booger;
import studio.booger.features.modules.render.NametagsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;

public final class NametagTextQueue {
    private static final SubmitNodeStorage SUBMITS = new SubmitNodeStorage();
    private static final TextFeatureRenderer TEXT = new TextFeatureRenderer();
    private static final CustomFeatureRenderer CUSTOM = new CustomFeatureRenderer();
    private static ByteBufferBuilder storage;
    private static MultiBufferSource.BufferSource buffers;
    private static boolean active;
    private static boolean failureLogged;

    private NametagTextQueue() {}

    private static boolean enabled() {
        return NametagsModule.INSTANCE != null && NametagsModule.INSTANCE.isEnabled();
    }

    public static void beginFrame() {
        SUBMITS.clear();
        SUBMITS.endFrame();
        active = false;
        if (!enabled()) {
            releaseBuffers();
            return;
        }
        try {
            active = IrisHandShaderCompat.isShaderPackActive();
        } catch (ReflectiveOperationException exception) {
            report(exception);
        }
        if (!active) releaseBuffers();
    }

    public static boolean skipShadowPass() {
        if (!active) return false;
        try {
            return IrisHandShaderCompat.isShadowPass();
        } catch (ReflectiveOperationException exception) {
            report(exception);
            return true;
        }
    }

    public static SubmitNodeCollector collector(SubmitNodeCollector original) {
        return active ? SUBMITS : original;
    }

    public static PoseStack pose(PoseStack original) {
        if (!active) return original;
        PoseStack copy = new PoseStack();
        copy.mulPose(RenderSystem.getModelViewStack());
        copy.mulPose(original.last().pose());
        return copy;
    }

    public static void renderAfterWorld() {
        if (!active) return;
        active = false;
        if (!enabled()) {
            SUBMITS.clear();
            return;
        }
        var target = Minecraft.getInstance().getMainRenderTarget();
        var oldColor = RenderSystem.outputColorTextureOverride;
        var oldDepth = RenderSystem.outputDepthTextureOverride;
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try (var ignored = IrisHandShaderCompat.pauseShaderOverrides()) {
            modelView.identity();
            RenderSystem.outputColorTextureOverride = target.getColorTextureView();
            RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
            if (buffers == null) {
                storage = new ByteBufferBuilder(65536);
                buffers = MultiBufferSource.immediate(storage);
            }
            for (var submits : SUBMITS.getSubmitsPerOrder().values()) {
                TEXT.render(submits, buffers);
                CUSTOM.render(submits, buffers);
            }
            buffers.endBatch();
            failureLogged = false;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            report(exception);
            releaseBuffers();
        } finally {
            RenderSystem.outputColorTextureOverride = oldColor;
            RenderSystem.outputDepthTextureOverride = oldDepth;
            modelView.popMatrix();
            SUBMITS.clear();
        }
    }

    private static void releaseBuffers() {
        buffers = null;
        if (storage != null) storage.close();
        storage = null;
    }

    private static void report(Exception exception) {
        if (!failureLogged) {
            failureLogged = true;
            Booger.LOGGER.error("Could not render Nametags text after Iris", exception);
        }
    }
}
