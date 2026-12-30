package studio.booger.features.modules.movement;

import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec2;

import java.util.Random;

public class BurrowMoveModule extends Module {
    public final Setting<Double> speed = num("Speed", 15.0, 0.0, 20.0, 1.0);
    public final Setting<Boolean> antiSlowFalling = bool("AntiSlowFalling", true);
    public final Setting<AntiSlowFallingMode> antiSlowFallingMode = mode("ASFMode", AntiSlowFallingMode.NCP_ALIGN);
    public final Setting<Double> asfPushUp = num("ASFPushUp", 0.2, 0.01, 0.2, 0.001);
    public final Setting<Double> asfPushDown = num("ASFPushDown", 0.2, 0.01, 0.2, 0.001);
    public final Setting<Integer> asfPushDelay = num("ASFPushDelay", 8, 1, 50);
    public final Setting<Boolean> asfExtraPackets = bool("ASFExtraPackets", true);
    public final Setting<Double> asfAlignY = num("ASFAlignY", 0.001, 0.001, 0.1, 0.000001);
    public final Setting<Boolean> asfAutoJump = bool("ASFAutoJump", true);
    public final Setting<Double> asfJumpHeight = num("ASFJumpHeight", 0.11, 0.01, 0.42, 0.01);
    public final Setting<Boolean> asfAutoSneak = bool("ASFAutoSneak", true);

    private boolean asfWasActive;
    private boolean asfSneakForced;
    private int asfPushSequenceCounter;
    private boolean asfInPushSequence;
    private Random asfRandom = new Random();

    public BurrowMoveModule() {
        super("BurrowMove", "Moves freely while inside a block.", Category.MOVEMENT);
        antiSlowFallingMode.setVisibility(value -> antiSlowFalling.getValue());
        asfPushUp.setVisibility(value -> usesOffsetPackets());
        asfPushDown.setVisibility(value -> usesOffsetPackets());
        asfPushDelay.setVisibility(value -> usesOffsetPackets());
        asfExtraPackets.setVisibility(value -> usesOffsetPackets());
        asfAlignY.setVisibility(value -> usesNcpAlign());
        asfAutoJump.setVisibility(value -> usesNcpAlign());
        asfJumpHeight.setVisibility(value -> usesNcpAlign() && asfAutoJump.getValue());
        asfAutoSneak.setVisibility(value -> antiSlowFalling.getValue());
    }

    @Override
    public void onEnable() {
        asfWasActive = false;
        asfSneakForced = false;
        asfInPushSequence = false;
        asfPushSequenceCounter = 0;
        asfRandom = new Random();
    }

    @Override
    public void onDisable() {
        if (asfWasActive) sendNormalPacket();
        if (asfSneakForced) forceSneak(false);
        asfWasActive = false;
        asfInPushSequence = false;
        asfPushSequenceCounter = 0;
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (nullCheck() || !isInsideBlock()) return;

        double moveSpeed = 0.002873 * speed.getValue();
        Vec2 input = mc.player.input.getMoveVector();
        double forward = input.y;
        double strafe = input.x;
        double yaw = mc.player.getYRot();
        if (forward == 0.0 && strafe == 0.0) {
            event.setX(0.0);
            event.setZ(0.0);
            return;
        }

        if (forward != 0.0 && strafe != 0.0) {
            forward *= Math.sin(Math.PI / 4.0);
            strafe *= Math.cos(Math.PI / 4.0);
        }
        double radians = Math.toRadians(yaw);
        event.setX(forward * moveSpeed * -Math.sin(radians) + strafe * moveSpeed * Math.cos(radians));
        event.setZ(forward * moveSpeed * Math.cos(radians) - strafe * moveSpeed * -Math.sin(radians));
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || !antiSlowFalling.getValue()) return;

        if (mc.player.getEffect(MobEffects.SLOW_FALLING) != null && isInsideBlock()) {
            handleActiveSlowFalling();
        } else {
            handleInactiveSlowFalling();
        }

        if (asfSneakForced && !mc.options.keyShift.isDown()) {
            mc.options.keyShift.setDown(true);
        }
    }

    @Override
    public String getInfo() {
        return antiSlowFalling.getValue() && asfWasActive ? "ASF:" + antiSlowFallingMode.getValue() : null;
    }

    private void handleActiveSlowFalling() {
        if (!asfWasActive) {
            asfWasActive = true;
            asfPushSequenceCounter = 0;
            asfInPushSequence = false;
            if (asfAutoSneak.getValue()) forceSneak(true);
            if (antiSlowFallingMode.getValue() == AntiSlowFallingMode.SEND_OFFSET_PACKET) {
                sendNormalPacket();
                executePushSequence();
                asfInPushSequence = true;
            }
        }

        if (antiSlowFallingMode.getValue() == AntiSlowFallingMode.SEND_OFFSET_PACKET) {
            if (asfInPushSequence && asfPushSequenceCounter++ >= asfPushDelay.getValue()) {
                executePushSequence();
                asfPushSequenceCounter = 0;
            }
        } else {
            executeNcpAlign();
        }
    }

    private void handleInactiveSlowFalling() {
        if (asfWasActive) {
            sendNormalPacket();
            if (asfAutoSneak.getValue() && asfSneakForced) forceSneak(false);
            asfWasActive = false;
            asfInPushSequence = false;
        }
        asfPushSequenceCounter = 0;
    }

    private void executeNcpAlign() {
        if (asfAutoJump.getValue() && isPlayerMoving() && mc.player.onGround()) {
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, asfJumpHeight.getValue(), mc.player.getDeltaMovement().z);
            return;
        }

        double offset = asfAlignY.getValue();
        double y = mc.player.getY();
        double alignedY = Math.floor(y / offset) * offset;
        double difference = y - alignedY;
        if (difference > offset * 0.6 && difference < 0.05) {
            mc.player.setPos(mc.player.getX(), alignedY, mc.player.getZ());
            sendPosition(mc.player.getX(), alignedY, mc.player.getZ(), mc.player.onGround());
        }
    }

    private void executePushSequence() {
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        double up = asfPushUp.getValue();
        double down = asfPushDown.getValue();

        sendPosition(x, y + up, z, false);
        if (asfRandom.nextBoolean()) {
            mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(
                    mc.player.getYRot(), mc.player.getXRot(), false, mc.player.horizontalCollision));
        }
        sendPosition(x, y - down, z, true);

        if (asfExtraPackets.getValue()) {
            int extraCount = asfRandom.nextInt(3);
            for (int index = 0; index < extraCount; index++) {
                double offsetX = (asfRandom.nextDouble() - 0.5) * up * 0.3;
                double offsetZ = (asfRandom.nextDouble() - 0.5) * up * 0.3;
                double offsetY = asfRandom.nextBoolean()
                        ? asfRandom.nextDouble() * up * 0.5
                        : -asfRandom.nextDouble() * down * 0.3;
                boolean onGround = asfRandom.nextDouble() < 0.3;
                sendPosition(x + offsetX, y + offsetY, z + offsetZ, onGround);
                if (asfRandom.nextFloat() < 0.4f) {
                    mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(
                            mc.player.getYRot() + (asfRandom.nextFloat() - 0.5f) * 10.0f,
                            mc.player.getXRot() + (asfRandom.nextFloat() - 0.5f) * 10.0f,
                            onGround, mc.player.horizontalCollision));
                }
            }
        }
        sendPosition(x, y - down * 0.2, z, true);
    }

    private void sendNormalPacket() {
        if (nullCheck()) return;
        sendPosition(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.onGround());
    }

    private void sendPosition(double x, double y, double z, boolean onGround) {
        if (mc.player == null || mc.player.connection == null) return;
        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, mc.player.horizontalCollision));
    }

    private void forceSneak(boolean pressed) {
        if (mc.options == null) return;
        mc.options.keyShift.setDown(pressed);
        asfSneakForced = pressed;
    }

    private boolean isInsideBlock() {
        return mc.level != null && mc.level.getBlockCollisions(mc.player,
                mc.player.getBoundingBox().deflate(1.0E-7)).iterator().hasNext();
    }

    private boolean isPlayerMoving() {
        return mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown();
    }

    private boolean usesOffsetPackets() {
        return antiSlowFalling.getValue() && antiSlowFallingMode.getValue() == AntiSlowFallingMode.SEND_OFFSET_PACKET;
    }

    private boolean usesNcpAlign() {
        return antiSlowFalling.getValue() && antiSlowFallingMode.getValue() == AntiSlowFallingMode.NCP_ALIGN;
    }

    public enum AntiSlowFallingMode {
        SEND_OFFSET_PACKET,
        NCP_ALIGN
    }
}
