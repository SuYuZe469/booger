package mixin.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinObfuscate
@Mixin(ClientLevel.class)
public interface
AccessorClientLevel {
    @Accessor("blockStatePredictionHandler")
    BlockStatePredictionHandler booger$getBlockStatePredictionHandler();
}
