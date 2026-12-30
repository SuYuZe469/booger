package mixin.network;

import studio.booger.features.modules.movement.AccelerationModule;
import studio.booger.features.modules.movement.VelocityModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(ClientPacketListener.class)
public class MixinClientPacketListener {

    @Unique
    private Vec3 booger$velocityBeforeExplosion = null;

    @Inject(method = "handleExplosion", at = @At("HEAD"))
    private void booger$onExplosionHead(ClientboundExplodePacket packet, CallbackInfo ci) {
        AccelerationModule.onDistanceFixExplosion(packet);

        if (VelocityModule.INSTANCE != null && VelocityModule.INSTANCE.isEnabled() && VelocityModule.INSTANCE.explosions.getValue()) {
            if (VelocityModule.INSTANCE.mode.getValue() == VelocityModule.Mode.Cancel) {
                if (Minecraft.getInstance().player != null) {
                    this.booger$velocityBeforeExplosion = Minecraft.getInstance().player.getDeltaMovement();
                }
            }
            else if (VelocityModule.INSTANCE.mode.getValue() == VelocityModule.Mode.Modify) {
                VelocityModule.handleTranslatedExplosion(packet);
            }
        }
    }

    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void booger$onExplosionTail(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (VelocityModule.INSTANCE != null && VelocityModule.INSTANCE.isEnabled() && VelocityModule.INSTANCE.explosions.getValue()) {
            if (VelocityModule.INSTANCE.mode.getValue() == VelocityModule.Mode.Cancel) {
                if (Minecraft.getInstance().player != null && this.booger$velocityBeforeExplosion != null) {
                    Minecraft.getInstance().player.setDeltaMovement(this.booger$velocityBeforeExplosion);
                }
            }
        }
        this.booger$velocityBeforeExplosion = null;
    }

    @Inject(method = "handleSetEntityMotion", at = @At("HEAD"), cancellable = true)
    private void booger$translatedEntityMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        if (VelocityModule.handleTranslatedEntityMotion(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUpdateAttributes", at = @At("TAIL"))
    private void booger$removeSlownessAttribute(ClientboundUpdateAttributesPacket packet, CallbackInfo ci) {
        studio.booger.handler.NetworkHandler.handleUpdateAttributes(packet);
    }

    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void booger$sendChat(String content, CallbackInfo ci) {
        if (studio.booger.handler.NetworkHandler.handleSendChat(content)) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "sendChat", at = @At("HEAD"), argsOnly = true)
    private String booger$appendChatPrefix(String message) {
        return studio.booger.handler.NetworkHandler.handleAppendChatPrefix(message);
    }
}
