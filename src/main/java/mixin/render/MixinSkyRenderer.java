package mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import studio.booger.util.render.sky.PeakSkyRenderer;
import net.minecraft.client.Minecraft;
import studio.booger.features.modules.render.AmbienceModule;
import studio.booger.util.render.ShaderSkyRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(SkyRenderer.class)
public class MixinSkyRenderer {
    @Inject(method = "close", at = @At("TAIL"))
    private void booger$releasePeakSky(CallbackInfo ci) {
        ShaderSkyRenderer.cleanupNew();
    }

    @WrapOperation(method = {"renderSkyDisc", "renderDarkDisc", "renderSun", "renderMoon", "renderStars",
            "renderSunriseAndSunset", "renderEndSky", "renderEndFlash"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private RenderTarget booger$peakSkyCapture(Minecraft minecraft, Operation<RenderTarget> original) {
        RenderTarget capture = PeakSkyRenderer.captureTarget();
        return capture != null ? capture : original.call(minecraft);
    }

    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void booger$renderSkyMode(int vanillaColor, CallbackInfo ci) {
        AmbienceModule module = AmbienceModule.INSTANCE;
        if (module == null || !module.isEnabled() || !module.sky.getValue()
                || module.skyMode.getValue() == AmbienceModule.SkyMode.COLOR
                || module.skyMode.getValue() == AmbienceModule.SkyMode.New) {
            return;
        }

        if (module.skyMode.getValue() == AmbienceModule.SkyMode.SHADER
                && module.shaderStyle.getValue() == AmbienceModule.ShaderStyle.BLACKHOLE2) {
            ci.cancel();
            return;
        }

        if (ShaderSkyRenderer.render(module, module.skyMode.getValue() == AmbienceModule.SkyMode.SHADER)) {
            ci.cancel();
        }
    }
}
