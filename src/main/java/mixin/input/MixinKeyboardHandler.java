package mixin.input;

import studio.booger.event.impl.input.KeyInputEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(KeyboardHandler.class)
public class MixinKeyboardHandler {
    @Inject(method = "keyPress", at = @At("TAIL"), cancellable = true)
    private void keyPress(long window, int action, KeyEvent input, CallbackInfo ci) {

        if (Minecraft.getInstance().screen != null) return;
        if (EVENT_BUS.post(new KeyInputEvent(input.key(), action))) {
            ci.cancel();
        }
    }
}
