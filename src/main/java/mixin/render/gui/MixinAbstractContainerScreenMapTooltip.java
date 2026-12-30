package mixin.render.gui;

import studio.booger.features.modules.misc.TooltipsModule;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreenMapTooltip {
    @Shadow protected Slot hoveredSlot;

    @Inject(method = "renderTooltip", at = @At("TAIL"))
    private void booger$renderMapPreview(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (hoveredSlot != null && hoveredSlot.hasItem()) {
            TooltipsModule.renderMapPreview(graphics, hoveredSlot.getItem(), mouseX, mouseY);
        }
    }
}
