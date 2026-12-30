package studio.booger.util.render;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static studio.booger.util.render.Pipelines.GLOBAL_LINES_DEPTH_PIPELINE;
import static studio.booger.util.render.Pipelines.GLOBAL_LINES_PIPELINE;
import static studio.booger.util.render.Pipelines.GLOBAL_QUADS_DEPTH_PIPELINE;
import static studio.booger.util.render.Pipelines.GLOBAL_QUADS_PIPELINE;
import static studio.booger.util.render.Pipelines.SKY_SHADER_PIPELINE;
import static studio.booger.util.render.Pipelines.WORLD_FONT_PIPELINE;

public class Layers {
    private static final RenderType GLOBAL_QUADS = RenderType.create("global_fill",
            RenderSetup.builder(GLOBAL_QUADS_PIPELINE).createRenderSetup());
    private static final RenderType GLOBAL_QUADS_DEPTH = RenderType.create("global_fill_depth",
            RenderSetup.builder(GLOBAL_QUADS_DEPTH_PIPELINE).createRenderSetup());
    private static final RenderType GLOBAL_LINES = RenderType.create("global_lines",
            RenderSetup.builder(GLOBAL_LINES_PIPELINE).createRenderSetup());
    private static final RenderType GLOBAL_LINES_DEPTH = RenderType.create("global_lines_depth",
            RenderSetup.builder(GLOBAL_LINES_DEPTH_PIPELINE).createRenderSetup());
    private static final RenderType SKY_TEXTURE = RenderType.create("sky_texture",
            RenderSetup.builder(Pipelines.SKY_TEXTURE_PIPELINE)
                    .withTexture("Sampler0", Identifier.fromNamespaceAndPath("booger", "textures/shader.png"))
                    .createRenderSetup());
    private static final RenderType SKY_SHADER = RenderType.create("sky_shader",
            RenderSetup.builder(SKY_SHADER_PIPELINE).createRenderSetup());
    private static final Map<Identifier, RenderType> WORLD_FONT_TYPES = new ConcurrentHashMap<>();
    private static final Map<Identifier, RenderType> PARTICLE_TYPES = new ConcurrentHashMap<>();

    public static RenderType quads() {
        return GLOBAL_QUADS;
    }

    public static RenderType lines() {
        return GLOBAL_LINES;
    }

    public static RenderType quads(boolean depth) {
        return depth ? GLOBAL_QUADS_DEPTH : GLOBAL_QUADS;
    }

    public static RenderType lines(boolean depth) {
        return depth ? GLOBAL_LINES_DEPTH : GLOBAL_LINES;
    }

    public static RenderType skyTexture() {
        return SKY_TEXTURE;
    }

    public static RenderType skyShader() {
        return SKY_SHADER;
    }

    public static RenderType worldFont(Identifier texture) {
        return WORLD_FONT_TYPES.computeIfAbsent(texture, atlas -> RenderType.create(
                "world_font_" + atlas.getNamespace() + "_" + atlas.getPath().replace('/', '_'),
                RenderSetup.builder(WORLD_FONT_PIPELINE)
                        .withTexture("Sampler0", atlas)
                        .createRenderSetup()
        ));
    }

    public static RenderType particle(Identifier texture) {
        return PARTICLE_TYPES.computeIfAbsent(texture, atlas -> RenderType.create(
                "particle_" + atlas.getNamespace() + "_" + atlas.getPath().replace('/', '_'),

                RenderSetup.builder(WORLD_FONT_PIPELINE)
                        .withTexture("Sampler0", atlas)
                        .createRenderSetup()
        ));
    }
}
