package mixin.startup;

import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(Main.class)
public abstract class MixinMain {

    @Inject(method = "main", at = @At("HEAD"))
    private static void booger$loginPreflight(String[] args, CallbackInfo ci) {
    }

    @ModifyConstant(method = "main", constant = @Constant(intValue = 854))
    private static int didahack$defaultWindowWidth(int original) {
        return 1280;
    }

    @ModifyConstant(method = "main", constant = @Constant(intValue = 480))
    private static int didahack$defaultWindowHeight(int original) {
        return 720;
    }
}
