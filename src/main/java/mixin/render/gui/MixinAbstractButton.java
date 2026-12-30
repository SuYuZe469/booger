package mixin.render.gui;

import studio.booger.util.render.menu.MainMenuShaderRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(AbstractButton.class)
public abstract class MixinAbstractButton {

    @Inject(method = "renderDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void booger$drawEarthhackTitleButton(GuiGraphics graphics, CallbackInfo ci) {

        AbstractButton button = (AbstractButton) (Object) this;
        if (MainMenuShaderRenderer.drawButton(
                graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(), button.getAlpha())) {
            ci.cancel();
        }
    }
}
