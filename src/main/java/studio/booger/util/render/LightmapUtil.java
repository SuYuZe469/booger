package studio.booger.util.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.OptionalInt;

public final class LightmapUtil {
    private static MappableRingBuffer lightmapUbo;
    private static GpuTextureView lightmapTextureView;

    private LightmapUtil() {
    }

    public static void setLightmap(MappableRingBuffer ubo, GpuTextureView textureView) {
        lightmapUbo = ubo;
        lightmapTextureView = textureView;
    }

    public static boolean isAvailable() {
        return lightmapUbo != null && lightmapTextureView != null;
    }

    public static void writeFullbright(Color color) {
        if (!isAvailable()) return;
        MappableRingBuffer ubo = lightmapUbo;
        GpuTextureView textureView = lightmapTextureView;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(ubo.currentBuffer(), false, true)) {
            Std140Builder builder = Std140Builder.intoBuffer(view.data());
            builder.putFloat(1.0f);
            builder.putFloat(0.0f);
            builder.putFloat(0.0f);
            builder.putFloat(0.0f);
            builder.putFloat(0.0f);
            builder.putFloat(0.0f);
            builder.putFloat(1.0f);
            builder.putVec3(new Vector3f(0.0f, 0.0f, 0.0f));
            builder.putVec3(new Vector3f(
                    color.getRed() / 255.0f,
                    color.getGreen() / 255.0f,
                    color.getBlue() / 255.0f
            ));
        }

        try (var pass = encoder.createRenderPass(() -> "booger_fullbright_lightmap", textureView, OptionalInt.empty())) {
            pass.setPipeline(RenderPipelines.LIGHTMAP);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("LightmapInfo", ubo.currentBuffer());
            pass.draw(0, 3);
        }
        ubo.rotate();
    }
}
