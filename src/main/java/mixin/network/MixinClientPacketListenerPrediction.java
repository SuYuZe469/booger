package mixin.network;

import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerPrediction {
    @Shadow @Final
    private ClientLevel level;

    @Inject(
            method = "handleMoveEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void booger$captureRemoteMove(ClientboundMoveEntityPacket packet, CallbackInfo ci) {
        if (level == null || !packet.hasPosition()) return;
        Entity entity = packet.getEntity(level);
        if (!(entity instanceof RemotePlayer remote)) return;

        VecDeltaCodec codec = remote.getPositionCodec();
        Vec3 previousTarget = codec.getBase();
        Vec3 target = codec.decode(packet.getXa(), packet.getYa(), packet.getZa());
        RemotePredictionTracker.capture(remote, previousTarget, target);
    }

    @Inject(
            method = "handleTeleportEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void booger$resetRemotePredictionOnTeleport(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        if (level == null) return;
        Entity entity = level.getEntity(packet.id());
        if (!(entity instanceof RemotePlayer remote)) return;

        PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(remote), packet.change(), packet.relatives()
        );
        RemotePredictionTracker.reset(remote, absolute.position());
    }

    @Inject(
            method = "handleEntityPositionSync",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void booger$resetRemotePredictionOnPositionSync(ClientboundEntityPositionSyncPacket packet,
                                                            CallbackInfo ci) {
        if (level == null) return;
        Entity entity = level.getEntity(packet.id());
        if (entity instanceof RemotePlayer remote) {
            RemotePredictionTracker.reset(remote, packet.values().position());
        }
    }
}
