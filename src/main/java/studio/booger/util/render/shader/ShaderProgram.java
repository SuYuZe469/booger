package studio.booger.util.render.shader;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.opengl.GL20C;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class ShaderProgram implements AutoCloseable {
    private static final String FULL_SCREEN_VERTEX = """
            #version 150

            in vec2 pos;
            out vec2 texCoord;
            out vec2 oneTexel;
            uniform vec2 InSize;

            void main() {
                gl_Position = vec4(pos, 0.0, 1.0);
                texCoord = (pos + 1.0) * 0.5;
                oneTexel = 1.0 / max(InSize, vec2(1.0));
            }
            """;

    private final int id;
    private final Map<String, Integer> uniforms = new HashMap<>();

    public ShaderProgram(String fragmentPath) {
        int vertex = GlStateManager.glCreateShader(GL20C.GL_VERTEX_SHADER);
        int fragment = GlStateManager.glCreateShader(GL20C.GL_FRAGMENT_SHADER);
        int program = 0;
        try {
            GlStateManager.glShaderSource(vertex, FULL_SCREEN_VERTEX);
            compile(vertex, "full-screen vertex shader");

            GlStateManager.glShaderSource(fragment, read(fragmentPath));
            compile(fragment, fragmentPath);

            program = GlStateManager.glCreateProgram();
            GlStateManager.glAttachShader(program, vertex);
            GlStateManager.glAttachShader(program, fragment);
            GL20C.glBindAttribLocation(program, 0, "pos");
            GlStateManager.glLinkProgram(program);
            if (GlStateManager.glGetProgrami(program, GL20C.GL_LINK_STATUS) == GL20C.GL_FALSE) {
                throw new IllegalStateException(GlStateManager.glGetProgramInfoLog(program, 8192));
            }
            id = program;
        } catch (RuntimeException exception) {
            if (program != 0) {
                GlStateManager.glDeleteProgram(program);
            }
            throw new IllegalStateException("Failed to create Earthhack shader program " + fragmentPath, exception);
        } finally {
            GlStateManager.glDeleteShader(vertex);
            GlStateManager.glDeleteShader(fragment);
        }
    }

    public void bind() {
        GlStateManager._glUseProgram(id);
    }

    public int id() {
        return id;
    }

    public void set(String name, int value) {
        int location = uniform(name);
        if (location >= 0) {
            GlStateManager._glUniform1i(location, value);
        }
    }

    public void set(String name, float value) {
        int location = uniform(name);
        if (location >= 0) {
            GL20C.glUniform1f(location, value);
        }
    }

    public void set(String name, float x, float y) {
        int location = uniform(name);
        if (location >= 0) {
            GL20C.glUniform2f(location, x, y);
        }
    }

    public void set(String name, float x, float y, float z) {
        int location = uniform(name);
        if (location >= 0) {
            GL20C.glUniform3f(location, x, y, z);
        }
    }

    public void set(String name, float x, float y, float z, float w) {
        int location = uniform(name);
        if (location >= 0) {
            GL20C.glUniform4f(location, x, y, z, w);
        }
    }

    @Override
    public void close() {
        GlStateManager.glDeleteProgram(id);
        uniforms.clear();
    }

    private int uniform(String name) {
        return uniforms.computeIfAbsent(name, key -> GlStateManager._glGetUniformLocation(id, key));
    }

    private static void compile(int shader, String name) {
        GlStateManager.glCompileShader(shader);
        if (GlStateManager.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == GL20C.GL_FALSE) {
            throw new IllegalStateException(name + ": " + GlStateManager.glGetShaderInfoLog(shader, 8192));
        }
    }

    private static String read(String path) {
        Identifier identifier = Identifier.fromNamespaceAndPath("booger", "shaders/earthhack/" + path);
        try (InputStream stream = Minecraft.getInstance().getResourceManager()
                .getResource(identifier)
                .orElseThrow(() -> new IllegalStateException("Missing shader resource " + identifier))
                .open()) {
            String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            source = source.startsWith("\uFEFF") ? source.substring(1) : source;
            source = EntityShaderSource.optimizeOutlineSampling(path, source);
            return !"glow.fsh".equals(path) && source.contains("uniform int quality;")
                    ? EntityShaderSource.skipEmptyTiles(source) : source;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read shader resource " + identifier, exception);
        }
    }

}
