package studio.booger.util.render.shader;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import studio.booger.util.render.strinova.PostProcessRenderer;

import static org.lwjgl.opengl.GL33C.*;

public final class MaskOccupancyCache implements AutoCloseable {
    private final GlTexture[] levels = new GlTexture[4];
    private ShaderProgram reduce;
    private int sourceWidth, sourceHeight;
    private int tileSize;
    private int texture;

    public void update(int mask, int width, int height, int radius) {
        if (width != sourceWidth || height != sourceHeight) {
            releaseTextures();
            sourceWidth = width;
            sourceHeight = height;
        }
        if (reduce == null) reduce = new ShaderProgram("mask_occupancy.fsh");
        reduce.bind();
        reduce.set("DiffuseSampler", 0);
        GlStateManager._activeTexture(GL_TEXTURE0);
        glBindSampler(0, 0);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        int source = mask;
        int w = width, h = height;
        tileSize = 1;
        for (int i = 0; i < levels.length; i++) {
            int nextW = (w + 3) / 4, nextH = (h + 3) / 4;
            if (levels[i] == null) {
                levels[i] = (GlTexture) RenderSystem.getDevice().createTexture(
                        () -> "booger shader mask occupancy", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                        TextureFormat.RGBA8, nextW, nextH, 1, 1);
            }
            GlTexture target = levels[i];
            int fbo = target.getFbo(((GlDevice) RenderSystem.getDevice()).directStateAccess(), null);
            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            GlStateManager._viewport(0, 0, nextW, nextH);
            GlStateManager._bindTexture(source);
            reduce.set("SourceIsMask", i == 0 ? 1 : 0);
            PostProcessRenderer.beginRender();
            try { PostProcessRenderer.render(); } finally { PostProcessRenderer.endRender(); }
            source = target.glId();
            w = nextW;
            h = nextH;
            tileSize *= 4;

            if (tileSize >= radius * 2 + 3) break;
        }
        texture = source;
    }

    public void bind(ShaderProgram program) {
        GlStateManager._activeTexture(GL_TEXTURE2);
        glBindSampler(2, 0);
        GlStateManager._bindTexture(texture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        program.set("MaskOccupancy", 2);
        program.set("MaskTileSize", tileSize);
        GlStateManager._activeTexture(GL_TEXTURE0);
    }

    private void releaseTextures() {
        for (int i = 0; i < levels.length; i++) {
            if (levels[i] != null) levels[i].close();
            levels[i] = null;
        }
        texture = 0;
    }

    @Override public void close() {
        releaseTextures();
        if (reduce != null) reduce.close();
        reduce = null;
        sourceWidth = sourceHeight = 0;
    }
}
