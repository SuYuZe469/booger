package studio.booger.util.render.strinova;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.BufferUtils;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL20C.glDeleteProgram;
import static org.lwjgl.opengl.GL20C.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20C.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20C.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20C.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20C.glGetProgrami;
import static org.lwjgl.opengl.GL20C.glUniform1f;
import static org.lwjgl.opengl.GL20C.glUniform2f;
import static org.lwjgl.opengl.GL20C.glUniform4f;

public class Shader {
	private static final FloatBuffer MAT = BufferUtils.createFloatBuffer(16);
	private final int id;

	public Shader(String vertPath, String fragPath) {
		int vert = GlStateManager.glCreateShader(GL_VERTEX_SHADER);
		int frag = GlStateManager.glCreateShader(GL_FRAGMENT_SHADER);
		int program = 0;
		try {
			GlStateManager.glShaderSource(vert, read(vertPath));
			ShaderHelper.compileShader(vert);

			GlStateManager.glShaderSource(frag, read(fragPath));
			ShaderHelper.compileShader(frag);

			program = GlStateManager.glCreateProgram();
			ShaderHelper.linkProgram(program, vert, frag);
			id = program;
		} catch (RuntimeException e) {
			if (program != 0) glDeleteProgram(program);
			throw new IllegalStateException("Failed to create shader program: " + vertPath + " + " + fragPath, e);
		} finally {
			GlStateManager.glDeleteShader(vert);
			GlStateManager.glDeleteShader(frag);
		}
	}

	private String read(String path) {
		try {
			Identifier id = Identifier.fromNamespaceAndPath("booger", "shaders/strinova/" + path);
			String source = new String(Minecraft.getInstance().getResourceManager().getResource(id).orElseThrow().open().readAllBytes(), StandardCharsets.UTF_8);
			return sanitizeSource(source);
		} catch (IOException e) {
			throw new IllegalStateException("Shader not found: " + path, e);
		}
	}

	private static String sanitizeSource(String source) {
		if (source == null || source.isBlank()) return "#version 120\n";
		String text = source.startsWith("\uFEFF") ? source.substring(1) : source;
		text = text.replace("\r\n", "\n").replace('\r', '\n');
		if (text.startsWith("#version")) return text;

		int version = text.indexOf("#version");
		if (version >= 0) {
			int lineEnd = text.indexOf('\n', version);
			String versionLine = lineEnd >= 0 ? text.substring(version, lineEnd).trim() : text.substring(version).trim();
			String before = text.substring(0, version).trim();
			String after = lineEnd >= 0 ? text.substring(lineEnd + 1) : "";
			StringBuilder fixed = new StringBuilder(versionLine).append('\n');
			if (!before.isBlank()) fixed.append(before).append('\n');
			fixed.append(after);
			return fixed.toString();
		}

		return "#version 120\n" + text;
	}

	public void bind() {
		GlStateManager._glUseProgram(id);
	}

	public int id() {
		return id;
	}

	public String debugInfo(String... uniforms) {
		StringBuilder builder = new StringBuilder();
		builder.append("program=").append(id)
			.append(",link=").append(glGetProgrami(id, GL_LINK_STATUS))
			.append(",info='").append(glGetProgramInfoLog(id, 512).replace('\n', ' ').replace('\r', ' ')).append('\'');
		for (String uniform : uniforms) {
			builder.append(',').append(uniform).append('=').append(ShaderHelper.getUniformLocation(id, uniform));
		}
		return builder.toString();
	}

	public void set(String name, int value) {
		GlStateManager._glUniform1i(ShaderHelper.getUniformLocation(id, name), value);
	}

	public void set(String name, double value) {
		glUniform1f(ShaderHelper.getUniformLocation(id, name), (float) value);
	}

	public void set(String name, double v1, double v2) {
		glUniform2f(ShaderHelper.getUniformLocation(id, name), (float) v1, (float) v2);
	}

	public void set(String name, double v1, double v2, double v3, double v4) {
		glUniform4f(ShaderHelper.getUniformLocation(id, name), (float) v1, (float) v2, (float) v3, (float) v4);
	}

	public void setDefaults() {
		int projLoc = ShaderHelper.getUniformLocation(id, "u_Proj");
		int modelLoc = ShaderHelper.getUniformLocation(id, "u_ModelView");
		new org.joml.Matrix4f().get(MAT);
		org.lwjgl.opengl.GL20C.glUniformMatrix4fv(projLoc, false, MAT);
		RenderSystem.getModelViewMatrix().get(MAT);
		org.lwjgl.opengl.GL20C.glUniformMatrix4fv(modelLoc, false, MAT);
	}
}
