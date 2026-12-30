package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.*;
import org.lwjgl.glfw.GLFW;

public class GodModeModule extends Module {
    public static GodModeModule INSTANCE;

    public final Setting<Boolean> autoRespawn = bool("AutoRespawn", false);
    public final Setting<Boolean> moveGhost = bool("MoveGhost", true);
    public final Setting<Integer> burstPackets = num("BurstPackets", 1, 1, 50, 1);
    public final Setting<Boolean> cancelTeleport = bool("CancelTeleport", true);

    public final Setting<Bind> exitGhostKey = key("ExitGhost", Bind.keyboard(GLFW.GLFW_KEY_G));

    private double savedDeathX, savedDeathY, savedDeathZ;
    private double ghostX, ghostY, ghostZ;
    private boolean hasSavedDeath = false;

    private boolean isDead = false;
    private boolean isGhost = false;
    private boolean waitingRespawn = false;
    private int pendingTeleportId = -1;

    public GodModeModule() {
        super("GodMode", "Continuously floods offset position packets (+1337 X/Z) upon death.", Category.MISC);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        clearGhostVariables();
    }

    @Override
    public void onDisable() {
        performFullRecovery();
    }

    @Subscribe
    public void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        LocalPlayer player = mc.player;
        if (player == null) return;

        if (player.tickCount >= 20) {
            boolean isReallyDead = (mc.screen instanceof DeathScreen) || (!player.isAlive() && player.getHealth() <= 0.0F);
            if (isReallyDead) {
                if (!isDead && !isGhost && !waitingRespawn) {
                    saveDeathCoords(player);
                    isDead = true;

                    burstDeathPositions();

                    if (autoRespawn.getValue()) {
                        sendPacket(new ServerboundClientCommandPacket(
                                ServerboundClientCommandPacket.Action.PERFORM_RESPAWN
                        ));
                        waitingRespawn = true;
                    }
                }
            }
        }

        if (isGhost && exitGhostKey.getValue() != null && exitGhostKey.getValue().isDown()) {
            exitGhostState();
            return;
        }

        if (hasSavedDeath && (isDead || waitingRespawn || isGhost)) {
            burstDeathPositions();
        }

        if (!isGhost) return;

        forceClientPosition(ghostX, ghostY, ghostZ);

        if (moveGhost.getValue()) {
            updateGhostPosition();
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ClientboundLoginPacket) {
            clearGhostVariables();
            return;
        }

        if (nullCheck()) return;

        if (event.getPacket() instanceof ClientboundRespawnPacket) {
            if (hasSavedDeath && (isDead || waitingRespawn)) {
                burstDeathPositions();
            } else if (!isDead && !waitingRespawn && !isGhost) {
                clearGhostVariables();
            }
        }

        if (event.getPacket() instanceof ClientboundPlayerPositionPacket pkt) {
            if (waitingRespawn || isGhost || isDead) {
                if (cancelTeleport.getValue()) {
                    pendingTeleportId = pkt.id();
                    event.cancel();

                    isGhost = true;
                    waitingRespawn = false;
                    isDead = false;

                    burstDeathPositions();
                    forceClientPosition(ghostX, ghostY, ghostZ);

                    mc.execute(() -> {
                        if (mc.screen instanceof DeathScreen) {
                            mc.setScreen(null);
                        }
                    });
                }
            }
        }
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) return;

        if (event.getPacket() instanceof ServerboundClientCommandPacket packet) {
            if (packet.getAction() == ServerboundClientCommandPacket.Action.PERFORM_RESPAWN) {
                if (!hasSavedDeath && mc.player != null) {
                    saveDeathCoords(mc.player);
                }
                isDead = true;
                waitingRespawn = true;
                burstDeathPositions();
            }
        }

        if (event.getPacket() instanceof ServerboundAcceptTeleportationPacket) {
            if (isGhost && cancelTeleport.getValue()) {
                event.cancel();
            }
        }
    }

    private void burstDeathPositions() {
        ClientPacketListener connection = mc.getConnection();
        if (connection == null || mc.player == null || !hasSavedDeath) return;

        double targetX = savedDeathX + 1337.0;
        double targetY = savedDeathY;
        double targetZ = savedDeathZ + 1337.0;

        int count = burstPackets.getValue();
        for (int i = 0; i < count; i++) {
            connection.send(new ServerboundMovePlayerPacket.PosRot(
                    targetX, targetY, targetZ,
                    mc.player.getYRot(),
                    mc.player.getXRot(),
                    true,
                    mc.player.horizontalCollision
            ));
        }
    }

    private void saveDeathCoords(LocalPlayer player) {
        savedDeathX = player.getX();
        savedDeathY = player.getY();
        savedDeathZ = player.getZ();

        ghostX = savedDeathX;
        ghostY = savedDeathY;
        ghostZ = savedDeathZ;

        hasSavedDeath = true;
    }

    private void exitGhostState() {
        ClientPacketListener connection = mc.getConnection();
        if (mc.player == null || connection == null) {
            clearGhostVariables();
            return;
        }

        int teleportId = pendingTeleportId;
        double targetX = ghostX;
        double targetY = ghostY;
        double targetZ = ghostZ;

        clearGhostVariables();

        if (teleportId != -1) {

            connection.send(new ServerboundAcceptTeleportationPacket(teleportId));

            for (int i = 0; i < 3; i++) {
                connection.send(new ServerboundMovePlayerPacket.PosRot(
                        targetX, targetY, targetZ,
                        mc.player.getYRot(),
                        mc.player.getXRot(),
                        true,
                        mc.player.horizontalCollision
                ));
            }
        }

        forceClientPosition(targetX, targetY, targetZ);
    }

    private void performFullRecovery() {
        exitGhostState();
    }

    private void forceClientPosition(double x, double y, double z) {
        if (mc.player == null) return;
        mc.player.setPos(x, y, z);
        mc.player.setDeltaMovement(0, 0, 0);
        mc.player.fallDistance = 0.0f;
        mc.player.xo = x;
        mc.player.yo = y;
        mc.player.zo = z;
        mc.player.setOnGround(true);
    }

    private void updateGhostPosition() {
        if (mc.player == null) return;
        float yaw = mc.player.getYRot();
        double radYaw = Math.toRadians(yaw);
        double speed = 0.2;

        if (mc.options.keyUp.isDown()) {
            ghostX -= Math.sin(radYaw) * speed;
            ghostZ += Math.cos(radYaw) * speed;
        }
        if (mc.options.keyDown.isDown()) {
            ghostX += Math.sin(radYaw) * speed;
            ghostZ += Math.cos(radYaw) * speed;
        }
        if (mc.options.keyLeft.isDown()) {
            ghostX += Math.cos(radYaw) * speed;
            ghostZ += Math.sin(radYaw) * speed;
        }
        if (mc.options.keyRight.isDown()) {
            ghostX -= Math.cos(radYaw) * speed;
            ghostZ -= Math.sin(radYaw) * speed;
        }
        if (mc.options.keyJump.isDown()) {
            ghostY += speed;
        }
        if (mc.options.keyShift.isDown()) {
            ghostY -= speed;
        }
    }

    private void sendPosition(double x, double y, double z) {
        ClientPacketListener connection = mc.getConnection();
        if (connection == null || mc.player == null) return;
        connection.send(new ServerboundMovePlayerPacket.PosRot(
                x, y, z,
                mc.player.getYRot(),
                mc.player.getXRot(),
                true,
                mc.player.horizontalCollision
        ));
    }

    private void sendPacket(net.minecraft.network.protocol.Packet<?> packet) {
        ClientPacketListener connection = mc.getConnection();
        if (connection != null) {
            connection.send(packet);
        }
    }

    private void clearGhostVariables() {
        isDead = false;
        isGhost = false;
        waitingRespawn = false;
        hasSavedDeath = false;
        pendingTeleportId = -1;
        ghostX = ghostY = ghostZ = 0;
        savedDeathX = savedDeathY = savedDeathZ = 0;
    }

    public boolean isGhost() {
        return isGhost;
    }
}
