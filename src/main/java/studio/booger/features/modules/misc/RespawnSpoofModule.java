package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

public class RespawnSpoofModule extends Module {
    public static RespawnSpoofModule INSTANCE;

    public final Setting<Boolean> autoRespawn = bool("AutoRespawn", false);
    public final Setting<Integer> respawnDelay = num("RespawnDelay", 5, 1, 20, 1);

    public final Setting<Integer> sendExtraPos = num("SendExtraPos", 10, 5, 20, 1);

    public final Setting<Integer> sendTick = num("SendTick", 18, 1, 100, 1);

    private volatile double deathX;
    private volatile double deathY;
    private volatile double deathZ;

    private volatile float deathYaw;
    private volatile float deathPitch;

    private volatile boolean deathOnGround;
    private volatile boolean deathHorizontalCollision;

    private volatile boolean isDead;
    private volatile boolean pendingRespawn;
    private volatile boolean waitingRespawn;

    private volatile int respawnDelayTicks;
    private volatile int sendTicksLeft;

    public RespawnSpoofModule() {
        super("RespawnSpoof", "Respawns at the death position by asserting death coords after respawn.", Category.MISC);
        INSTANCE = this;

        respawnDelay.setVisibility(v -> autoRespawn.getValue());
    }

    @Oa7hExclude
    @Override
    public void onEnable() {
        resetState();
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        resetState();
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ClientboundLoginPacket) {
            resetState();
            return;
        }

        if (event.getPacket() instanceof ClientboundPlayerCombatKillPacket packet) {
            LocalPlayer player = mc.player;
            if (player == null || packet.playerId() != player.getId()) return;

            deathX = player.getX();
            deathY = player.getY();
            deathZ = player.getZ();
            deathYaw = player.getYRot();
            deathPitch = player.getXRot();
            deathOnGround = player.onGround();
            deathHorizontalCollision = player.horizontalCollision;

            isDead = true;
            pendingRespawn = autoRespawn.getValue();
            waitingRespawn = false;
            respawnDelayTicks = 0;
            sendTicksLeft = 0;
            return;
        }

        if (event.getPacket() instanceof ClientboundRespawnPacket) {

            if (!isDead && !waitingRespawn && sendTicksLeft <= 0) {
                resetState();
            }
        }
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        if (!(event.getPacket() instanceof ServerboundClientCommandPacket packet)) return;
        if (packet.getAction() != ServerboundClientCommandPacket.Action.PERFORM_RESPAWN) return;
        if (!isDead) return;

        pendingRespawn = false;
        waitingRespawn = true;
        sendTicksLeft = sendTick.getValue();
    }

    @Oa7hExclude
    @Subscribe
    private void onTick(TickEvent.Post event) {
        if (nullCheck()) return;

        if (pendingRespawn && isDead && !waitingRespawn) {
            if (++respawnDelayTicks < respawnDelay.getValue()) return;
            respawnDelayTicks = 0;
            send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            return;
        }

        if (waitingRespawn && sendTicksLeft > 0) {
            sendDeathPositions();
            sendTicksLeft--;

            if (sendTicksLeft <= 0) {
                finishSpoof();
            }
        }
    }

    @Oa7hExclude
    private void sendDeathPositions() {
        ClientPacketListener connection = mc.getConnection();
        if (connection == null) return;

        for (int i = 0; i < sendExtraPos.getValue(); i++) {
            connection.send(new ServerboundMovePlayerPacket.PosRot(
                    deathX, deathY, deathZ,
                    deathYaw, deathPitch,
                    deathOnGround, deathHorizontalCollision
            ));
        }
    }

    @Oa7hExclude
    private void send(ServerboundClientCommandPacket packet) {
        ClientPacketListener connection = mc.getConnection();
        if (connection != null) {
            connection.send(packet);
        }
    }

    private void finishSpoof() {
        isDead = false;
        pendingRespawn = false;
        waitingRespawn = false;
        respawnDelayTicks = 0;
        sendTicksLeft = 0;
    }

    private void resetState() {
        isDead = false;
        pendingRespawn = false;
        waitingRespawn = false;
        respawnDelayTicks = 0;
        sendTicksLeft = 0;
    }
}
