package mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import studio.booger.features.modules.client.AntiCrashModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(Minecraft.class)
public class MixinMinecraftAntiCrash {
    @WrapMethod(method = "runTick")
    private void booger$recoverRunTick(boolean tick, Operation<Void> original) {
        try {
            original.call(tick);
        } catch (Throwable throwable) {
            if (!AntiCrashModule.recover((Minecraft) (Object) this, throwable)) {
                if (throwable instanceof Error error) throw error;
                throw new RuntimeException(throwable);
            }
        }
    }
}
