package mixin.render.gui;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

import java.util.stream.Stream;

@MixinObfuscate
@Mixin(PlayerTabOverlay.class)
public abstract class MixinPlayerTabOverlay {
    @ModifyConstant(method = "getPlayerInfos", constant = @Constant(longValue = 80L), require = 0)
    private long booger$modifyTabLimit(long original) {
        return 1000L;
    }
    @Redirect(
            method = "getPlayerInfos",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/stream/Stream;limit(J)Ljava/util/stream/Stream;"
            ),
            require = 0
    )
    private <T> Stream<T> booger$redirectTabLimit(Stream<T> stream, long originalLimit) {
        return stream.limit(1000L);
    }
}
