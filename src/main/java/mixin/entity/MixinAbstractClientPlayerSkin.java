package mixin.entity;

import studio.booger.features.modules.client.SkinModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayerSkin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void booger$skin(CallbackInfoReturnable<PlayerSkin> cir) {
        SkinModule skin = SkinModule.getInstance();
        if (skin == null || !skin.isEnabled() || Minecraft.getInstance().player != (Object) this) return;

        PlayerSkin original = cir.getReturnValue();
        boolean useSkin = skin.hasSkin() && skin.isSkinRegistered();
        boolean useCape = skin.hasCape();
        cir.setReturnValue(new PlayerSkin(
                useSkin ? skin.getSkinTexture() : original.body(),
                useCape ? skin.getCapeTexture() : original.cape(),
                useCape ? skin.getCapeTexture() : original.elytra(),
                useSkin ? skin.getModel() : original.model(),
                original.secure()
        ));
    }
}
