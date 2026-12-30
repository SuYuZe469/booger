package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RenderUtil;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

@Oa7hInclude
public class BlinkModule extends Module {
    public enum Mode { MANUAL, PULSE, SLOW_RELEASE }

    public final Setting<Mode> mode = mode("Mode", Mode.PULSE);
    public final Setting<Integer> maxPackets = num("MaxPackets", 10, 10, 300);
    public final Setting<Integer> pulseDelay = num("PulseDelay", 12, 5, 100);
    public final Setting<Boolean> cancel = bool("CancelOnDisable", false);
    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> fillColor = color("FillColor", 80, 255, 217, 27);
    public final Setting<Color> outlineColor = color("OutlineColor", 120, 245, 255, 220);
    public final Setting<Boolean> filled = bool("Filled", true);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Float> lineWidth = num("LineWidth", 1.5f, 0.5f, 5.0f, 0.1f);

    private final Queue<Packet<?>> packetQueue = new ConcurrentLinkedQueue<>();
    private boolean ghostActive;
    private double ghostX;
    private double ghostY;
    private double ghostZ;
    private float ghostYaw;
    private float ghostPitch;
    private double targetX;
    private double targetY;
    private double targetZ;
    private float targetYaw;
    private float targetPitch;
    private boolean targetOnGround;
    private int pulseTicks;
    private boolean sending;

    public BlinkModule() {
        super("Blink", "Buffers movement packets to simulate fake lag and instant teleportation.", Category.PLAYER);
        pulseDelay.setVisibility(v -> mode.getValue() == Mode.PULSE);
        fillColor.setVisibility(v -> filled.getValue());
        outlineColor.setVisibility(v -> outline.getValue());
        lineWidth.setVisibility(v -> outline.getValue());
    }

    @Override
    public void onEnable() {
        packetQueue.clear();
        pulseTicks = 0;
        sending = false;
        ghostActive = mc.player != null && mc.level != null && render.getValue();
        if (ghostActive) {
            ghostX = mc.player.getX();
            ghostY = mc.player.getY();
            ghostZ = mc.player.getZ();
            ghostYaw = mc.player.getYRot();
            ghostPitch = mc.player.getXRot();
            setTarget(mc.player);
        }
    }

    @Override
    public void onDisable() {
        ghostActive = false;
        if (cancel.getValue()) packetQueue.clear();
        else flushPackets();
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            ghostActive = false;
            packetQueue.clear();
            return;
        }

        updateGhost();

        if (mode.getValue() == Mode.PULSE) {
            pulseTicks++;
            if (pulseTicks >= pulseDelay.getValue()) {
                flushPackets();
                pulseTicks = 0;
                setTarget(mc.player);
            }
            return;
        }

        if (mode.getValue() == Mode.MANUAL && packetQueue.size() >= maxPackets.getValue()) disable();
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck() || sending) return;
        if (!(event.getPacket() instanceof ServerboundMovePlayerPacket packet)) return;

        if (mode.getValue() == Mode.SLOW_RELEASE && packetQueue.size() >= maxPackets.getValue()) {
            Packet<?> oldPacket = packetQueue.poll();
            if (oldPacket instanceof ServerboundMovePlayerPacket moveOld && mc.player.connection != null) {
                sending = true;
                try {
                    mc.player.connection.send(moveOld);
                    updateTarget(moveOld);
                } finally {
                    sending = false;
                }
            }
        }

        packetQueue.add(packet);
        event.cancel();
    }

    @Override
    public void onRender3D(Render3DEvent event) {
        if (!ghostActive || !render.getValue() || nullCheck()) return;
        if (mc.options.getCameraType().isFirstPerson() && distanceToGhost(mc.player) <= 1.0) return;

        Color fill = filled.getValue() ? fillColor.getValue() : new Color(0, 0, 0, 0);
        Color line = outline.getValue() ? outlineColor.getValue() : new Color(0, 0, 0, 0);
        if (fill.getAlpha() <= 0 && line.getAlpha() <= 0) return;

        PoseStack pose = event.getMatrix();
        Vec3 camera = mc.gameRenderer.getMainCamera().position();
        pose.pushPose();
        pose.translate(ghostX - camera.x, ghostY - camera.y, ghostZ - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(-ghostYaw));
        pose.translate(-(ghostX - camera.x), -(ghostY - camera.y), -(ghostZ - camera.z));
        renderMannequin(pose, fill, line);
        pose.popPose();
    }

    private void flushPackets() {
        if (mc.player == null || mc.player.connection == null || packetQueue.isEmpty()) return;
        sending = true;
        try {
            while (!packetQueue.isEmpty()) mc.player.connection.send(packetQueue.poll());
        } finally {
            sending = false;
        }
    }

    private void setTarget(Player player) {
        targetX = player.getX();
        targetY = player.getY();
        targetZ = player.getZ();
        targetYaw = player.getYRot();
        targetPitch = player.getXRot();
        targetOnGround = player.onGround();
    }

    private void updateTarget(ServerboundMovePlayerPacket packet) {
        targetX = packet.getX(targetX);
        targetY = packet.getY(targetY);
        targetZ = packet.getZ(targetZ);
        targetYaw = packet.getYRot(targetYaw);
        targetPitch = packet.getXRot(targetPitch);
        targetOnGround = packet.isOnGround();
    }

    private void updateGhost() {
        if (!ghostActive) return;
        double previousX = ghostX;
        double previousY = ghostY;
        double previousZ = ghostZ;
        ghostX = Mth.lerp(0.35, previousX, targetX);
        ghostY = Mth.lerp(0.35, previousY, targetY);
        ghostZ = Mth.lerp(0.35, previousZ, targetZ);
        if (Math.abs(ghostX - targetX) < 0.002) ghostX = targetX;
        if (Math.abs(ghostY - targetY) < 0.002) ghostY = targetY;
        if (Math.abs(ghostZ - targetZ) < 0.002) ghostZ = targetZ;
        ghostYaw = Mth.rotLerp(0.35f, ghostYaw, targetYaw);
        ghostPitch = Mth.rotLerp(0.35f, ghostPitch, targetPitch);
    }

    private double distanceToGhost(Player player) {
        return Math.sqrt(player.distanceToSqr(ghostX, ghostY, ghostZ));
    }

    private void renderMannequin(PoseStack pose, Color fill, Color line) {
        renderBox(pose, new AABB(ghostX - 0.22, ghostY + 0.72, ghostZ - 0.12,
                ghostX + 0.22, ghostY + 1.42, ghostZ + 0.12), fill, line);
        renderBox(pose, new AABB(ghostX - 0.34, ghostY + 0.72, ghostZ - 0.10,
                ghostX - 0.22, ghostY + 1.40, ghostZ + 0.10), fill, line);
        renderBox(pose, new AABB(ghostX + 0.22, ghostY + 0.72, ghostZ - 0.10,
                ghostX + 0.34, ghostY + 1.40, ghostZ + 0.10), fill, line);
        renderBox(pose, new AABB(ghostX - 0.21, ghostY, ghostZ - 0.10,
                ghostX - 0.01, ghostY + 0.72, ghostZ + 0.10), fill, line);
        renderBox(pose, new AABB(ghostX + 0.01, ghostY, ghostZ - 0.10,
                ghostX + 0.21, ghostY + 0.72, ghostZ + 0.10), fill, line);

        Vec3 camera = mc.gameRenderer.getMainCamera().position();
        pose.pushPose();
        pose.translate(ghostX - camera.x, ghostY + 1.42 - camera.y, ghostZ - camera.z);
        pose.mulPose(Axis.XP.rotationDegrees(ghostPitch));
        pose.translate(-(ghostX - camera.x), -(ghostY + 1.42 - camera.y), -(ghostZ - camera.z));
        renderBox(pose, new AABB(ghostX - 0.24, ghostY + 1.42, ghostZ - 0.24,
                ghostX + 0.24, ghostY + 1.90, ghostZ + 0.24), fill, line);
        pose.popPose();
    }

    private void renderBox(PoseStack pose, AABB box, Color fill, Color line) {
        if (fill.getAlpha() > 0) RenderUtil.drawBoxFilled(pose, box, fill);
        if (line.getAlpha() > 0) RenderUtil.drawBox(pose, box, line, lineWidth.getValue());
    }

    @Override
    public String getInfo() {
        return Integer.toString(packetQueue.size());
    }
}
