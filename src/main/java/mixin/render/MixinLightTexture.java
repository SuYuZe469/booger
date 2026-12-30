package mixin.render;

import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.features.modules.render.FullbrightModule;
import studio.booger.util.render.LightmapUtil;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.awt.Color;

@MixinObfuscate
@Mixin(LightTexture.class)
public class MixinLightTexture {
    @Shadow @Final private MappableRingBuffer ubo;
    @Shadow @Final private GpuTextureView textureView;

    @Inject(method = "calculateDarknessScale", at = @At("HEAD"), cancellable = true)
    private void booger$noDarkness(LivingEntity entity, float gamma, float partialTick,
                                  CallbackInfoReturnable<Float> cir) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.darkness)) cir.setReturnValue(0.0f);
    }

    @Inject(method = "updateLightTexture", at = @At("HEAD"), cancellable = true)
    private void booger$fullbright(float partialTick, CallbackInfo ci) {
        if (!FullbrightModule.isFullbright() && !FullbrightModule.isModified()) return;

        LightmapUtil.setLightmap(ubo, textureView);
        Color color = FullbrightModule.isModified() ? FullbrightModule.getColor() : Color.WHITE;
        LightmapUtil.writeFullbright(color);
        ci.cancel();
    }

}
