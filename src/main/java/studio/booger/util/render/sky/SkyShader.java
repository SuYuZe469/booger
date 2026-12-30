package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.lwjgl.opengl.GL11C.GL_FALSE;
import static org.lwjgl.opengl.GL20C.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20C.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20C.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20C.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20C.glGetShaderInfoLog;
import static org.lwjgl.opengl.GL20C.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20C.glGetUniformLocation;
import static org.lwjgl.opengl.GL20C.glUniform1f;
import static org.lwjgl.opengl.GL20C.glUniform2f;
import static org.lwjgl.opengl.GL20C.glUniformMatrix4fv;

final class SkyShader implements AutoCloseable {
    private static final Pattern INCLUDE = Pattern.compile("\\s*#include\\s+\"([a-zA-Z0-9_./-]+)\"\\s*");
    private static final int MAX_LENGTH = 4 * 1024 * 1024;
    private static final int MAX_DEPTH = 24;
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    static SkyShader BOUND;

    private final int id;
    private final Map<String, Integer> uniforms = new HashMap<>();

    SkyShader(String vertexPath, String fragmentPath) {
        int vertex = compile(GL_VERTEX_SHADER, vertexPath);
        int fragment = compile(GL_FRAGMENT_SHADER, fragmentPath);
        int program = GlStateManager.glCreateProgram();
        try {
            GlStateManager.glAttachShader(program, vertex);
            GlStateManager.glAttachShader(program, fragment);
            GlStateManager.glLinkProgram(program);
            if (GlStateManager.glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException("Failed to link sky shader (" + vertexPath + ", " + fragmentPath + "): "
                        + glGetProgramInfoLog(program, 8192));
            }
            id = program;
        } catch (RuntimeException exception) {
            GlStateManager.glDeleteProgram(program);
            throw exception;
        } finally {
            GlStateManager.glDeleteShader(vertex);
            GlStateManager.glDeleteShader(fragment);
        }
    }

    private static int compile(int type, String path) {
        int shader = GlStateManager.glCreateShader(type);
        try {
            GlStateManager.glShaderSource(shader, load(path));
            GlStateManager.glCompileShader(shader);
            if (GlStateManager.glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
                throw new IllegalStateException("Failed to compile sky shader (" + path + "): "
                        + glGetShaderInfoLog(shader, 8192));
            }
            return shader;
        } catch (RuntimeException exception) {
            GlStateManager.glDeleteShader(shader);
            throw exception;
        }
    }

    private static String load(String path) {
        StringBuilder source = new StringBuilder();
        expand(path, new ArrayDeque<>(), source);
        return source.toString();
    }

    private static void expand(String path, Deque<String> stack, StringBuilder result) {
        if (path.startsWith("/") || path.contains("..") || path.contains(":")) {
            throw new IllegalArgumentException("Invalid sky shader path: " + path);
        }
        if (stack.size() >= MAX_DEPTH || stack.contains(path)) {
            throw new IllegalStateException("Recursive sky shader include: " + stack + " -> " + path);
        }
        stack.push(path);
        String text;
        Identifier identifier = Identifier.fromNamespaceAndPath("booger", "shaders/" + path);
        try (InputStream stream = Minecraft.getInstance().getResourceManager().getResource(identifier)
                .orElseThrow(() -> new IllegalStateException("Missing sky shader resource " + identifier)).open()) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read sky shader '" + path + "'", exception);
        }
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String directory = path.substring(0, path.lastIndexOf('/') + 1);
        int lineNumber = 0;
        for (String line : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            lineNumber++;
            Matcher include = INCLUDE.matcher(line);
            if (include.matches()) {
                append(result, "#line 1\n");
                expand(directory + include.group(1), stack, result);
                append(result, "#line " + (lineNumber + 1) + "\n");
            } else {
                append(result, line + '\n');
            }
        }
        stack.pop();
    }

    private static void append(StringBuilder result, String text) {
        if ((long) result.length() + text.length() > MAX_LENGTH) {
            throw new IllegalStateException("Expanded sky shader source exceeds " + MAX_LENGTH + " characters");
        }
        result.append(text);
    }

    void bind() {
        GlStateManager._glUseProgram(id);
        BOUND = this;
    }

    void set(String name, boolean value) {
        set(name, value ? 1 : 0);
    }

    void set(String name, int value) {
        GlStateManager._glUniform1i(uniform(name), value);
    }

    void set(String name, double value) {
        glUniform1f(uniform(name), (float) value);
    }

    void set(String name, double x, double y) {
        glUniform2f(uniform(name), (float) x, (float) y);
    }

    void set(String name, double x, double y, double z) {
        org.lwjgl.opengl.GL20C.glUniform3f(uniform(name), (float) x, (float) y, (float) z);
    }

    void set(String name, double x, double y, double z, double w) {
        org.lwjgl.opengl.GL20C.glUniform4f(uniform(name), (float) x, (float) y, (float) z, (float) w);
    }

    void set(String name, Matrix4f matrix) {
        matrix.get(MATRIX);
        glUniformMatrix4fv(uniform(name), false, MATRIX);
    }

    private int uniform(String name) {
        return uniforms.computeIfAbsent(name, key -> glGetUniformLocation(id, key));
    }

    @Override
    public void close() {
        if (BOUND == this) {
            SkyGL.useProgram(0);
            BOUND = null;
        }
        GlStateManager.glDeleteProgram(id);
        uniforms.clear();
    }

    void destroy() {
        close();
    }
}
