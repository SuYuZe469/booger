package studio.booger.util.render.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import static org.lwjgl.opengl.GL32C.*;

final class SkyFramebuffer implements AutoCloseable {
    private static final float[] CLEAR_COLOR = {0, 0, 0, 0};
    private int framebuffer;
    private int texture;
    private int auxiliary;

    SkyFramebuffer(int width, int height) {
        this(width, height, GL_RGBA16F);
    }

    SkyFramebuffer(int width, int height, int format) {
        try {
            framebuffer = SkyGL.genFramebuffer();
            texture = SkyGL.genTexture();
            SkyGL.bindTexture(texture, 0);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
            SkyGL.bindFramebuffer(framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            checkComplete();
            clear();
        } catch (RuntimeException exception) {
            close();
            throw exception;
        }
    }

    int texture() {
        return texture;
    }

    void addAuxiliary(int width, int height) {
        if (auxiliary != 0) throw new IllegalStateException("Sky auxiliary target already exists");
        SkyGL.bindFramebuffer(framebuffer);
        auxiliary = SkyGL.genTexture();
        SkyGL.bindTexture(auxiliary, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, auxiliary, 0);
        glDrawBuffers(new int[]{GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1});
        checkComplete();
        clear();
    }

    int auxiliary() {
        return auxiliary;
    }

    void bind(int width, int height) {
        SkyGL.bindFramebuffer(framebuffer);
        SkyGL.viewport(0, 0, width, height);
    }

    void attachDepth(int depthTexture) {
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        checkComplete();
    }

    void clear() {
        glClearBufferfv(GL_COLOR, 0, CLEAR_COLOR);
        if (auxiliary != 0) glClearBufferfv(GL_COLOR, 1, CLEAR_COLOR);
    }

    private void checkComplete() {
        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (status != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete sky framebuffer: 0x" + Integer.toHexString(status));
        }
    }

    @Override
    public void close() {
        if (framebuffer != 0) SkyGL.deleteFramebuffer(framebuffer);
        if (texture != 0) SkyGL.deleteTexture(texture);
        if (auxiliary != 0) SkyGL.deleteTexture(auxiliary);
        framebuffer = texture = auxiliary = 0;
    }
}
