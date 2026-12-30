package mixin.render;

import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ToastManager.class)
public class MixinToastManager {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void booger$noToast(Toast toast, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.guiToast)) ci.cancel();
    }
}
