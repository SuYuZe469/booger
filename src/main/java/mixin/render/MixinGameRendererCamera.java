package mixin.render;

import studio.booger.features.modules.render.CameraModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(GameRenderer.class)
public abstract class MixinGameRendererCamera {
    @Shadow
    private float renderDistance;

    @Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
    private void booger$cameraFov(Camera camera, float tickDelta, boolean changingFov,
                                    CallbackInfoReturnable<Float> cir) {
        CameraModule module = CameraModule.getInstance();
        if (module == null || !module.isFovOn()) return;
        cir.setReturnValue((changingFov ? module.fovValue : module.itemFov).getValue().floatValue());
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void booger$cameraAspect(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        CameraModule module = CameraModule.getInstance();
        if (module == null || !module.isAspectRatioOn()) return;
        float far = Math.max(0.05f, renderDistance * 4.0f);
        Matrix4f projection = new Matrix4f().setPerspective(
                (float) Math.toRadians(fov),
                module.ratio.getValue().floatValue(),
                0.05f,
                far
        );
        cir.setReturnValue(projection);
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void booger$motionBlur(DeltaTracker deltaTracker, CallbackInfo ci) {
        CameraModule module = CameraModule.getInstance();
        if (module != null && module.isMotionBlurOn()) {
            module.renderMotionBlur();
        }
    }
}
