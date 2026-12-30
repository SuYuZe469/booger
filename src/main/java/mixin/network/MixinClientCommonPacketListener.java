package mixin.network;

import studio.booger.features.modules.client.SilentDisconnectModule;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.DisconnectionDetails;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(ClientCommonPacketListenerImpl.class)
public class MixinClientCommonPacketListener {
    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void booger$keepWorldOnServerDisconnect(DisconnectionDetails details, CallbackInfo ci) {
        if (SilentDisconnectModule.handleServerDisconnect(this, details)) ci.cancel();
    }
}
