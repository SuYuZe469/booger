package studio.booger.manager;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.Booger;
import studio.booger.features.modules.render.ShaderModule;
import studio.booger.util.render.strinova.PostProcessRenderer;
import studio.booger.util.render.strinova.Framebuffer;
import studio.booger.util.render.strinova.ShaderHelper;
import studio.booger.util.render.shader.ShaderProgram;
import studio.booger.util.render.shader.MaskOccupancyCache;
import studio.booger.util.render.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.opengl.*;

import java.awt.Color;
import java.nio.IntBuffer;
import java.util.EnumMap;
import java.util.Map;

public final class ShaderManager {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final Identifier TEXTURE_SHADER = Identifier.fromNamespaceAndPath("booger", "textures/shader");
    private static final Map<ShaderModule.ShaderMode, String> FRAGMENTS = Map.ofEntries(
            Map.entry(ShaderModule.ShaderMode.COLOR, "color.fsh"),
            Map.entry(ShaderModule.ShaderMode.GRADIENT, "gradient.fsh"),
            Map.entry(ShaderModule.ShaderMode.TRUCHET, "truchet.fsh"),
            Map.entry(ShaderModule.ShaderMode.LINES, "lines.fsh"),
            Map.entry(ShaderModule.ShaderMode.FLOWERS, "flowers.fsh"),
            Map.entry(ShaderModule.ShaderMode.SOUP, "soup.fsh"),
            Map.entry(ShaderModule.ShaderMode.FLUID, "fluid.fsh"),
            Map.entry(ShaderModule.ShaderMode.CIRCLE, "circle.fsh"),
            Map.entry(ShaderModule.ShaderMode.NEON, "neon.fsh"),
            Map.entry(ShaderModule.ShaderMode.TEXTURE, "texture.fsh"),
            Map.entry(ShaderModule.ShaderMode.SMOOTH, "smooth.fsh")
    );

    private final Map<ShaderModule.ShaderMode, ShaderProgram> programs = new EnumMap<>(ShaderModule.ShaderMode.class);
    private ShaderProgram holeGlowProgram;
    private ShaderProgram ambienceBloomProgram;
    private Framebuffer ambienceBloomBuffer;
    private Framebuffer holeGlowMask;
    private RenderTarget handMaskTarget;
    private boolean handMaskReady;
    private boolean entityMaskRequested;
    private boolean entityFailureLogged;
    private final MaskOccupancyCache occupancyCache = new MaskOccupancyCache();
    private ShaderProgram handMaskMergeProgram;
    private float ticks;
    private static float offset;
    private int adaptiveSampleStep = 1;
    private int lowFpsFrames;
    private int stableFpsFrames;

    public void beginHandFrame() {
        handMaskReady = false;
        entityMaskRequested = false;
        ShaderModule module = ShaderModule.getInstance();
        if (module == null || !module.isEnabled() || !module.hands.getValue()
                || MC.player == null || !MC.options.getCameraType().isFirstPerson() || MC.options.hideGui) return;
        int width = MC.getWindow().getWidth(), height = MC.getWindow().getHeight();
        if (width <= 0 || height <= 0) return;
        if (handMaskTarget == null) handMaskTarget = new TextureTarget("booger hand mask", width, height, true);
        else if (handMaskTarget.width != width || handMaskTarget.height != height) handMaskTarget.resize(width, height);
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                handMaskTarget.getColorTexture(), 0, handMaskTarget.getDepthTexture(), 1.0);
    }

    public RenderTarget getHandMaskTarget() {
        return handMaskTarget;
    }

    public void markHandMaskReady() {
        handMaskReady = true;
    }

    public void markEntityMaskRequested() {
        entityMaskRequested = true;
    }

    public boolean renderEntityOutline(ShaderModule module, RenderTarget outlineTarget) {
        if (module == null) return false;
        boolean hasHands = handMaskReady && module.hands.getValue();
        if (!entityMaskRequested && !hasHands) return true;
        if (!entityMaskRequested) outlineTarget = null;
        if (handMaskReady && module.hands.getValue()) {
            handMaskReady = false;
            if (outlineTarget == null) outlineTarget = handMaskTarget;
            else mergeHandMask(outlineTarget);
        }
        if (outlineTarget == null) return false;

        int maskTexture = textureId(outlineTarget);
        int mainFramebuffer = framebufferId(MC.getMainRenderTarget());
        if (maskTexture <= 0 || mainFramebuffer <= 0) {
            return false;
        }

        try {
            ShaderProgram program = program(module.shader.getValue());
            if (program == null) {
                return false;
            }

            RenderState state = RenderState.capture();
            MaskTextureState maskState = null;
            try {
                int radius = module.lineWidth.getValue();
                boolean useOccupancy = radius >= 3;
                if (useOccupancy) occupancyCache.update(maskTexture, outlineTarget.width, outlineTarget.height, radius);
                GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mainFramebuffer);
                GlStateManager._viewport(0, 0, MC.getWindow().getWidth(), MC.getWindow().getHeight());
                GlStateManager._disableDepthTest();
                GlStateManager._disableCull();
                GlStateManager._disableScissorTest();
                GlStateManager._colorMask(true, true, true, true);
                GlStateManager._enableBlend();
                GlStateManager._blendFuncSeparate(
                        GL11C.GL_SRC_ALPHA,
                        GL11C.GL_ONE_MINUS_SRC_ALPHA,
                        GL11C.GL_ONE,
                        GL11C.GL_ZERO
                );

                program.bind();
                program.set("MaskTileSize", 0);
                if (useOccupancy) occupancyCache.bind(program);
                maskState = MaskTextureState.bindAndClamp(maskTexture);
                setup(program, module, outlineTarget.width, outlineTarget.height);
                PostProcessRenderer.beginRender();
                PostProcessRenderer.render();
                PostProcessRenderer.endRender();
            } finally {
                if (maskState != null) {
                    maskState.restore();
                }
                state.restore();
            }
            entityFailureLogged = false;
            return true;
        } catch (Throwable throwable) {
            if (!entityFailureLogged) {
                entityFailureLogged = true;
                Booger.LOGGER.error("Failed to render entity shader {}", module.shader.getValue(), throwable);
            }
            return false;
        }
    }

    public void reload() {
        occupancyCache.close();
        entityMaskRequested = false;
        entityFailureLogged = false;
        handMaskReady = false;
        if (handMaskTarget != null) {
            handMaskTarget.destroyBuffers();
            handMaskTarget = null;
        }
        if (handMaskMergeProgram != null) {
            handMaskMergeProgram.close();
            handMaskMergeProgram = null;
        }
        for (ShaderProgram program : programs.values()) {
            try {
                program.close();
            } catch (Throwable ignored) {
            }
        }
        programs.clear();
        if (holeGlowProgram != null) {
            holeGlowProgram.close();
            holeGlowProgram = null;
        }
        if (holeGlowMask != null) {
            holeGlowMask.close();
            holeGlowMask = null;
        }
        if (ambienceBloomProgram != null) {
            ambienceBloomProgram.close();
            ambienceBloomProgram = null;
        }
        if (ambienceBloomBuffer != null) {
            ambienceBloomBuffer.close();
            ambienceBloomBuffer = null;
        }
        ticks = 0.0f;
        adaptiveSampleStep = 1;
        lowFpsFrames = 0;
        stableFpsFrames = 0;
    }

    private void mergeHandMask(RenderTarget outlineTarget) {
        int source = textureId(handMaskTarget), destination = framebufferId(outlineTarget);
        if (source <= 0 || destination <= 0) return;
        RenderState state = RenderState.capture();
        MaskTextureState textureState = null;
        try {
            if (handMaskMergeProgram == null) handMaskMergeProgram = new ShaderProgram("hand_mask_copy.fsh");
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, destination);
            GlStateManager._viewport(0, 0, outlineTarget.width, outlineTarget.height);
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
            handMaskMergeProgram.bind();
            handMaskMergeProgram.set("DiffuseSampler", 0);
            handMaskMergeProgram.set("InSize", (float) outlineTarget.width, (float) outlineTarget.height);
            textureState = MaskTextureState.bindAndClamp(source);
            PostProcessRenderer.beginRender();
            PostProcessRenderer.render();
            PostProcessRenderer.endRender();
        } catch (Throwable throwable) {
            Booger.LOGGER.error("Failed to merge the hand shader mask", throwable);
        } finally {
            if (textureState != null) textureState.restore();
            state.restore();
        }
    }

    public void renderAmbienceBloom(float blur, float intensity) {
        if (MC.getMainRenderTarget() == null) return;
        if (ambienceBloomProgram == null) ambienceBloomProgram = new ShaderProgram("bloom.fsh");
        if (ambienceBloomBuffer == null) ambienceBloomBuffer = new Framebuffer(1.0);
        if (ambienceBloomBuffer.width != MC.getWindow().getWidth()
                || ambienceBloomBuffer.height != MC.getWindow().getHeight()) ambienceBloomBuffer.resize();

        int mainFramebuffer = framebufferId(MC.getMainRenderTarget());
        if (mainFramebuffer <= 0 || ambienceBloomBuffer.texture <= 0) return;

        RenderState state = RenderState.capture();
        MaskTextureState maskState = null;
        try {
            GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, mainFramebuffer);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, ambienceBloomBuffer.id());
            GL30C.glBlitFramebuffer(0, 0, MC.getWindow().getWidth(), MC.getWindow().getHeight(),
                    0, 0, ambienceBloomBuffer.width, ambienceBloomBuffer.height,
                    GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);

            GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mainFramebuffer);
            GlStateManager._viewport(0, 0, MC.getWindow().getWidth(), MC.getWindow().getHeight());
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ZERO);

            ambienceBloomProgram.bind();
            maskState = MaskTextureState.bindAndClamp(ambienceBloomBuffer.texture);
            ambienceBloomProgram.set("DiffuseSampler", 0);
            ambienceBloomProgram.set("resolution", MC.getWindow().getWidth(), MC.getWindow().getHeight());
            ambienceBloomProgram.set("blur", 1.0f / Math.max(1.0f, blur));
            ambienceBloomProgram.set("intensity", Math.max(0.0f, Math.min(1.0f, intensity)));
            PostProcessRenderer.beginRender();
            PostProcessRenderer.render();
            PostProcessRenderer.endRender();
        } finally {
            if (maskState != null) maskState.restore();
            state.restore();
        }
    }

    public void renderHoleGlow(PoseStack matrices, Iterable<AABB> boxes, Color color, int quality) {
        if (boxes == null || color == null || MC.getMainRenderTarget() == null) return;
        if (holeGlowProgram == null) holeGlowProgram = new ShaderProgram("glow.fsh");
        if (holeGlowMask == null) holeGlowMask = new Framebuffer(1.0);
        if (holeGlowMask.width != MC.getWindow().getWidth() || holeGlowMask.height != MC.getWindow().getHeight()) holeGlowMask.resize();

        int mainFramebuffer = framebufferId(MC.getMainRenderTarget());
        if (mainFramebuffer <= 0 || holeGlowMask.texture <= 0) return;
        RenderState state = RenderState.capture();
        MaskTextureState maskState = null;
        try {
            holeGlowMask.bind();
            holeGlowMask.setViewport();
            GlStateManager._disableDepthTest();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE, GL11C.GL_ZERO);
            GL11C.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT);
            for (AABB box : boxes) RenderUtil.drawBoxFilled(matrices, box, new Color(255, 255, 255, 255));
            holeGlowMask.unbind();

            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mainFramebuffer);
            GlStateManager._viewport(0, 0, MC.getWindow().getWidth(), MC.getWindow().getHeight());
            holeGlowProgram.bind();
            maskState = MaskTextureState.bindAndClamp(holeGlowMask.texture);
            holeGlowProgram.set("DiffuseSampler", 0);
            holeGlowProgram.set("InSize", (float) holeGlowMask.width, (float) holeGlowMask.height);
            holeGlowProgram.set("quality", Math.max(1, Math.min(50, quality)));
            holeGlowProgram.set("alpha0", -1.0f);
            holeGlowProgram.set("overlay", 0);
            float red = color.getRed() / 255.0f;
            float green = color.getGreen() / 255.0f;
            float blue = color.getBlue() / 255.0f;
            float alpha = color.getAlpha() / 255.0f;

            holeGlowProgram.set("color", red, green, blue, alpha);
            holeGlowProgram.set("outlinecolor", red, green, blue, alpha);
            PostProcessRenderer.beginRender();
            PostProcessRenderer.render();
            PostProcessRenderer.endRender();
        } finally {
            if (maskState != null) maskState.restore();
            state.restore();
        }
    }

    public void tick() {
        offset += 0.01f;
    }

    public static float getOffset() {
        return offset;
    }

    public static void advanceOffset(float amount) {
        offset += amount;
    }

    public int getOutlineWorker(ShaderModule module) {
        return switch (module.outlineType.getValue()) {
            case SOLID, GLOW -> 0;
            case OVERLAY -> 1;
            case MULTILAYER -> 2;
        };
    }

    public static boolean isGlow(ShaderModule module) {
        return module.outlineType.getValue() != ShaderModule.OutlineType.SOLID;
    }

    private ShaderProgram program(ShaderModule.ShaderMode mode) {
        ShaderProgram existing = programs.get(mode);
        if (existing != null) {
            return existing;
        }

        String fragment = FRAGMENTS.get(mode);
        if (fragment == null) {
            return null;
        }
        ShaderProgram created = new ShaderProgram(fragment);
        programs.put(mode, created);
        return created;
    }

    private void setup(ShaderProgram program, ShaderModule module, int width, int height) {
        Color fill = module.createFill();
        Color fill2 = module.createFill2();
        Color outline = module.createOutline();
        Color outline2 = module.createOutline2();
        float fillAlpha = module.getAlpha();
        float outlineAlpha = module.getOutlineAlpha();
        int overlay = getOutlineWorker(module);
        float alpha0 = isGlow(module) ? -1.0f : 1.0f;
        int sampleStep = outlineSampleStep(module);
        sampleStep = Math.max(sampleStep, adaptiveSampleStep(module));

        program.set("DiffuseSampler", 0);
        program.set("InSize", width, height);
        program.set("resolution", MC.getWindow().getGuiScaledWidth(), MC.getWindow().getGuiScaledHeight());
        program.set("quality", module.lineWidth.getValue());
        program.set("sampleStep", sampleStep);
        program.set("sampleWeight", (float) (sampleStep * sampleStep));
        program.set("overlay", overlay);
        program.set("alpha0", alpha0);
        program.set("time", ticks);
        program.set("color", red(fill), green(fill), blue(fill), fillAlpha);
        program.set("outlinecolor", red(outline), green(outline), blue(outline), outlineAlpha);
        program.set("outlineColor", red(outline), green(outline), blue(outline), outlineAlpha);
        program.set("alpha", fillAlpha);
        program.set("alpha1", fillAlpha);
        program.set("alpha2", outlineAlpha);

        switch (module.shader.getValue()) {
            case COLOR, SMOOTH -> {

            }
            case GRADIENT -> {
                program.set("alpha1", outlineAlpha);
                program.set("alpha2", fillAlpha);
                program.set("oct", 10);
                program.set("factor", module.factor.getValue());
                program.set("moreGradient", module.fractal.getValue());
                advance(module);
            }
            case TRUCHET -> {
                program.set("alpha1", fillAlpha);
                program.set("alpha2", outlineAlpha);
                program.set("first", 1.0f, 1.0f, 1.0f, 1.0f);
                program.set("second", 0.0f, 0.0f, 0.0f);
                program.set("third", 0.0f, 0.0f, 0.0f);
                program.set("ffirst", red(outline), green(outline), blue(outline), outlineAlpha);
                program.set("fsecond", 0.0f, 0.0f, 0.0f);
                program.set("fthird", 0.0f, 0.0f, 0.0f);
                program.set("oct", module.count.getValue());
                advance(module);
            }
            case LINES -> {
                program.set("alpha1", fillAlpha);
                program.set("alpha2", outlineAlpha);
                program.set("first", 0.0f, 0.0f, 0.0f, 1.0f);
                program.set("second", red(fill), green(fill), blue(fill));
                program.set("third", red(fill), green(fill), blue(fill));
                program.set("ffirst", red(outline), green(outline), blue(outline), outlineAlpha);
                program.set("fsecond", red(fill), green(fill), blue(fill));
                program.set("fthird", red(fill), green(fill), blue(fill));
                program.set("oct", module.count.getValue());
                advance(module);
            }
            case FLOWERS -> advance(module);
            case SOUP -> advance(module);
            case FLUID -> {
                program.set("alpha", fillAlpha);
                program.set("alpha2", outlineAlpha);
                program.set("color", red(fill), green(fill), blue(fill), 1.0f);
                advance(module);
            }
            case CIRCLE -> {
                program.set("color1", red(fill), green(fill), blue(fill), alpha(fill));
                program.set("color2", red(fill2), green(fill2), blue(fill2), alpha(fill2));
                program.set("outline1", red(outline), green(outline), blue(outline), alpha(outline));
                program.set("outline2", red(outline2), green(outline2), blue(outline2), alpha(outline2));
                program.set("steps", module.steps.getValue());
                advance(module);
            }
            case NEON -> advance(module);
            case TEXTURE -> bindTextureShader(program);
        }
    }

    private void bindTextureShader(ShaderProgram program) {
        if (MC.getTextureManager().getTexture(TEXTURE_SHADER).getTexture() instanceof GlTexture texture) {
            ShaderHelper.bindTexture(texture.glId(), 1);
            program.set("TextureSampler", 1);
        }
    }

    private void advance(ShaderModule module) {
        ticks += module.speed.getValue() * 0.001f;
    }

    private static int outlineSampleStep(ShaderModule module) {
        if (!isGlow(module)) {
            return 1;
        }
        int width = module.lineWidth.getValue();
        if (width >= 12) {
            return 3;
        }
        if (width >= 4) {
            return 2;
        }
        return 1;
    }

    private int adaptiveSampleStep(ShaderModule module) {
        if (!isGlow(module)) {
            return 1;
        }

        int fps = MC.getFps();
        if (fps > 0 && fps < 40) {
            lowFpsFrames++;
            stableFpsFrames = 0;
            if (lowFpsFrames >= 10) {
                adaptiveSampleStep = Math.min(3, adaptiveSampleStep + 1);
                lowFpsFrames = 0;
            }
        } else if (fps >= 55) {
            stableFpsFrames++;
            lowFpsFrames = 0;
            if (stableFpsFrames >= 60) {
                adaptiveSampleStep = Math.max(1, adaptiveSampleStep - 1);
                stableFpsFrames = 0;
            }
        } else {
            lowFpsFrames = 0;
            stableFpsFrames = 0;
        }
        return adaptiveSampleStep;
    }

    private static int textureId(RenderTarget target) {
        return target.getColorTexture() instanceof GlTexture texture && GL11C.glIsTexture(texture.glId())
                ? texture.glId()
                : 0;
    }

    private static int framebufferId(RenderTarget target) {
        if (!(target.getColorTexture() instanceof GlTexture texture)
                || !(RenderSystem.getDevice() instanceof GlDevice device)) {
            return 0;
        }
        return texture.getFbo(device.directStateAccess(), null);
    }

    private static float red(Color color) {
        return color.getRed() / 255.0f;
    }

    private static float green(Color color) {
        return color.getGreen() / 255.0f;
    }

    private static float blue(Color color) {
        return color.getBlue() / 255.0f;
    }

    private static float alpha(Color color) {
        return color.getAlpha() / 255.0f;
    }

    private record MaskTextureState(int previousActiveTexture, int previousTexture, int previousSampler, int maskTexture,
                                    int wrapS, int wrapT, int minFilter, int magFilter,
                                    float borderR, float borderG, float borderB, float borderA) {
        private static MaskTextureState bindAndClamp(int texture) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
            int previousActive = GL13C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            int previousTexture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);

            int previousSampler = GL33C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            org.lwjgl.opengl.GL33C.glBindSampler(0, 0);

            GlStateManager._bindTexture(texture);
            var border = stack.mallocFloat(4);
            GL11C.glGetTexParameterfv(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BORDER_COLOR, border);

            MaskTextureState state = new MaskTextureState(
                    previousActive,
                    previousTexture,
                    previousSampler,
                    texture,
                    GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S),
                    GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T),
                    GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER),
                    GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER),
                    border.get(0), border.get(1), border.get(2), border.get(3)
            );

            GL11C.glTexParameterfv(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BORDER_COLOR, stack.floats(0, 0, 0, 0));
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_BORDER);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_BORDER);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            return state;
            }
        }
        private void restore() {

            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GlStateManager._bindTexture(maskTexture);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                GL11C.glTexParameterfv(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BORDER_COLOR,
                        stack.floats(borderR, borderG, borderB, borderA));
            }
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, wrapS);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, wrapT);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, minFilter);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, magFilter);
            GlStateManager._bindTexture(previousTexture);

            org.lwjgl.opengl.GL33C.glBindSampler(0, previousSampler);

            GlStateManager._activeTexture(previousActiveTexture);
        }
    }

    private record RenderState(int framebuffer, int readFramebuffer, int program, int activeTexture, int texture0, int texture1, int texture2,
                               int sampler0, int sampler1, int sampler2, int vao, int arrayBuffer, int elementArrayBuffer,
                               int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, boolean blend, boolean depth,
                               boolean cull, boolean scissor, int colorMask, int viewportX, int viewportY, int viewportWidth, int viewportHeight) {
        private static RenderState capture() {
            try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer viewport = stack.mallocInt(4);
            IntBuffer mask = stack.mallocInt(4);
            GL11C.glGetIntegerv(GL11C.GL_COLOR_WRITEMASK, mask);
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
            int activeTexture = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            int texture0 = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            int sampler0 = GL33C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
            int texture1 = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            int sampler1 = GL33C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE2);
            int texture2 = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            int sampler2 = GL33C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
            GlStateManager._activeTexture(activeTexture);
            return new RenderState(
                    GL30C.glGetInteger(GL30C.GL_FRAMEBUFFER_BINDING),
                    GL30C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING),
                    GL20C.glGetInteger(GL20C.GL_CURRENT_PROGRAM),
                    activeTexture,
                    texture0,
                    texture1,
                    texture2,
                    sampler0,
                    sampler1,
                    sampler2,
                    GL30C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING),
                    GL15C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING),
                    GL15C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING),
                    GL11C.glGetInteger(GL14C.GL_BLEND_SRC_RGB),
                    GL11C.glGetInteger(GL14C.GL_BLEND_DST_RGB),
                    GL11C.glGetInteger(GL14C.GL_BLEND_SRC_ALPHA),
                    GL11C.glGetInteger(GL14C.GL_BLEND_DST_ALPHA),
                    GL11C.glIsEnabled(GL11C.GL_BLEND),
                    GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST),
                    GL11C.glIsEnabled(GL11C.GL_CULL_FACE),
                    GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST),
                    mask.get(0) | mask.get(1) << 1 | mask.get(2) << 2 | mask.get(3) << 3,
                    viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3)
            );
            }
        }

        private void restore() {
            GlStateManager._glUseProgram(program);
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
            GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, readFramebuffer);
            GlStateManager._viewport(viewportX, viewportY, viewportWidth, viewportHeight);
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, arrayBuffer);
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, elementArrayBuffer);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GlStateManager._bindTexture(texture0);
            GL33C.glBindSampler(0, sampler0);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
            GlStateManager._bindTexture(texture1);
            GL33C.glBindSampler(1, sampler1);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE2);
            GlStateManager._bindTexture(texture2);
            GL33C.glBindSampler(2, sampler2);
            GlStateManager._activeTexture(activeTexture);
            if (scissor) GlStateManager._enableScissorTest(); else GlStateManager._disableScissorTest();
            GlStateManager._colorMask((colorMask & 1) != 0, (colorMask & 2) != 0, (colorMask & 4) != 0, (colorMask & 8) != 0);
            GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (blend) {
                GlStateManager._enableBlend();
            } else {
                GlStateManager._disableBlend();
            }
            if (depth) {
                GlStateManager._enableDepthTest();
            } else {
                GlStateManager._disableDepthTest();
            }
            if (cull) {
                GlStateManager._enableCull();
            } else {
                GlStateManager._disableCull();
            }
        }
    }
}
