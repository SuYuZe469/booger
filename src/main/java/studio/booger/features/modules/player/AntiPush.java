package studio.booger.features.modules.player;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMath;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AntiPush extends Module {

    public static AntiPush INSTANCE;

    private final Setting<Double> skipHeight = num("SkipHeight", 0.02, 0.001, 1.5, 0.001);
    private final Setting<Integer> maxPackets = num("MaxPackets", 3, 1, 10, 1);
    private final Setting<Boolean> gradualReturn = bool("GradualReturn", true);
    private final Setting<Double> stepSize = num("StepSize", 0.0624, 0.01, 1.5, 0.01);
    private final Setting<Boolean> movePause = bool("MovePause", true);

    private boolean spoofing = false;
    private double accumulatedOffset = 0.0;
    private Direction.Axis spoofAxis = null;
    private int spoofSign = 1;

    public AntiPush() {
        super("AntiPush",
                "Evades piston pushes with minimal vertical position spoofing.",
                Category.PLAYER);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        spoofing = false;
        accumulatedOffset = 0.0;
    }

    @Override
    public void onDisable() {
        spoofing = false;
        accumulatedOffset = 0.0;
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (movePause.getValue() && isMoving()) {
            resetSpoof();
            return;
        }

        if (!isInsideBlock()) {
            resetSpoof();
            return;
        }

        PistonThreat threat = findNearestActivePiston();

        if (threat == null) {
            if (spoofing) {
                if (gradualReturn.getValue()) {
                    graduallyCancelOffset();
                } else {
                    resetSpoof();
                }
            }
            return;
        }

        EscapeVector escape = computeMinimalEscape(threat);
        if (escape == null) return;

        applyGradualOffset(escape);
    }

    private EscapeVector computeMinimalEscape(PistonThreat threat) {
        AABB playerBox = mc.player.getBoundingBox();
        AABB pistonSweep = computePistonSweepArea(threat);

        if (!playerBox.intersects(pistonSweep)) {
            return null;
        }

        double margin = skipHeight.getValue();
        return computeVerticalEscape(playerBox, pistonSweep, margin);
    }

    private EscapeVector computeVerticalEscape(AABB player, AABB sweep, double margin) {
        double up = computeAxisEscape(player, sweep, Direction.Axis.Y, 1, margin);
        double down = computeAxisEscape(player, sweep, Direction.Axis.Y, -1, margin);

        if (up > 0 && (down <= 0 || up < down)) {
            return new EscapeVector(Direction.Axis.Y, 1, up);
        } else if (down > 0) {
            return new EscapeVector(Direction.Axis.Y, -1, down);
        }
        return null;
    }

    private double computeAxisEscape(AABB player, AABB sweep,
                                     Direction.Axis axis, int sign, double margin) {
        double playerMin, playerMax, sweepMin, sweepMax;

        switch (axis) {
            case X:
                playerMin = player.minX; playerMax = player.maxX;
                sweepMin = sweep.minX;   sweepMax = sweep.maxX;
                break;
            case Y:
                playerMin = player.minY; playerMax = player.maxY;
                sweepMin = sweep.minY;   sweepMax = sweep.maxY;
                break;
            case Z:
                playerMin = player.minZ; playerMax = player.maxZ;
                sweepMin = sweep.minZ;   sweepMax = sweep.maxZ;
                break;
            default:
                return -1;
        }

        if (playerMax <= sweepMin || playerMin >= sweepMax) {
            return -1;
        }

        if (sign > 0) {
            return sweepMax - playerMin + margin;
        } else {
            return playerMax - sweepMin + margin;
        }
    }

    private void applyGradualOffset(EscapeVector escape) {
        double targetOffset = escape.distance;
        double step = stepSize.getValue();

        if (spoofAxis != null && spoofAxis != escape.axis) {
            resetSpoof();
        }

        spoofAxis = escape.axis;
        spoofSign = escape.sign;

        if (accumulatedOffset < targetOffset) {
            accumulatedOffset = Math.min(accumulatedOffset + step, targetOffset);
        }

        sendOffsetPacket();
        spoofing = true;
    }

    private void graduallyCancelOffset() {
        double step = stepSize.getValue();
        accumulatedOffset -= step;

        if (accumulatedOffset <= 0.001) {
            resetSpoof();
            return;
        }

        sendOffsetPacket();
    }

    private void sendOffsetPacket() {
        if (mc.player == null || mc.player.connection == null) return;

        double ox = 0, oy = 0, oz = 0;
        double delta = accumulatedOffset * spoofSign;

        switch (spoofAxis) {
            case X: ox = delta; break;
            case Y: oy = delta; break;
            case Z: oz = delta; break;
        }

        int packets = Math.min(
                maxPackets.getValue(),
                (int) Math.ceil(Math.abs(delta) / 0.0624)
        );
        packets = Math.max(packets, 1);

        if (packets == 1) {
            mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                    mc.player.getX() + ox,
                    mc.player.getY() + oy,
                    mc.player.getZ() + oz,
                    mc.player.onGround(),
                    mc.player.horizontalCollision
            ));
        } else {
            for (int i = 1; i <= packets; i++) {
                double frac = (double) i / packets;
                mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                        mc.player.getX() + ox * frac,
                        mc.player.getY() + oy * frac,
                        mc.player.getZ() + oz * frac,
                        mc.player.onGround(),
                        mc.player.horizontalCollision
                ));
            }
        }
    }

    private PistonThreat findNearestActivePiston() {
        if (mc.level == null || mc.player == null) return null;

        Vec3 playerPos = mc.player.position();
        int range = 6;
        BlockPos base = mc.player.blockPosition();
        PistonThreat nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = base.offset(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);
                    Block block = state.getBlock();

                    if (block == Blocks.MOVING_PISTON) {
                        BlockEntity be = mc.level.getBlockEntity(pos);
                        if (be instanceof PistonMovingBlockEntity pmbe) {
                            if (pmbe.isExtending() && pmbe.getProgress(0) < 1.0f) {
                                Direction dir = pmbe.getMovementDirection();
                                double dist = Vec3.atCenterOf(pos)
                                        .distanceToSqr(playerPos);
                                if (dist < nearestDist) {
                                    nearestDist = dist;
                                    nearest = new PistonThreat(pos, dir, pmbe);
                                }
                            }
                        }
                    }

                    if (block instanceof PistonBaseBlock
                            && !state.getValue(PistonBaseBlock.EXTENDED)) {
                        Direction facing = state.getValue(PistonBaseBlock.FACING);
                        if (isPistonAboutToFire(pos, state)) {
                            double dist = Vec3.atCenterOf(pos)
                                    .distanceToSqr(playerPos);
                            if (dist < nearestDist) {
                                nearestDist = dist;
                                nearest = new PistonThreat(pos, facing, null);
                            }
                        }
                    }
                }
            }
        }
        return nearest;
    }

    private boolean isPistonAboutToFire(BlockPos pistonPos, BlockState pistonState) {
        Direction facing = pistonState.getValue(PistonBaseBlock.FACING);

        for (Direction dir : Direction.values()) {
            if (dir == facing) continue;
            BlockPos neighbor = pistonPos.relative(dir);
            BlockState neighborState = mc.level.getBlockState(neighbor);

            if (neighborState.is(Blocks.REDSTONE_BLOCK)) return true;
            if (neighborState.is(Blocks.REDSTONE_TORCH)) return true;
            if (neighborState.is(Blocks.REDSTONE_WALL_TORCH)) return true;
        }
        return false;
    }

    private AABB computePistonSweepArea(PistonThreat threat) {
        Direction dir = threat.pushDirection;
        BlockPos targetPos = threat.position.relative(dir);
        AABB blockBox = new AABB(targetPos);
        return PistonMath.getMovementArea(blockBox, dir, 0.5).minmax(blockBox);
    }

    private void resetSpoof() {
        spoofing = false;
        accumulatedOffset = 0.0;
        spoofAxis = null;
    }

    private boolean isMoving() {
        if (mc.player == null) return false;
        return mc.player.zza != 0.0f || mc.player.xxa != 0.0f
                || (mc.options != null && (
                mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                        || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()));
    }

    private boolean isInsideBlock() {
        return mc.level != null && mc.level.getBlockCollisions(
                mc.player,
                mc.player.getBoundingBox().deflate(1.0E-7)
        ).iterator().hasNext();
    }

    @Override
    public String getInfo() {
        if (!spoofing) return null;
        return String.format("%.3f %s", accumulatedOffset,
                spoofAxis != null ? spoofAxis.name() : "");
    }

    private static class PistonThreat {
        final BlockPos position;
        final Direction pushDirection;
        final PistonMovingBlockEntity blockEntity;

        PistonThreat(BlockPos pos, Direction dir, PistonMovingBlockEntity be) {
            this.position = pos;
            this.pushDirection = dir;
            this.blockEntity = be;
        }
    }

    private static class EscapeVector {
        final Direction.Axis axis;
        final int sign;
        final double distance;

        EscapeVector(Direction.Axis axis, int sign, double distance) {
            this.axis = axis;
            this.sign = sign;
            this.distance = distance;
        }
    }
}
