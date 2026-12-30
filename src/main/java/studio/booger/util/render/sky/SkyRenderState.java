package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlStateManager;
import static org.lwjgl.opengl.GL33C.*;

final class SkyRenderState implements AutoCloseable {
    private final int drawFramebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
    private final int readFramebuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
    private final int program = glGetInteger(GL_CURRENT_PROGRAM);
    private final int vertexArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
    private final int arrayBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
    private final int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
    private final int[] textures = new int[5];
    private final int[] cubes = new int[5];
    private final int[] samplers = new int[5];
    private final boolean seamless = glIsEnabled(GL_TEXTURE_CUBE_MAP_SEAMLESS);
    private final int[] viewport = new int[4];
    private final boolean depth = glIsEnabled(GL_DEPTH_TEST);
    private final boolean depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
    private final int depthFunction = glGetInteger(GL_DEPTH_FUNC);
    private final boolean blend = glIsEnabled(GL_BLEND);
    private final int blendSrcRgb = glGetInteger(GL_BLEND_SRC_RGB);
    private final int blendDstRgb = glGetInteger(GL_BLEND_DST_RGB);
    private final int blendSrcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
    private final int blendDstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
    private final boolean cull = glIsEnabled(GL_CULL_FACE);
    private final boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
    private final int[] colorMask = new int[4];
    private final SkyShader boundShader = SkyShader.BOUND;

    SkyRenderState() {
        glGetIntegerv(GL_VIEWPORT, viewport);
        glGetIntegerv(GL_COLOR_WRITEMASK, colorMask);
        for (int slot = 0; slot < textures.length; slot++) {
            GlStateManager._activeTexture(GL_TEXTURE0 + slot);
            textures[slot] = glGetInteger(GL_TEXTURE_BINDING_2D);
            cubes[slot] = glGetInteger(GL_TEXTURE_BINDING_CUBE_MAP);
            samplers[slot] = glGetInteger(GL_SAMPLER_BINDING);
            glBindSampler(slot, 0);
        }
        GlStateManager._activeTexture(activeTexture);
    }

    void bindDestination() {
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFramebuffer);
        SkyGL.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    @Override
    public void close() {
        bindDestination();
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, readFramebuffer);
        SkyGL.bindVertexArray(vertexArray);
        SkyGL.bindVertexBuffer(arrayBuffer);
        SkyGL.useProgram(program);
        SkyShader.BOUND = boundShader;
        for (int slot = 0; slot < textures.length; slot++) {
            GlStateManager._activeTexture(GL_TEXTURE0 + slot);
            GlStateManager._bindTexture(textures[slot]);
            glBindTexture(GL_TEXTURE_CUBE_MAP, cubes[slot]);
            glBindSampler(slot, samplers[slot]);
        }
        GlStateManager._activeTexture(activeTexture);
        if (seamless) glEnable(GL_TEXTURE_CUBE_MAP_SEAMLESS); else glDisable(GL_TEXTURE_CUBE_MAP_SEAMLESS);
        SkyGL.depthMask(depthMask);
        SkyGL.depthFunc(depthFunction);
        if (depth) SkyGL.enableDepth(); else SkyGL.disableDepth();
        GlStateManager._blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        if (blend) SkyGL.enableBlend(); else SkyGL.disableBlend();
        if (cull) SkyGL.enableCull(); else SkyGL.disableCull();
        if (scissor) GlStateManager._enableScissorTest(); else SkyGL.disableScissor();
        SkyGL.colorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
    }
}
