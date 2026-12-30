package mixin.render.gui;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import studio.booger.Booger;
import studio.booger.features.modules.render.FullbrightModule;
import studio.booger.util.render.LightmapUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(GuiRenderer.class)
public class MixinGuiRenderer {
    @Inject(method = "render", at = @At("HEAD"))
    private void booger$resetFullbrightForGui(GpuBufferSlice gpuBufferSlice, CallbackInfo ci) {
        if (isFullbrightLightmapActive() && Minecraft.getInstance().level != null) {
            LightmapUtil.writeFullbright(java.awt.Color.WHITE);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void booger$restoreFullbrightAfterGui(GpuBufferSlice gpuBufferSlice, CallbackInfo ci) {
        if (isFullbrightLightmapActive() && Minecraft.getInstance().level != null) {
            LightmapUtil.writeFullbright(FullbrightModule.isModified()
                    ? FullbrightModule.getColor()
                    : java.awt.Color.WHITE);
        }
    }

    private static boolean isFullbrightLightmapActive() {
        return (FullbrightModule.isFullbright() || FullbrightModule.isModified())
                && LightmapUtil.isAvailable();
    }
}
