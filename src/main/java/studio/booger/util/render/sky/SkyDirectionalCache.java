package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import static org.lwjgl.opengl.GL33C.*;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.*;

final class SkyDirectionalCache implements AutoCloseable {
    static final double STAR_FIELD_HEIGHT = 1080.0;
    private int stars;
    private int lens;

    SkyDirectionalCache() {
        RenderSystem.assertOnRenderThread();
        int framebuffer = SkyGL.genFramebuffer();
        try {
            lens = allocate(512, GL_RGBA32F, false);
            bake(framebuffer, lens, 512, "lens-cache.frag");
            stars = allocate(1024, GL_R11F_G11F_B10F, true);
            bake(framebuffer, stars, 1024, "star-cache.frag");
            bindStars(0);
            glGenerateMipmap(GL_TEXTURE_CUBE_MAP);
        } catch (RuntimeException exception) {
            close();
            throw exception;
        } finally {
            SkyGL.deleteFramebuffer(framebuffer);
        }
    }

    private static int allocate(int size, int format, boolean mipmaps) {
        int texture = SkyGL.genTexture();
        bind(texture, 0);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, mipmaps ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAX_LEVEL, mipmaps ? 10 : 0);
        if (mipmaps && org.lwjgl.opengl.GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
            glTexParameterf(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAX_ANISOTROPY_EXT, Math.min(4.0f, glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT)));
        }
        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, format, size, size, 0, GL_RGBA, GL_FLOAT, 0L);
        }
        return texture;
    }

    private static void bake(int framebuffer, int texture, int size, String fragment) {
        SkyShader shader = new SkyShader("sky/blackhole/fullscreen.vert", "sky/blackhole/" + fragment);
        try {
            SkyGL.bindFramebuffer(framebuffer);
            SkyGL.viewport(0, 0, size, size);
            shader.bind();
            shader.set("iResolution", size, size);
            shader.set("u_StarFieldHeight", STAR_FIELD_HEIGHT);
            shader.set("u_StarPixelAngle", 0.0);
            for (int face = 0; face < 6; face++) {
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, texture, 0);
                if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Incomplete directional sky cache");
                }
                shader.set("u_Face", face);
                glDrawArrays(GL_TRIANGLES, 0, 3);
            }
        } finally {
            shader.close();
        }
    }

    void bindLens(int slot) { bind(lens, slot); }
    void bindStars(int slot) { bind(stars, slot); }

    private static void bind(int texture, int slot) {
        GlStateManager._activeTexture(GL_TEXTURE0 + slot);
        glBindTexture(GL_TEXTURE_CUBE_MAP, texture);
    }

    @Override
    public void close() {
        if (stars != 0) SkyGL.deleteTexture(stars);
        if (lens != 0) SkyGL.deleteTexture(lens);
        stars = lens = 0;
    }
}
