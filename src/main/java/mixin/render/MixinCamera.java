package mixin.render;

import studio.booger.features.modules.render.CameraModule;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@MixinObfuscate
@Mixin(Camera.class)
public abstract class MixinCamera {
    @Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
    private void booger$clipDistance(float maxDistance, CallbackInfoReturnable<Float> cir) {
        CameraModule module = CameraModule.getInstance();
        if (module != null && module.isCameraClipOn()) {
            cir.setReturnValue(module.clipDistance.getValue().floatValue());
        }
    }

    @ModifyArgs(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;move(FFF)V",
                    ordinal = 0
            )
    )
    private void booger$modifyMoveDistance(Args args) {
        CameraModule module = CameraModule.getInstance();
        if (module != null && module.isCameraClipOn()) {
            args.set(0, -module.clipDistance.getValue().floatValue());
        }
    }

    @ModifyArgs(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;setPosition(DDD)V"
            )
    )
    private void booger$motionCameraPosition(Args args) {
        CameraModule module = CameraModule.getInstance();
        if (module == null || !module.isMotionCameraOn()) return;
        args.set(0, module.getMotionFakeX());
        args.set(1, module.getMotionFakeY());
        args.set(2, module.getMotionFakeZ());
    }
}
