package mixin.input;

import studio.booger.features.modules.combat.AutoRegearModule;
import studio.booger.features.modules.combat.AntiRegearModule;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(MouseHandler.class)
public class MixinMouseHandlerAutoRegear {
    @Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
    private void booger$keepMouseCaptured(CallbackInfo ci) {
        if (AutoRegearModule.shouldKeepMouseCaptured() || AntiRegearModule.shouldKeepMouseCaptured()) ci.cancel();
    }
}
