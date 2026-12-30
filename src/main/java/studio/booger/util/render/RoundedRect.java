package studio.booger.util.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import studio.booger.util.render.strinova.PostProcessRenderer;
import studio.booger.util.render.strinova.Shader;
import studio.booger.util.render.strinova.ShaderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.lwjgl.opengl.GL11C;

public final class RoundedRect {

    private static Shader shader;
    private static Shader textureShader;
    private static Shader cornersShader;

    private RoundedRect() {
    }

    public static void fill(GuiGraphics graphics, float x, float y, float width, float height,
                            float radius, int argb) {
        if (width <= 0.0f || height <= 0.0f) return;

        try {
            graphics.renderDeferredElements();
            if (shader == null) shader = new Shader("passthrough.vert", "rounded_rect.frag");

            var window = Minecraft.getInstance().getWindow();
            float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
            float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

            float fx = x * scaleX;
            float fy = y * scaleY;
            float fw = width * scaleX;
            float fh = height * scaleY;
            float clamped = Math.max(0.0f, Math.min(radius, Math.min(width, height) * 0.5f));

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._disableDepthTest();

            shader.bind();

            shader.set("uCenter", fx + fw * 0.5f, window.getHeight() - (fy + fh * 0.5f));
            shader.set("uHalfSize", fw * 0.5f, fh * 0.5f);
            shader.set("uRadius", clamped * scaleX);
            shader.set("uColor",
                    ((argb >> 16) & 0xFF) / 255.0,
                    ((argb >> 8) & 0xFF) / 255.0,
                    (argb & 0xFF) / 255.0,
                    ((argb >>> 24) & 0xFF) / 255.0);

            PostProcessRenderer.renderRect(fx, fy, fw, fh, window.getWidth(), window.getHeight());
            GlStateManager._glUseProgram(0);
            GlStateManager._enableBlend();
        } catch (Throwable ignored) {

            RenderUtil.rect(graphics, x, y, x + width, y + height, argb);
        }
    }

    public static void fillCorners(GuiGraphics graphics, float x, float y, float width, float height,
                                   float radiusTopLeft, float radiusTopRight,
                                   float radiusBottomRight, float radiusBottomLeft, int argb) {
        if (width <= 0.0f || height <= 0.0f) return;

        try {
            graphics.renderDeferredElements();
            if (cornersShader == null) cornersShader = new Shader("passthrough.vert", "rounded_rect_corners.frag");

            var window = Minecraft.getInstance().getWindow();
            float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
            float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

            float fx = x * scaleX;
            float fy = y * scaleY;
            float fw = width * scaleX;
            float fh = height * scaleY;
            float maxRadius = Math.min(width, height) * 0.5f;

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._disableDepthTest();

            cornersShader.bind();

            cornersShader.set("uCenter", fx + fw * 0.5f, window.getHeight() - (fy + fh * 0.5f));
            cornersShader.set("uHalfSize", fw * 0.5f, fh * 0.5f);

            cornersShader.set("uRadii",
                    Math.max(0.0f, Math.min(radiusTopRight, maxRadius)) * scaleX,
                    Math.max(0.0f, Math.min(radiusBottomRight, maxRadius)) * scaleX,
                    Math.max(0.0f, Math.min(radiusTopLeft, maxRadius)) * scaleX,
                    Math.max(0.0f, Math.min(radiusBottomLeft, maxRadius)) * scaleX);
            cornersShader.set("uTint",
                    ((argb >> 16) & 0xFF) / 255.0,
                    ((argb >> 8) & 0xFF) / 255.0,
                    (argb & 0xFF) / 255.0,
                    ((argb >>> 24) & 0xFF) / 255.0);

            PostProcessRenderer.renderRect(fx, fy, fw, fh, window.getWidth(), window.getHeight());
            GlStateManager._glUseProgram(0);
            GlStateManager._enableBlend();
        } catch (Throwable ignored) {
            RenderUtil.rect(graphics, x, y, x + width, y + height, argb);
        }
    }

    public static void texture(GuiGraphics graphics, Identifier texture, float x, float y,
                               float size, float radius) {
        texture(graphics, texture, x, y, size, radius, y, y + size);
    }

    public static void texture(GuiGraphics graphics, Identifier texture, float x, float y,
                               float size, float radius, float clipTop, float clipBottom) {
        if (size <= 0.0f) return;
        float top = Math.max(y, clipTop);
        float bottom = Math.min(y + size, clipBottom);
        if (bottom <= top) return;

        try {
            graphics.renderDeferredElements();
            if (textureShader == null) {
                textureShader = new Shader("passthrough.vert", "rounded_texture.frag");
            }

            int id = ((GlTexture) Minecraft.getInstance().getTextureManager()
                    .getTexture(texture).getTexture()).glId();

            var window = Minecraft.getInstance().getWindow();
            float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
            float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

            float fx = x * scaleX;
            float fy = y * scaleY;
            float fs = size * scaleX;
            float fh = size * scaleY;
            float clamped = Math.max(0.0f, Math.min(radius, size * 0.5f));

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._disableDepthTest();

            textureShader.bind();
            ShaderHelper.bindTexture(id, 0);
            textureShader.set("uTexture", 0);

            textureShader.set("uCenter", fx + fs * 0.5f, window.getHeight() - (fy + fh * 0.5f));
            textureShader.set("uHalfSize", fs * 0.5f, fh * 0.5f);
            textureShader.set("uRadius", clamped * scaleX);

            PostProcessRenderer.renderRect(fx, top * scaleY, fs, (bottom - top) * scaleY,
                    window.getWidth(), window.getHeight());
            GlStateManager._glUseProgram(0);
            GlStateManager._enableBlend();
        } catch (Throwable ignored) {

            int drawn = (int) size;
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, (int) x, (int) y, 0.0F, 0.0F,
                    drawn, drawn, drawn, drawn, drawn, drawn);
        }
    }
}
