package studio.booger.util.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import studio.booger.Booger;
import studio.booger.features.modules.render.CrystalChamsModule;
import net.minecraft.client.Minecraft;

public final class CrystalChamsRenderQueue {
    private static final Batch[] BATCHES = {
            new Batch(false, true), new Batch(false, false), new Batch(true, true), new Batch(true, false)
    };
    private static boolean active;
    private static boolean failureLogged;
    private static boolean drawFailureLogged;

    private CrystalChamsRenderQueue() {}

    private static boolean hasEnabledModule() {
        return CrystalChamsModule.INSTANCE != null && CrystalChamsModule.INSTANCE.isEnabled();
    }

    public static void beginFrame() {
        discard();
        active = false;
        if (!hasEnabledModule()) {
            for (Batch batch : BATCHES) {
                if (batch.storage != null) batch.storage.close();
                batch.storage = null;
            }
            return;
        }
        try {
            active = IrisHandShaderCompat.isShaderPackActive();
        } catch (ReflectiveOperationException exception) {
            if (!failureLogged) {
                failureLogged = true;
                Booger.LOGGER.warn("Could not detect Iris for Chams", exception);
            }
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isShadowPass() {
        try {
            return IrisHandShaderCompat.isShadowPass();
        } catch (ReflectiveOperationException exception) {

            if (!failureLogged) {
                failureLogged = true;
                Booger.LOGGER.warn("Could not inspect Iris shadow pass for Chams", exception);
            }
            return true;
        }
    }

    public static VertexConsumer buffer(boolean lines, boolean depth) {
        Batch batch = BATCHES[(lines ? 2 : 0) + (depth ? 0 : 1)];
        if (batch.storage == null) batch.storage = new ByteBufferBuilder(65536);
        if (batch.builder == null) {
            batch.builder = new BufferBuilder(batch.storage, lines ? VertexFormat.Mode.LINES : VertexFormat.Mode.QUADS,
                    lines ? DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH : DefaultVertexFormat.POSITION_COLOR);
        }
        return batch.builder;
    }

    public static void renderAfterWorld() {
        if (!active) return;
        active = false;
        if (!hasEnabledModule()) {
            discard();
            return;
        }
        var target = Minecraft.getInstance().getMainRenderTarget();
        var oldColor = RenderSystem.outputColorTextureOverride;
        var oldDepth = RenderSystem.outputDepthTextureOverride;
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {

            modelView.identity();
            RenderSystem.outputColorTextureOverride = target.getColorTextureView();
            RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
            for (Batch batch : BATCHES) {
                if (batch.builder == null) continue;
                var mesh = batch.builder.build();
                batch.builder = null;
                if (mesh != null) (batch.lines ? Layers.lines(batch.depth) : Layers.quads(batch.depth)).draw(mesh);
            }
            drawFailureLogged = false;
        } catch (RuntimeException exception) {
            if (!drawFailureLogged) {
                drawFailureLogged = true;
                Booger.LOGGER.error("Failed to draw Chams after Iris world rendering", exception);
            }
        } finally {
            RenderSystem.outputColorTextureOverride = oldColor;
            RenderSystem.outputDepthTextureOverride = oldDepth;
            modelView.popMatrix();
            discard();
        }
    }

    private static void discard() {
        for (Batch batch : BATCHES) {
            batch.builder = null;
            if (batch.storage != null) batch.storage.clear();
        }
    }

    private static final class Batch {
        private final boolean lines;
        private final boolean depth;
        private ByteBufferBuilder storage;
        private BufferBuilder builder;

        private Batch(boolean lines, boolean depth) {
            this.lines = lines;
            this.depth = depth;
        }
    }
}
