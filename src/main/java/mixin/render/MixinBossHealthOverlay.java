package mixin.render;

import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(BossHealthOverlay.class)
public class MixinBossHealthOverlay {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void booger$onRenderBossHealth(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (NoRenderModule.getInstance() != null && NoRenderModule.option(NoRenderModule.getInstance().bossBar)) {
            ci.cancel();
        }
    }
}
