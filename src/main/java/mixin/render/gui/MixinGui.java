package mixin.render.gui;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.Booger;
import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static studio.booger.util.traits.Util.EVENT_BUS;
import static studio.booger.util.traits.Util.mc;

@MixinObfuscate
@Mixin(Gui.class)
public class MixinGui {

    @Inject(method = "render", at = @At("RETURN"))
    public void render(GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        boolean debugOpen = mc.debugEntries.isOverlayVisible();
        if (debugOpen) return;

        if (Booger.fontRenderManager != null) {
            Booger.fontRenderManager.beginFrame();
            Booger.fontRenderManager.beginHudBatch(context);
        }

        try {
            Render2DEvent event = new Render2DEvent(context, tickCounter.getGameTimeDeltaPartialTick(true));
            EVENT_BUS.post(event);
        } finally {
            if (Booger.fontRenderManager != null) {
                Booger.fontRenderManager.flushHudBatch();
            }
        }
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void booger$noPotionIcons(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.potionsIcon)) ci.cancel();
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void booger$noPortal(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.portal)) ci.cancel();
    }

    @Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
    private void booger$noNausea(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.nausea)) ci.cancel();
    }

}
