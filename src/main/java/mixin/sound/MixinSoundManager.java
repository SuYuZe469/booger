package mixin.sound;

import studio.booger.features.modules.misc.NoSoundModule;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(SoundManager.class)
public class MixinSoundManager {

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void booger$onPlaySound(SoundInstance soundInstance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (soundInstance == null || soundInstance.getIdentifier() == null) {
            return;
        }
        String soundPath = soundInstance.getIdentifier().getPath();

        if (NoSoundModule.shouldMute(soundPath)) {
            cir.setReturnValue(null);
        }
    }
}
