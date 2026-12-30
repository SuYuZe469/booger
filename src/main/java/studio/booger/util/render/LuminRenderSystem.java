package studio.booger.util.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.CachedOrthoProjectionMatrixBuffer;

import static studio.booger.util.traits.Util.mc;

public final class LuminRenderSystem {
    private static final CachedOrthoProjectionMatrixBuffer MINECRAFT_GUI_PROJECTION =
            new CachedOrthoProjectionMatrixBuffer("booger-font-batch", -1000.0F, 1000.0F, true);

    private static long renderFrameId;

    private LuminRenderSystem() {
    }

    public static void beginRenderFrame() {
        renderFrameId++;
    }

    public static long getRenderFrameId() {
        return renderFrameId;
    }

    public static void applyMinecraftGuiProjection() {
        float width = mc.getWindow().getGuiScaledWidth();
        float height = mc.getWindow().getGuiScaledHeight();
        GpuBufferSlice projection = MINECRAFT_GUI_PROJECTION.getBuffer(width, height);
        RenderSystem.setProjectionMatrix(projection, ProjectionType.ORTHOGRAPHIC);
    }

    public static GpuTextureView resolveColorView() {
        return mc.getMainRenderTarget().getColorTextureView();
    }

    public static GpuTextureView resolveDepthView() {
        return mc.getMainRenderTarget().getDepthTextureView();
    }
}
