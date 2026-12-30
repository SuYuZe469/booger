package studio.booger.util.render.strinova;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL32C;
import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11C.GL_FLOAT;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_INT;
import static org.lwjgl.opengl.GL15C.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15C.GL_DYNAMIC_DRAW;
import static org.lwjgl.opengl.GL15C.GL_ELEMENT_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL30C.GL_VERTEX_ARRAY_BINDING;
import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.system.MemoryUtil.memAddress0;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

public final class PostProcessRenderer {
	private static final Mesh MESH = new Mesh();
	private static final Mesh RECT_MESH = new Mesh();
	private static final PoseStack MATRICES = new PoseStack();

	static {
		MESH.begin();
		MESH.quad(MESH.vec2(-1, -1).next(), MESH.vec2(-1, 1).next(), MESH.vec2(1, 1).next(), MESH.vec2(1, -1).next());
		MESH.end();
	}

	private PostProcessRenderer() {
	}

	public static void beginRender() {
		MESH.beginRender(MATRICES);
	}

	public static void render() {
		MESH.render();
	}

	public static void renderRect(float x, float y, float width, float height, float screenWidth, float screenHeight) {
		float x1 = x / screenWidth * 2.0f - 1.0f;
		float x2 = (x + width) / screenWidth * 2.0f - 1.0f;
		float y1 = 1.0f - y / screenHeight * 2.0f;
		float y2 = 1.0f - (y + height) / screenHeight * 2.0f;
		RECT_MESH.begin();
		RECT_MESH.quad(RECT_MESH.vec2(x1, y2).next(), RECT_MESH.vec2(x1, y1).next(), RECT_MESH.vec2(x2, y1).next(), RECT_MESH.vec2(x2, y2).next());
		RECT_MESH.end();
		RECT_MESH.beginRender(MATRICES);
		RECT_MESH.render();
		RECT_MESH.endRender();
	}

	public static void endRender() {
		MESH.endRender();
	}

	private static class Mesh {
		private final int vao;
		private final int vbo;
		private final int ibo;
		private final ByteBuffer vertices;
		private final long verticesPointerStart;
		private final ByteBuffer indices;
		private final long indicesPointer;
		private long verticesPointer;
		private int vertexI;
		private int indicesCount;
		private boolean building;
		private boolean beganRendering;

		private Mesh() {
			int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
			int stride = 8;
			vertices = BufferUtils.createByteBuffer(stride * 3 * 256 * 4);
			verticesPointerStart = memAddress0(vertices);
			indices = BufferUtils.createByteBuffer(3 * 512 * 4);
			indicesPointer = memAddress0(indices);

			vao = GlStateManager._glGenVertexArrays();
			ShaderHelper.bindVertexArray(vao);
			vbo = GlStateManager._glGenBuffers();
			GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
			ibo = GlStateManager._glGenBuffers();
			ShaderHelper.bindIndexBuffer(ibo);
			GlStateManager._enableVertexAttribArray(0);
			GlStateManager._vertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0);
			ShaderHelper.bindVertexArray(previousVao);
		}

		private void begin() {
			verticesPointer = verticesPointerStart;
			vertexI = 0;
			indicesCount = 0;
			building = true;
		}

		private Mesh vec2(double x, double y) {
			long pointer = verticesPointer;
			memPutFloat(pointer, (float) x);
			memPutFloat(pointer + 4, (float) y);
			verticesPointer += 8;
			return this;
		}

		private int next() {
			return vertexI++;
		}

		private void quad(int i1, int i2, int i3, int i4) {
			long pointer = indicesPointer + (long) indicesCount * 4;
			memPutInt(pointer, i1);
			memPutInt(pointer + 4, i2);
			memPutInt(pointer + 8, i3);
			memPutInt(pointer + 12, i3);
			memPutInt(pointer + 16, i4);
			memPutInt(pointer + 20, i1);
			indicesCount += 6;
		}

		private void end() {
			if (indicesCount > 0) {
				int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
				ShaderHelper.bindVertexArray(vao);
				GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
				GlStateManager._glBufferData(GL_ARRAY_BUFFER, vertices.limit((int) (verticesPointer - verticesPointerStart)), GL_DYNAMIC_DRAW);
				ShaderHelper.bindIndexBuffer(ibo);
				GlStateManager._glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices.limit(indicesCount * 4), GL_DYNAMIC_DRAW);
				ShaderHelper.bindVertexArray(previousVao);
			}
			building = false;
		}

		private void beginRender(PoseStack matrices) {
			GlStateManager._disableCull();
			beganRendering = true;
		}

		private void render() {
			if (building) end();
			if (indicesCount > 0) {
				if (!beganRendering) beginRender(MATRICES);
				int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
				ShaderHelper.bindVertexArray(vao);
				GlStateManager._drawElements(GL32C.GL_TRIANGLES, indicesCount, GL_UNSIGNED_INT, 0);
				ShaderHelper.bindVertexArray(previousVao);
			}
		}

		private void endRender() {
			beganRendering = false;
		}

	}
}
