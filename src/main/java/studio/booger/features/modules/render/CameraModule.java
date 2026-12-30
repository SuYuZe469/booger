package studio.booger.features.modules.render;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.strinova.Framebuffer;
import studio.booger.util.render.strinova.PostProcessRenderer;
import studio.booger.util.render.strinova.Shader;
import studio.booger.util.render.strinova.ShaderHelper;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

public class CameraModule extends Module {
    private static CameraModule INSTANCE;

    public final Setting<Boolean> cameraClipEnabled = bool("CameraClip", true);
    public final Setting<Double> clipDistance = num("ClipDistance", 4.0, 1.0, 20.0, 0.1);

    public final Setting<Boolean> aspectRatioEnabled = bool("AspectRatio", false);
    public final Setting<Double> ratio = num("Ratio", 1.7100000000000002, 0.1, 5.0, 0.01);

    public final Setting<Boolean> fovEnabled = bool("Fov", true);
    public final Setting<Double> fovValue = num("FovValue", 125.0, 30.0, 170.0, 1.0);
    public final Setting<Double> itemFov = num("ItemFov", 70.0, 30.0, 170.0, 1.0);

    public final Setting<Boolean> motionCameraEnabled = bool("MotionCamera", false);
    public final Setting<Boolean> motionNoFirstPerson = bool("MotionNoFirstPerson", true);
    public final Setting<Double> motionFirstPersonSpeed = num("MotionFPSpeed", 0.6, 0.0, 1.0, 0.01);
    public final Setting<Double> motionSpeed = num("MotionSpeed", 0.3, 0.0, 1.0, 0.01);

    public final Setting<Boolean> motionBlurEnabled = bool("MotionBlur", true);
    public final Setting<Double> blurAmount = num("BlurAmount", 60.0, 0.0, 99.0, 1.0);

    private double fakeX;
    private double fakeY;
    private double fakeZ;
    private double prevFakeX;
    private double prevFakeY;
    private double prevFakeZ;

    private Shader blurShader;
    private Shader passthroughShader;
    private Framebuffer previousFrame;
    private boolean blurInitialized;

    public CameraModule() {
        super("Camera", "Camera clip, FOV, motion camera and motion blur.", Category.RENDER);
        cameraClipEnabled.setVisibility(value -> isEnabled());
        clipDistance.setVisibility(value -> cameraClipEnabled.getValue());
        aspectRatioEnabled.setVisibility(value -> isEnabled());
        ratio.setVisibility(value -> aspectRatioEnabled.getValue());
        fovEnabled.setVisibility(value -> isEnabled());
        fovValue.setVisibility(value -> fovEnabled.getValue());
        itemFov.setVisibility(value -> fovEnabled.getValue());
        motionCameraEnabled.setVisibility(value -> isEnabled());
        motionNoFirstPerson.setVisibility(value -> motionCameraEnabled.getValue());
        motionFirstPersonSpeed.setVisibility(value -> motionCameraEnabled.getValue());
        motionSpeed.setVisibility(value -> motionCameraEnabled.getValue());
        motionBlurEnabled.setVisibility(value -> isEnabled());
        blurAmount.setVisibility(value -> motionBlurEnabled.getValue());
        INSTANCE = this;
    }

    public static CameraModule getInstance() {
        return INSTANCE;
    }

    @Override
    public void onEnable() {
        if (!nullCheck() && motionCameraEnabled.getValue()) {
            fakeX = mc.player.getX();
            fakeY = mc.player.getY() + mc.player.getEyeHeight();
            fakeZ = mc.player.getZ();
            prevFakeX = fakeX;
            prevFakeY = fakeY;
            prevFakeZ = fakeZ;
        }
    }

    @Override
    public void onDisable() {
        disposeBlur();
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            if (blurInitialized) disposeBlur();
            return;
        }

        if (isMotionCameraOn()) {
            prevFakeX = fakeX;
            prevFakeY = fakeY;
            prevFakeZ = fakeZ;
            double speed = mc.options.getCameraType().isFirstPerson()
                    ? motionFirstPersonSpeed.getValue()
                    : motionSpeed.getValue();
            fakeX = lerp(fakeX, mc.player.getX(), speed);
            fakeY = lerp(fakeY, mc.player.getY() + mc.player.getEyeHeight(), speed);
            fakeZ = lerp(fakeZ, mc.player.getZ(), speed);
        }

        if (motionBlurEnabled.getValue()) {
            if (!blurInitialized) initBlur();
        } else if (blurInitialized) {
            disposeBlur();
        }
    }
    public void renderMotionBlur() {
        if (!isMotionBlurOn() || blurShader == null || passthroughShader == null || previousFrame == null) {
            return;
        }

        try {
            int winW = mc.getWindow().getWidth();
            int winH = mc.getWindow().getHeight();
            if (winW <= 0 || winH <= 0) return;
            if (previousFrame.width != winW || previousFrame.height != winH) previousFrame.resize();

            int mainTex = mainTexture();
            int mainFbo = mainFramebuffer();
            if (mainTex <= 0 || mainFbo <= 0) return;

            float blendFactor = (float) Math.min(blurAmount.getValue(), 99.0) / 100.0f;
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mainFbo);
            GlStateManager._viewport(0, 0, winW, winH);
            GlStateManager._disableDepthTest();
            GlStateManager._disableBlend();

            blurShader.bind();
            ShaderHelper.bindTexture(mainTex, 0);
            blurShader.set("uCurrent", 0);
            ShaderHelper.bindTexture(previousFrame.texture, 1);
            blurShader.set("uPrevious", 1);
            blurShader.set("uBlendFactor", blendFactor);
            PostProcessRenderer.beginRender();
            PostProcessRenderer.render();
            PostProcessRenderer.endRender();
            GlStateManager._glUseProgram(0);
            previousFrame.bind();
            previousFrame.setViewport();
            GlStateManager._disableDepthTest();
            GlStateManager._disableBlend();
            passthroughShader.bind();
            ShaderHelper.bindTexture(mainTex, 0);
            passthroughShader.set("uTexture", 0);
            PostProcessRenderer.beginRender();
            PostProcessRenderer.render();
            PostProcessRenderer.endRender();
            GlStateManager._glUseProgram(0);

            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, mainFbo);
            GlStateManager._viewport(0, 0, winW, winH);
            GlStateManager._enableBlend();
        } catch (Throwable ignored) {
            GlStateManager._glUseProgram(0);
        }
    }

    private void initBlur() {
        try {
            blurShader = new Shader("passthrough.vert", "motion_blur.frag");
            passthroughShader = new Shader("passthrough.vert", "passthrough.frag");
            previousFrame = new Framebuffer(1.0);
            blurInitialized = true;
        } catch (Throwable ignored) {
            disposeBlur();
        }
    }

    private void disposeBlur() {
        if (previousFrame != null) {
            previousFrame.close();
            previousFrame = null;
        }
        blurShader = null;
        passthroughShader = null;
        blurInitialized = false;
    }

    private int mainFramebuffer() {
        if (mc.getMainRenderTarget().getColorTexture() instanceof GlTexture texture
                && RenderSystem.getDevice() instanceof GlDevice device) {
            return texture.getFbo(device.directStateAccess(), null);
        }
        return 0;
    }

    private int mainTexture() {
        if (mc.getMainRenderTarget().getColorTexture() instanceof GlTexture texture) {
            int id = texture.glId();
            return GL11C.glIsTexture(id) ? id : 0;
        }
        return 0;
    }

    private static double lerp(double current, double target, double speed) {
        return current + (target - current) * Mth.clamp(speed, 0.0, 1.0);
    }

    public boolean isCameraClipOn() {
        return isEnabled() && cameraClipEnabled.getValue();
    }

    public boolean isAspectRatioOn() {
        return isEnabled() && aspectRatioEnabled.getValue();
    }

    public boolean isFovOn() {
        return isEnabled() && fovEnabled.getValue();
    }

    public boolean isMotionCameraOn() {
        return isEnabled() && motionCameraEnabled.getValue()
                && (!motionNoFirstPerson.getValue() || !mc.options.getCameraType().isFirstPerson());
    }

    public boolean isMotionBlurOn() {
        return isEnabled() && motionBlurEnabled.getValue() && blurInitialized;
    }

    public double getMotionFakeX() {
        return Mth.lerp(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), (float) prevFakeX, (float) fakeX);
    }

    public double getMotionFakeY() {
        return Mth.lerp(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), (float) prevFakeY, (float) fakeY);
    }

    public double getMotionFakeZ() {
        return Mth.lerp(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), (float) prevFakeZ, (float) fakeZ);
    }
}
