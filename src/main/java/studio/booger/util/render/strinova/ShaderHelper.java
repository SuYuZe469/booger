package studio.booger.util.render.strinova;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11C.GL_UNPACK_ROW_LENGTH;
import static org.lwjgl.opengl.GL13C.GL_TEXTURE0;
import static org.lwjgl.opengl.GL15C.GL_ELEMENT_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL20C.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20C.GL_FALSE;
import static org.lwjgl.opengl.GL20C.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20C.glBindAttribLocation;
import static org.lwjgl.opengl.GL20C.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20C.glGetProgrami;
import static org.lwjgl.opengl.GL20C.glUniform1f;
import static org.lwjgl.opengl.GL20C.glUniform2f;

public final class ShaderHelper {
	public static int currentIbo;
	private static int previousIbo;

	private ShaderHelper() {
	}

	public static void bindVertexArray(int vao) {
		GlStateManager._glBindVertexArray(vao);
	}

	public static void bindIndexBuffer(int ibo) {
		if (ibo != 0) previousIbo = currentIbo;
		GlStateManager._glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo != 0 ? ibo : previousIbo);
	}

	public static void compileShader(int shader) {
		GlStateManager.glCompileShader(shader);
		if (GlStateManager.glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
			throw new IllegalStateException(GlStateManager.glGetShaderInfoLog(shader, 4096));
		}
	}

	public static void linkProgram(int program, int vert, int frag) {
		GlStateManager.glAttachShader(program, vert);
		GlStateManager.glAttachShader(program, frag);
		glBindAttribLocation(program, 0, "pos");
		GlStateManager.glLinkProgram(program);
		if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
			throw new IllegalStateException(glGetProgramInfoLog(program, 4096));
		}
	}

	public static int getUniformLocation(int program, String name) {
		return GlStateManager._glGetUniformLocation(program, name);
	}

	public static void uniformFloat(int loc, float value) {
		glUniform1f(loc, value);
	}

	public static void uniformFloat2(int loc, float v1, float v2) {
		glUniform2f(loc, v1, v2);
	}

	public static void defaultPixelStore() {
		GlStateManager._pixelStore(GL_UNPACK_ROW_LENGTH, 0);
		GlStateManager._pixelStore(GL_UNPACK_ALIGNMENT, 4);
	}

	public static void textureImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, ByteBuffer pixels) {
		org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels);
	}

	public static void bindTexture(Identifier id) {
		if (Minecraft.getInstance().getTextureManager().getTexture(id).getTexture() instanceof com.mojang.blaze3d.opengl.GlTexture glTexture) {
			bindTexture(glTexture.glId(), 0);
		}
	}

	public static void bindTexture(int texture, int slot) {
		GlStateManager._activeTexture(GL_TEXTURE0 + slot);
		GlStateManager._bindTexture(texture);
	}

	public static void bindTexture(int texture) {
		bindTexture(texture, 0);
	}

	public static void bindTexture2D(int texture) {
		GlStateManager._bindTexture(texture);
	}

	public static int textureTarget() {
		return GL_TEXTURE_2D;
	}
}
