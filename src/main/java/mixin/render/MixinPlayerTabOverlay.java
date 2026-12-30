package mixin.render;

import studio.booger.Booger;
import studio.booger.features.modules.misc.FriendModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(PlayerTabOverlay.class)
public class MixinPlayerTabOverlay {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void booger$colorFriendName(PlayerInfo playerInfo, CallbackInfoReturnable<Component> cir) {
        String name = playerInfo.getProfile().name();
        Component original = cir.getReturnValue();
        Component result = original;

        MutableComponent clientPrefix = Component.empty();
        boolean hasClientPrefix = false;
        if (Booger.yegouManager != null && Booger.yegouManager.isYegou(name)) {
            clientPrefix.append(Component.literal("[野狗] ").withStyle(ChatFormatting.RED));
            hasClientPrefix = true;
        }
        if (hasClientPrefix) {
            result = clientPrefix.append(original != null ? original.copy() : Component.literal(name));
        }

        if (FriendModule.isTabFriend(name)) {
            result = result.copy().withStyle(ChatFormatting.GREEN);
        }

        if (result != original) {
            cir.setReturnValue(result);
        }
    }
}
