package studio.booger.util.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import studio.booger.features.modules.render.AmbienceModule;
import studio.booger.util.render.sky.BlackHoleSkyRenderer;
import studio.booger.util.render.sky.IrisSkyRenderer;
import studio.booger.util.render.sky.PeakSkyRenderer;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.opengl.GL30C.GL_DRAW_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30C.GL_DRAW_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_COMPLETE;
import static org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30C.glCheckFramebufferStatus;

public final class ShaderSkyRenderer {
    private static final BlackHoleSkyRenderer BLACK_HOLE_2 = new BlackHoleSkyRenderer();
    private static final IrisSkyRenderer IRIS = new IrisSkyRenderer();
    private static final PeakSkyRenderer PEAK = new PeakSkyRenderer();
    private static final Matrix4f CURRENT_PROJECTION = new Matrix4f();
    private static final Matrix4f CURRENT_VIEW = new Matrix4f();
    private static Object BLACK_HOLE_LEVEL;

    private ShaderSkyRenderer() {
    }

    private static long lastNanoTime = System.nanoTime();
    private static float accumulatedTime = 0.0f;

    public static void renderShaderCube(AmbienceModule module) {
        render(module, true);
    }

    public static boolean isIrisActive() {
        return IRIS.isActive();
    }

    public static boolean render(AmbienceModule module, boolean shader) {
        if (IRIS.isActive()) {
            return IRIS.renderCube(CURRENT_VIEW, () -> renderCube(module, shader));
        }
        IRIS.close();
        renderCube(module, shader);
        return true;
    }

    public static boolean renderNew(AmbienceModule module, Runnable vanillaSky) {
        PEAK.prepare(module, Minecraft.getInstance().level);
        if (!PEAK.available()) return false;
        try {
            Runnable draw = () -> {
                try {
                    PEAK.render(module, CURRENT_VIEW, CURRENT_PROJECTION, vanillaSky);
                } catch (RuntimeException error) {
                    PEAK.report(error);
                    throw error;
                }
            };
            if (IRIS.isActive()) return IRIS.renderCube(CURRENT_VIEW, draw);
            IRIS.close();
            draw.run();
            return true;
        } catch (RuntimeException error) {
            PEAK.report(error);
            return false;
        }
    }

    public static void cleanupNew() {
        if (RenderSystem.isOnRenderThread()) PEAK.close();
    }

    public static void cleanup() {
        if (RenderSystem.isOnRenderThread()) {
            BLACK_HOLE_2.close();
            PEAK.close();
            IRIS.close();
            BLACK_HOLE_LEVEL = null;
        }
    }

    public static void setProjection(Matrix4f projection) {
        if (projection != null) CURRENT_PROJECTION.set(projection);
    }

    public static void setViewProjection(Matrix4f view, Matrix4f projection) {
        PEAK.prepare(AmbienceModule.INSTANCE, Minecraft.getInstance().level);
        if (view != null) CURRENT_VIEW.set(view);
        if (projection != null) CURRENT_PROJECTION.set(projection);
    }

    public static boolean renderBlackHole2(AmbienceModule module, Matrix4f view, Matrix4f projection) {
        if (module == null || module.shaderSpeed == null || module.blackHole2Budget == null) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != BLACK_HOLE_LEVEL) {
            BLACK_HOLE_2.resetHistory();
            BLACK_HOLE_LEVEL = minecraft.level;
        }
        if (minecraft.getMainRenderTarget() == null || minecraft.level == null) return false;
        if (!(minecraft.getMainRenderTarget().getColorTexture() instanceof GlTexture colorTexture)) return false;
        if (!(RenderSystem.getDevice() instanceof GlDevice device)) return false;

        GlTexture depthTextureObject = minecraft.getMainRenderTarget().getDepthTexture() instanceof GlTexture texture
                ? texture : null;
        if (IRIS.isActive()) {
            return IRIS.renderBlackHole(BLACK_HOLE_2,
                    minecraft.getMainRenderTarget().width, minecraft.getMainRenderTarget().height,
                    depthTextureObject == null ? 0 : depthTextureObject.glId(),
                    new Matrix4f(view == null ? CURRENT_VIEW : view).setTranslation(0, 0, 0),
                    new Matrix4f(projection == null ? CURRENT_PROJECTION : projection),
                    module.shaderSpeed.getValue(), module.blackHole2Budget.getValue());
        }

        int destinationFramebuffer = colorTexture.getFbo(device.directStateAccess(), depthTextureObject);
        if (destinationFramebuffer <= 0) return false;
        int depthTexture = depthTextureObject == null ? 0 : depthTextureObject.glId();

        int previousDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        try {
            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, destinationFramebuffer);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return false;
            return BLACK_HOLE_2.render(
                    minecraft.getMainRenderTarget().width,
                    minecraft.getMainRenderTarget().height,
                    depthTexture,
                    new Matrix4f(view == null ? CURRENT_VIEW : view).setTranslation(0.0f, 0.0f, 0.0f),
                    new Matrix4f(projection == null ? CURRENT_PROJECTION : projection),
                    module.shaderSpeed.getValue(),
                    module.blackHole2Budget.getValue(),
                    true
            );
        } finally {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previousDraw);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, previousRead);
        }
    }

    private static void renderCube(AmbienceModule module, boolean shader) {
        int base = module.skyColor.getValue().getRGB();
        Minecraft minecraft = Minecraft.getInstance();
        float time = minecraft.level == null ? 0.0f
                : (float) (minecraft.level.getGameTime() * 0.02);

        long now = System.nanoTime();
        float dt = (now - lastNanoTime) / 1_000_000_000.0f;
        lastNanoTime = now;
        if (dt > 0.1f) dt = 0.1f;
        if (dt < 0.0f) dt = 0.0f;

        float speed = (module.shaderSpeed != null && module.shaderSpeed.getValue() != null)
                ? module.shaderSpeed.getValue() : 1.0f;
        accumulatedTime += dt * speed;

        float renderTime = accumulatedTime;

        AmbienceModule.ShaderStyle style = (module.shaderStyle != null) ? module.shaderStyle.getValue() : null;
        float modeIndex = (style != null) ? (float) style.ordinal() : 0.0f;
        boolean texture = !shader;
        boolean procedural = shader;

        if (style == AmbienceModule.ShaderStyle.BLACKHOLE2) {
            modeIndex = AmbienceModule.ShaderStyle.BLACKHOLE.ordinal();
        }

        PoseStack stack = new PoseStack();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                procedural ? DefaultVertexFormat.POSITION_TEX_COLOR : texture
                        ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);

        for (int face = 0; face < 6; face++) {
            stack.pushPose();
            switch (face) {
                case 1 -> stack.mulPose(Axis.XP.rotationDegrees(90.0f));
                case 2 -> {
                    stack.mulPose(Axis.XP.rotationDegrees(-90.0f));
                    stack.mulPose(Axis.YP.rotationDegrees(180.0f));
                }
                case 3 -> stack.mulPose(Axis.XP.rotationDegrees(180.0f));
                case 4 -> {
                    stack.mulPose(Axis.ZP.rotationDegrees(90.0f));
                    stack.mulPose(Axis.YP.rotationDegrees(-90.0f));
                }
                case 5 -> {
                    stack.mulPose(Axis.ZP.rotationDegrees(-90.0f));
                    stack.mulPose(Axis.YP.rotationDegrees(90.0f));
                }
            }
            Matrix4f pose = stack.last().pose();
            int color = faceColor(base, face, time, shader);
            if (procedural) {

                textureVertex(buffer, pose, -100.0f, -100.0f, -100.0f, renderTime, modeIndex, 0xFFFFFFFF);
                textureVertex(buffer, pose, -100.0f, -100.0f, 100.0f, renderTime, modeIndex, 0xFFFFFFFF);
                textureVertex(buffer, pose, 100.0f, -100.0f, 100.0f, renderTime, modeIndex, 0xFFFFFFFF);
                textureVertex(buffer, pose, 100.0f, -100.0f, -100.0f, renderTime, modeIndex, 0xFFFFFFFF);
            } else if (texture) {
                textureVertex(buffer, pose, -100.0f, -100.0f, -100.0f, 0.0f, 0.0f, color);
                textureVertex(buffer, pose, -100.0f, -100.0f, 100.0f, 0.0f, 1.0f, color);
                textureVertex(buffer, pose, 100.0f, -100.0f, 100.0f, 1.0f, 1.0f, color);
                textureVertex(buffer, pose, 100.0f, -100.0f, -100.0f, 1.0f, 0.0f, color);
            } else {
                vertex(buffer, pose, -100.0f, -100.0f, -100.0f, color);
                vertex(buffer, pose, -100.0f, -100.0f, 100.0f, color);
                vertex(buffer, pose, 100.0f, -100.0f, 100.0f, color);
                vertex(buffer, pose, 100.0f, -100.0f, -100.0f, color);
            }
            stack.popPose();
        }
        (procedural ? Layers.skyShader() : texture ? Layers.skyTexture() : Layers.quads())
                .draw(buffer.buildOrThrow());
    }

    private static void vertex(BufferBuilder buffer, Matrix4f pose, float x, float y, float z, int color) {
        buffer.addVertex(pose, x, y, z).setColor(color);
    }

    private static void textureVertex(BufferBuilder buffer, Matrix4f pose, float x, float y, float z,
                                      float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setUv(u, v).setColor(color);
    }

    private static int faceColor(int argb, int face, float time, boolean shader) {
        float factor = shader
                ? 0.72f + 0.28f * (float) Math.sin(time + face * 0.9f)
                : 0.78f + 0.07f * (face % 3);
        int r = clamp(((argb >> 16) & 255) * factor);
        int g = clamp(((argb >> 8) & 255) * (shader ? factor * 0.9f + 0.1f : factor));
        int b = clamp((argb & 255) * (shader ? 1.05f : 1.0f));
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int clamp(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }
}
