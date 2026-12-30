package mixin.network;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import studio.booger.Booger;
import studio.booger.event.impl.network.PacketEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(Connection.class)
public class MixinConnection {

    @Shadow
    private Channel channel;
    @Shadow
    @Final
    private PacketFlow receiving;

    @Inject(method = "channelRead0", at = @At("HEAD"), cancellable = true)
    public void channelRead0(ChannelHandlerContext chc, Packet<?> packet, CallbackInfo ci) {
        if (this.channel.isOpen() && packet != null) {
            try {
                if (EVENT_BUS.post(new PacketEvent.Receive(packet))) {
                    ci.cancel();
                }
            } catch (Exception ignored) {
            }
        }
    }

    @Inject(method = "exceptionCaught", at = @At("HEAD"), cancellable = true)
    private void booger$ignoreMalformedTranslatedItemHover(ChannelHandlerContext context, Throwable throwable,
                                                            CallbackInfo ci) {
        if (!isMalformedTranslatedItemHover(throwable)) return;

        Booger.LOGGER.warn("Dropped malformed translated system-chat item hover to keep the connection alive");
        ci.cancel();
    }

    private static boolean isMalformedTranslatedItemHover(Throwable throwable) {
        boolean systemChat = false;
        boolean unknownRegistryValue = false;
        boolean itemHover = false;

        for (Throwable current = throwable; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message == null) continue;

            String value = message.toLowerCase(Locale.ROOT);
            systemChat |= value.contains("clientbound/minecraft:system_chat");
            unknownRegistryValue |= value.contains("failed to get element minecraft:");
            itemHover |= value.contains("hover_event") && value.contains("enchantments");
        }

        return systemChat && unknownRegistryValue && itemHover;
    }

    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void sendPacket(Packet<?> packet, ChannelFutureListener callbacks, boolean flush, CallbackInfo ci) {
        if (this.receiving != PacketFlow.CLIENTBOUND) return;
        if (packet instanceof net.minecraft.network.protocol.game.ServerboundInteractPacket interaction) {
            var accessor=(mixin.network.AccessorServerboundInteractPacket)interaction;
            if (accessor.booger$getAction().getType()==net.minecraft.network.protocol.game.ServerboundInteractPacket.ActionType.ATTACK) {
                var client=net.minecraft.client.Minecraft.getInstance();
                var target=client.level==null?null:client.level.getEntity(accessor.booger$getEntityId());
            }
        }
        try {
            if (EVENT_BUS.post(new PacketEvent.Send(packet))) {
                ci.cancel();
            }
        } catch (Exception ignored) {
        }
    }

}
