package mixin.network;

import studio.booger.features.modules.misc.NoPacketModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ClientPacketListener.class)
public class MixinClientPacketListenerNoPacket {
    @Inject(
            method = "handleMovePlayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void booger$keepLocalRotation(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        if (!NoPacketModule.blocksServerRotation()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        ci.cancel();
        float savedYaw = player.getYRot();
        float savedPitch = player.getXRot();
        float oldYaw = player.yRotO;
        float oldPitch = player.xRotO;
        PositionMoveRotation current = PositionMoveRotation.of(player);
        PositionMoveRotation applied = PositionMoveRotation.calculateAbsolute(current, packet.change(), packet.relatives());

        if (!player.isPassenger()) {
            PositionMoveRotation previous = new PositionMoveRotation(player.oldPosition(), Vec3.ZERO, oldYaw, oldPitch);
            PositionMoveRotation previousApplied = PositionMoveRotation.calculateAbsolute(previous, packet.change(), packet.relatives());
            player.setPos(applied.position());
            player.setDeltaMovement(applied.deltaMovement());
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
            player.setOldPosAndRot(previousApplied.position(), oldYaw, oldPitch);
        }

        float serverYaw = NoPacketModule.applyServerYaw() ? applied.yRot() : savedYaw;
        float serverPitch = NoPacketModule.applyServerYaw() ? applied.xRot() : savedPitch;
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        listener.getConnection().send(new ServerboundAcceptTeleportationPacket(packet.id()));
        listener.getConnection().send(new ServerboundMovePlayerPacket.PosRot(
                player.getX(), player.getY(), player.getZ(), serverYaw, serverPitch,
                false, false
        ));
    }
}
