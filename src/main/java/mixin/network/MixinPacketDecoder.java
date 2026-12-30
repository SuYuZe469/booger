package mixin.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import studio.booger.features.modules.misc.NoPacketModule;
import net.minecraft.network.PacketDecoder;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(PacketDecoder.class)
public class MixinPacketDecoder {

    @WrapMethod(method = "decode")
    private void booger$safeDecode(ChannelHandlerContext ctx, ByteBuf buf, List<Object> out,
                                     Operation<Void> original) {
        if (!NoPacketModule.antiDecodeKick()) {
            original.call(ctx, buf, out);
            return;
        }
        try {
            original.call(ctx, buf, out);
        } catch (Throwable t) {

            if (buf.isReadable()) {
                buf.skipBytes(buf.readableBytes());
            }
            if (NoPacketModule.decodeLog()) {
                Throwable root = t;
                while (root.getCause() != null && root.getCause() != root) root = root.getCause();
                String msg = String.valueOf(t.getMessage());
                System.err.println("[NoPacket] Dropped undecodable packet: "
                        + (msg.length() > 200 ? msg.substring(0, 200) + "..." : msg)
                        + " | cause: " + root.getClass().getSimpleName());
            }
        }
    }
}
