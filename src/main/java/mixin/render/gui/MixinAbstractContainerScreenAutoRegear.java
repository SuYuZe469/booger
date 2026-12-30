package mixin.render.gui;

import studio.booger.features.modules.combat.AutoRegearModule;
import studio.booger.features.modules.combat.AntiRegearModule;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreenAutoRegear {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void booger$hideAutoRegearContainer(GuiGraphics graphics, int mouseX, int mouseY,
                                                float partialTick, CallbackInfo ci) {
        if (AutoRegearModule.shouldSilenceContainerScreen() || AntiRegearModule.shouldSilenceContainerScreen()) ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void booger$hideAutoRegearBackground(GuiGraphics graphics, int mouseX, int mouseY,
                                                 float partialTick, CallbackInfo ci) {
        if (AutoRegearModule.shouldSilenceContainerScreen() || AntiRegearModule.shouldSilenceContainerScreen()) ci.cancel();
    }
}
