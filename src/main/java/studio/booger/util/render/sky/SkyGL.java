package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlStateManager;

import static org.lwjgl.opengl.GL13C.GL_TEXTURE0;
import static org.lwjgl.opengl.GL15C.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30C.glGenFramebuffers;
import static org.lwjgl.opengl.GL11C.glGenTextures;
import static org.lwjgl.opengl.GL30C.glDeleteFramebuffers;
import static org.lwjgl.opengl.GL11C.glGetInteger;

final class SkyGL {
    private SkyGL() {
    }

    static int genFramebuffer() {
        return glGenFramebuffers();
    }

    static int genTexture() {
        return glGenTextures();
    }

    static void deleteFramebuffer(int id) {
        if (id == 0) return;
        if (glGetInteger(GL_FRAMEBUFFER_BINDING) == id) {

            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, 0);
        }
        glDeleteFramebuffers(id);
    }

    static void deleteTexture(int id) {
        GlStateManager._deleteTexture(id);
    }

    static void bindFramebuffer(int id) {
        GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, id);
    }

    static void bindTexture(int id, int slot) {
        GlStateManager._activeTexture(GL_TEXTURE0 + slot);
        GlStateManager._bindTexture(id);
    }

    static void bindVertexArray(int id) {
        GlStateManager._glBindVertexArray(id);
    }

    static void bindVertexBuffer(int id) {
        GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, id);
    }

    static void useProgram(int id) {
        GlStateManager._glUseProgram(id);
    }

    static void viewport(int x, int y, int width, int height) {
        GlStateManager._viewport(x, y, width, height);
    }

    static void disableScissor() {
        GlStateManager._disableScissorTest();
    }

    static void enableDepth() {
        GlStateManager._enableDepthTest();
    }

    static void disableDepth() {
        GlStateManager._disableDepthTest();
    }

    static void enableBlend() {
        GlStateManager._enableBlend();
    }

    static void disableBlend() {
        GlStateManager._disableBlend();
    }

    static void enableCull() {
        GlStateManager._enableCull();
    }

    static void disableCull() {
        GlStateManager._disableCull();
    }

    static void depthMask(boolean enabled) {
        GlStateManager._depthMask(enabled);
    }

    static void depthFunc(int function) {
        GlStateManager._depthFunc(function);
    }

    static void colorMask(boolean red, boolean green, boolean blue, boolean alpha) {
        GlStateManager._colorMask(red, green, blue, alpha);
    }
}
