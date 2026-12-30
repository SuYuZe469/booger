package mixin.render;

import studio.booger.Booger;
import studio.booger.features.modules.misc.PunctuationModule;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ChatComponent.class)
public class MixinChatComponentPunctuation {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true)
    private void booger$decodePunctuation(Component message, CallbackInfo ci) {
        if (Booger.moduleManager == null) return;

        PunctuationModule module = Booger.moduleManager.getModuleByClass(PunctuationModule.class);
        if (module != null && module.receive(message.getString())) {
            ci.cancel();
        }
    }
}
