package studio.booger.util.render.sky;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.Booger;
import studio.booger.features.modules.render.AmbienceModule;
import studio.booger.features.modules.render.AmbienceModule.NewSkyStyle;
import studio.booger.util.render.IrisHandShaderCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL33C.*;

public final class PeakSkyRenderer implements AutoCloseable {
    private static TextureTarget capturingTarget;
    private final Map<String, SkyShader> programs = new HashMap<>();
    private TextureTarget source;
    private SkyFramebuffer first;
    private SkyFramebuffer second;
    private int width, height, vao, panorama;
    private NewSkyStyle selected;
    private Object level;
    private boolean failed;
    private long lastNanos;
    private double animationTime, realTime;

    public void prepare(AmbienceModule module, Object currentLevel) {
        NewSkyStyle next = module != null && module.isEnabled() && module.isNewSkySelected()
                ? module.newSkyStyle.getValue() : null;
        if (next != selected || currentLevel != level) {
            close();
            selected = next;
            level = currentLevel;
        }
    }

    public boolean available() { return selected != null && !failed; }

    public static TextureTarget captureTarget() { return capturingTarget; }

    public void report(RuntimeException error) {
        if (!failed) Booger.LOGGER.error("Could not render Ambience New/{}; using vanilla sky", selected, error);
        closeResources();
        failed = true;
    }

    public void render(AmbienceModule module, Matrix4f view, Matrix4f projection, Runnable vanillaSky) {
        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        var outputColor = RenderSystem.outputColorTextureOverride;
        var outputDepth = RenderSystem.outputDepthTextureOverride;
        GlTexture color = (GlTexture) (outputColor == null ? main.getColorTexture() : outputColor.texture());
        GlTexture depth = (GlTexture) (outputDepth == null ? main.getDepthTexture() : outputDepth.texture());
        if (color == null || main.width < 1 || main.height < 1) throw new IllegalStateException("No sky output target");

        try (SkyRenderState ignored = new SkyRenderState()) {
            int destination = color.getFbo(((GlDevice) RenderSystem.getDevice()).directStateAccess(), depth);
            int w = main.width, h = main.height;
            if (vao == 0) vao = glGenVertexArrays();
            updateTime(module.newSkySpeed.getValue());
            if (selected == NewSkyStyle.Nebula) {
                SkyShader shader = program("nebula");
                if (panorama == 0) loadPanorama();
                bindDestination(destination, w, h);
                shader.bind();
                SkyGL.bindTexture(panorama, 0);
                shader.set("Panorama", 0);
                shader.set("InverseProjection", new Matrix4f(projection).invert());
                shader.set("InverseView", new Matrix4f(view).setTranslation(0, 0, 0).invert());
                shader.set("Brightness", (double) module.nebulaBrightness.getValue());
                shader.set("Rotation", Math.toRadians(module.nebulaRotation.getValue()));
                draw();
                return;
            }

            ensureTargets(w, h);

            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                    source.getColorTexture(), 0xFF000000, source.getDepthTexture(), 1.0);
            TextureTarget previousCapture = capturingTarget;
            try (var pause = IrisHandShaderCompat.pauseShaderOverrides()) {
                capturingTarget = source;
                RenderSystem.outputColorTextureOverride = source.getColorTextureView();
                RenderSystem.outputDepthTextureOverride = source.getDepthTextureView();
                vanillaSky.run();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not isolate sky capture", error);
            } finally {
                capturingTarget = previousCapture;
                RenderSystem.outputColorTextureOverride = outputColor;
                RenderSystem.outputDepthTextureOverride = outputDepth;
            }

            String name = switch (selected) {
                case Cine -> "cine";
                case Aurora -> "aurora";
                case BlackHole -> "black_hole";
                case Dusk -> "dusk_sky";
                case Local -> "local";
                default -> throw new IllegalStateException("Unexpected sky mode " + selected);
            };
            SkyShader shader = program(name);
            first.bind(w, h);
            configureDraw();
            shader.bind();
            SkyGL.bindTexture(((GlTexture) source.getColorTexture()).glId(), 0);
            glBindSampler(0, 0);
            setup(shader, module, view, projection, w, h);
            draw();

            if (selected == NewSkyStyle.Cine || selected == NewSkyStyle.Aurora || selected == NewSkyStyle.Local) {
                if (second == null) second = new SkyFramebuffer(w, h, GL_RGBA8);
                blur("bloom_blur_h", first, second, 8);
                blur("bloom_blur_v", second, first, 8);
                blur("bloom_blur_h", first, second, 4);
                blur("bloom_blur_v", second, first, 4);
            }
            bindDestination(destination, w, h);
            SkyShader copy = program("copy");
            copy.bind();
            copy.set("DiffuseSampler", 0);
            SkyGL.bindTexture(first.texture(), 0);
            draw();
        }
    }

    private void setup(SkyShader shader, AmbienceModule module, Matrix4f view, Matrix4f projection, int w, int h) {
        Color tint = module.newSkyColor.getValue();
        Color background = module.newSkyBackground.getValue();
        double r = tint.getRed() / 255.0, g = tint.getGreen() / 255.0, b = tint.getBlue() / 255.0;
        double alpha = tint.getAlpha() / 255.0;
        Matrix4f inverse = new Matrix4f(view).setTranslation(0, 0, 0).invert();
        Vector3f forward = inverse.transformDirection(new Vector3f(0, 0, -1)).normalize();
        Vector3f up = inverse.transformDirection(new Vector3f(0, 1, 0)).normalize();
        Vector3f left = inverse.transformDirection(new Vector3f(-1, 0, 0)).normalize();
        shader.set("DiffuseSampler", 0);
        shader.set("u_Resolution", w, h);
        shader.set("resolution", w, h);
        shader.set("u_Time", animationTime);
        shader.set("time", animationTime);
        shader.set("u_RealTime", realTime);
        shader.set("mixFactor", alpha);
        shader.set("u_Mix", alpha);
        shader.set("u_Color", r, g, b, 1.0);
        shader.set("color", r, g, b);
        shader.set("u_Tint", r, g, b);
        shader.set("u_BackgroundColor", background.getRed() / 255.0, background.getGreen() / 255.0,
                background.getBlue() / 255.0, background.getAlpha() / 255.0);
        shader.set("u_Scale", 1.0);
        shader.set("u_SkyMode", 1.0);
        shader.set("u_Mouse", 0.0, 0.0);
        shader.set("u_Fixed", module.localSkyMode.getValue() == AmbienceModule.LocalSkyMode.Fixed ? 1.0 : 0.0);
        shader.set("u_Forward", forward.x, forward.y, forward.z);
        shader.set("u_Up", up.x, up.y, up.z);
        shader.set("u_Left", left.x, left.y, left.z);

        shader.set("u_Focal", (double) Math.abs(projection.m11()));
        shader.set("minAlpha", 0.0);
        shader.set("radius", 1.0);
        shader.set("quality", 1.0);
        shader.set("divider", 1.0);
        shader.set("maxSample", 1.0);
    }

    private void updateTime(float speed) {
        long now = System.nanoTime();
        double delta = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1.0e9, 0, 0.1);
        lastNanos = now;
        realTime += delta;
        animationTime += delta * Math.clamp(speed, 0, 20) * 0.8;
    }

    private void ensureTargets(int w, int h) {
        if (width != w || height != h) closeTargets();
        if (source == null) source = new TextureTarget("booger peak sky mask", w, h, true);
        if (first == null) first = new SkyFramebuffer(w, h, GL_RGBA8);
        width = w;
        height = h;
    }

    private SkyShader program(String name) {
        return programs.computeIfAbsent(name, key -> new SkyShader("peak_sky/fullscreen.vsh", "peak_sky/" + key + ".fsh"));
    }

    private void blur(String name, SkyFramebuffer input, SkyFramebuffer output, int radius) {
        output.bind(width, height);
        SkyShader shader = program(name);
        shader.bind();
        shader.set("DiffuseSampler", 0);
        shader.set("OutSize", width, height);
        shader.set("BlurRadius", (double) radius);
        SkyGL.bindTexture(input.texture(), 0);
        draw();
    }

    private void bindDestination(int framebuffer, int w, int h) {
        SkyGL.bindFramebuffer(framebuffer);
        SkyGL.viewport(0, 0, w, h);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete Peak sky destination");
        }
        configureDraw();
    }

    private void configureDraw() {
        SkyGL.disableDepth();
        SkyGL.depthMask(false);
        SkyGL.disableBlend();
        SkyGL.disableCull();
        SkyGL.disableScissor();
        SkyGL.colorMask(true, true, true, true);
        SkyGL.bindVertexArray(vao);
        glBindSampler(0, 0);
    }

    private void draw() { glDrawArrays(GL_TRIANGLES, 0, 3); }

    private void loadPanorama() {
        Identifier id = Identifier.fromNamespaceAndPath("booger", "textures/sky/peak/nebula_sn3636.jpg");
        try (var input = Minecraft.getInstance().getResourceManager().getResource(id).orElseThrow().open()) {
            var image = ImageIO.read(input);
            if (image == null) throw new IOException("Invalid nebula panorama");
            int w = image.getWidth(), h = image.getHeight();
            int limit = glGetInteger(GL_MAX_TEXTURE_SIZE);
            if (w < 2 || h < 2 || w != h * 2 || (long) w * h > 8_388_608 || w > limit || h > limit) {
                throw new IOException("Invalid panorama dimensions: " + w + "x" + h);
            }
            var pixels = MemoryUtil.memAlloc(w * h * 4);
            int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
            int[] stores = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_PIXELS};
            int[] saved = new int[stores.length];
            for (int i = 0; i < stores.length; i++) saved[i] = glGetInteger(stores[i]);
            try {
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int rgb = image.getRGB(x, y);
                    pixels.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) 255);
                }
                pixels.flip();
                GlStateManager._glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
                glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
                for (int i = 1; i < stores.length; i++) glPixelStorei(stores[i], 0);
                panorama = SkyGL.genTexture();
                SkyGL.bindTexture(panorama, 0);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            } finally {
                MemoryUtil.memFree(pixels);
                GlStateManager._glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
                for (int i = 0; i < stores.length; i++) glPixelStorei(stores[i], saved[i]);
            }
        } catch (IOException error) {
            throw new IllegalStateException("Could not load Peak nebula panorama", error);
        }
    }

    private void closeTargets() {
        if (source != null) source.destroyBuffers();
        if (first != null) first.close();
        if (second != null) second.close();
        source = null;
        first = second = null;
        width = height = 0;
    }

    private void closeResources() {
        closeTargets();
        for (SkyShader shader : programs.values()) shader.close();
        programs.clear();
        if (panorama != 0) SkyGL.deleteTexture(panorama);
        if (vao != 0) glDeleteVertexArrays(vao);
        panorama = vao = 0;
    }

    @Override
    public void close() {
        closeResources();
        selected = null;
        level = null;
        failed = false;
        lastNanos = 0;
        animationTime = realTime = 0;
    }
}
