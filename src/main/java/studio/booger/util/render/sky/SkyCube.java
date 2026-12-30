package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11C.GL_FLOAT;
import static org.lwjgl.opengl.GL11C.GL_TRIANGLES;
import static org.lwjgl.opengl.GL15C.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15C.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL11C.glDrawArrays;
import static org.lwjgl.opengl.GL15C.glDeleteBuffers;
import static org.lwjgl.opengl.GL30C.glDeleteVertexArrays;

final class SkyCube implements AutoCloseable {
    private final int vao;
    private final int vbo;

    private SkyCube() {
        float[] vertices = {

                -1, -1, -1,  1, -1,  1, -1, -1,  1,
                -1, -1, -1,  1, -1, -1,  1, -1,  1,

                -1,  1, -1, -1,  1,  1,  1,  1,  1,
                -1,  1, -1,  1,  1,  1,  1,  1, -1,

                -1, -1, -1,  1, -1, -1,  1,  1, -1,
                -1, -1, -1,  1,  1, -1, -1,  1, -1,

                -1, -1,  1, -1,  1,  1,  1,  1,  1,
                -1, -1,  1,  1,  1,  1,  1, -1,  1,

                -1, -1, -1, -1, -1,  1, -1,  1,  1,
                -1, -1, -1, -1,  1,  1, -1,  1, -1,

                 1, -1, -1,  1,  1,  1,  1, -1,  1,
                 1, -1, -1,  1,  1, -1,  1,  1,  1
        };
        vao = GlStateManager._glGenVertexArrays();
        vbo = GlStateManager._glGenBuffers();
        SkyGL.bindVertexArray(vao);
        GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
        ByteBuffer data = BufferUtils.createByteBuffer(vertices.length * Float.BYTES);
        data.asFloatBuffer().put(vertices);
        GlStateManager._glBufferData(GL_ARRAY_BUFFER, data, GL_STATIC_DRAW);
        GlStateManager._enableVertexAttribArray(0);
        GlStateManager._vertexAttribPointer(0, 3, GL_FLOAT, false, 3 * Float.BYTES, 0L);
        SkyGL.bindVertexArray(0);
    }

    static SkyCube create() {
        return new SkyCube();
    }

    void bind() {
        SkyGL.bindVertexArray(vao);
    }

    void draw() {
        glDrawArrays(GL_TRIANGLES, 0, 36);
    }

    @Override
    public void close() {
        glDeleteBuffers(vbo);
        glDeleteVertexArrays(vao);
    }
}
