package mixin.entity;

import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionAccess;
import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionState;
import net.minecraft.client.player.RemotePlayer;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Unique;

@MixinObfuscate
@Mixin(RemotePlayer.class)
public abstract class MixinRemotePlayerPrediction implements RemotePredictionAccess {
    @Unique
    private final RemotePredictionState booger$remotePredictionState = new RemotePredictionState();

    @Override
    public RemotePredictionState booger$getRemotePredictionState() {
        return booger$remotePredictionState;
    }
}
