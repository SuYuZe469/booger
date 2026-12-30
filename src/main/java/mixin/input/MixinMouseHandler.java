package mixin.input;

import studio.booger.event.impl.input.MouseInputEvent;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(MouseHandler.class)
public class MixinMouseHandler {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void onButton(long window, MouseButtonInfo input, int action, CallbackInfo ci) {
        if (EVENT_BUS.post(new MouseInputEvent(input.button(), action))) {
            ci.cancel();
        }
    }
}
