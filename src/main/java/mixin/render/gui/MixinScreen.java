package mixin.render.gui;

import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.util.input.ImeOverlay;
import studio.booger.util.render.menu.MainMenuShaderRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(Screen.class)
public abstract class MixinScreen {

    @Shadow
    @Final
    protected Minecraft minecraft;

    @Shadow
    public abstract boolean isPauseScreen();

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void booger$noInGameScreenBackground(GuiGraphics guiGraphics, int i, int j, float f, CallbackInfo ci) {
        if (this.minecraft.level != null && booger$shouldCancelScreenBackground()) {
            this.minecraft.gui.renderDeferredSubtitles();
            ci.cancel();
        }
    }

    @Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true)
    private void booger$noTransparentBackground(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (this.minecraft.level != null && booger$shouldCancelScreenBackground()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void didahack$skipVanillaMenuBlur(GuiGraphics graphics, CallbackInfo ci) {
        if (MainMenuShaderRenderer.isMenuBackgroundActive()
                || (this.minecraft.level != null && this.isPauseScreen() && NoRenderModule.noPauseBackground())) {
            ci.cancel();
        }
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void didahack$skipVanillaMenuTexture(GuiGraphics graphics, CallbackInfo ci) {
        if (MainMenuShaderRenderer.isMenuBackgroundActive()
                || (this.minecraft.level != null && this.isPauseScreen() && NoRenderModule.noPauseBackground())) {
            ci.cancel();
        }
    }

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("RETURN"))
    private void booger$drawImeOverlay(GuiGraphics graphics, int mouseX, int mouseY,
                                         float partialTick, CallbackInfo ci) {
        ImeOverlay.render(graphics);
    }

    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void booger$drawEarthhackTitleBackground(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        if (MainMenuShaderRenderer.drawTitleBackground(graphics)) {
            ci.cancel();
        }
    }

    @Unique
    private boolean booger$shouldCancelScreenBackground() {
        boolean isContainer = (Object) this instanceof AbstractContainerScreen<?>;
        boolean isPause = this.isPauseScreen();

        return (isContainer && NoRenderModule.noContainerBackground())
                || (isPause && NoRenderModule.noPauseBackground());
    }
}
