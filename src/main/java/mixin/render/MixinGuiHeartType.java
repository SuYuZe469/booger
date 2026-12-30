package mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import studio.booger.handler.RenderHandler;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@MixinObfuscate
@Mixin(Gui.class)
public class MixinGuiHeartType {
    @ModifyExpressionValue(
            method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui$HeartType;forPlayer(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/client/gui/Gui$HeartType;")
    )
    private @Coerce Object booger$normalHearts(@Coerce Object originalType) {
        return RenderHandler.handleHeartType(originalType);
    }
}
