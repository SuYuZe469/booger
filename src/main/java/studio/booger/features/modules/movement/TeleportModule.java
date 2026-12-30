package studio.booger.features.modules.movement;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Angles;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

@Oa7hInclude
public class TeleportModule extends Module {
    public static TeleportModule INSTANCE;

    public enum SwitchMode { NONE, NORMAL, SILENT, INVENTORY }
    public enum RotateMode { NONE, SMOOTH, ONTICK, C06 }

    public final Setting<Double> throwDelay = num("ThrowDelay", 100.0, 0.0, 2000.0, 10.0);
    public final Setting<Double> distance = num("Distance", 20.0, 1.0, 30.0, 1.0);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);

    public final Setting<Boolean> chaseMode = bool("ChaseMode", true);
    public final Setting<Double> targetRange = num("TargetRange", 25.0, 1.0, 50.0, 1.0);
    public final Setting<Double> minTDistance = num("MinTDistance", 1.5, 0.0, 10.0, 0.1);
    public final Setting<Double> maxTDistance = num("MaxTDistance", 3.2, 0.0, 10.0, 0.1);
    public final Setting<Boolean> maceOnly = bool("MaceOnly", true);

    private long boostStartTime;
    private boolean hasThrown;
    private Player chaseTarget;

    public TeleportModule() {
        super("Teleport", "Wind charge smart teleport.", Category.MOVEMENT);
        INSTANCE = this;

        targetRange.setVisibility(v -> chaseMode.getValue());
        minTDistance.setVisibility(v -> chaseMode.getValue());
        maxTDistance.setVisibility(v -> chaseMode.getValue());
        maceOnly.setVisibility(v -> chaseMode.getValue());
    }

    @Override
    public void onEnable() {
        if (nullCheck()) {
            disable();
            return;
        }
        hasThrown = false;
        boostStartTime = 0L;
        chaseTarget = null;
        if (chaseMode.getValue() && !(maceOnly.getValue() && !isHoldingMace())) {
            chaseTarget = findTarget();
        }
        if (!throwWindChargeDown()) {
            disable();
        } else {
            hasThrown = true;
            boostStartTime = System.currentTimeMillis();
        }
    }

    @Override
    public void onDisable() {
        hasThrown = false;
        boostStartTime = 0L;
        chaseTarget = null;
    }

    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (nullCheck() || !hasThrown || boostStartTime == 0L) return;
        if (System.currentTimeMillis() - boostStartTime >= throwDelay.getValue().longValue()) {
            if (chaseTarget != null) {
                teleportNearTarget(chaseTarget);
            } else {
                teleportForward();
            }
            disable();
        }
    }
    private void teleportForward() {
        double dist = distance.getValue();
        float yaw = mc.player.getYRot();
        double rad = Math.toRadians(yaw);
        double targetX = mc.player.getX() - Math.sin(rad) * dist;
        double targetZ = mc.player.getZ() + Math.cos(rad) * dist;
        int baseY = mc.player.getBlockY();

        BlockPos centerTarget = BlockPos.containing(targetX, baseY, targetZ);

        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;

        int searchRadiusXZ = 3;
        int searchRadiusY = 4;
        for (int dx = -searchRadiusXZ; dx <= searchRadiusXZ; dx++) {
            for (int dz = -searchRadiusXZ; dz <= searchRadiusXZ; dz++) {
                for (int dy = searchRadiusY; dy >= -searchRadiusY; dy--) {
                    BlockPos candidate = centerTarget.offset(dx, dy, dz);
                    if (isValidStandable(candidate)) {
                        double distSq = candidate.getCenter().distanceToSqr(targetX, baseY, targetZ);
                        if (distSq < bestDistSq) {
                            bestDistSq = distSq;
                            best = candidate;
                        }
                    }
                }
            }
        }

        if (best != null) {
            teleportToBlockTop(best);
        } else {
            BlockPos fallback = findStandable(Mth.floor(targetX), Mth.floor(targetZ), baseY + 3);
            if (fallback != null) {
                teleportToBlockTop(fallback);
            }
        }
    }
    private void teleportNearTarget(Player target) {
        if (target == null) {
            teleportForward();
            return;
        }

        BlockPos tPos = target.blockPosition();
        int playerY = mc.player.getBlockY();
        int targetY = tPos.getY();
        double minDistSq = minTDistance.getValue() * minTDistance.getValue();
        double maxDistSq = maxTDistance.getValue() * maxTDistance.getValue();

        BlockPos bestHole = null;
        BlockPos bestDiffY = null;
        BlockPos bestSameY = null;

        int searchRadius = Mth.ceil(distance.getValue());

        for (int dx = -searchRadius; dx <= searchRadius; dx++) {
            for (int dz = -searchRadius; dz <= searchRadius; dz++) {
                int x = tPos.getX() + dx;
                int z = tPos.getZ() + dz;

                double distSq = dx * dx + dz * dz;
                if (distSq < minDistSq || distSq > maxDistSq) continue;

                for (int y = targetY + 3; y >= targetY - 4 && y >= mc.level.getMinY(); y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (isValidStandable(pos)) {
                        if (y != playerY && Booger.holeManager != null && Booger.holeManager.isHole(pos)) {
                            if (bestHole == null) bestHole = pos;
                        } else if (y != playerY) {
                            if (bestDiffY == null) bestDiffY = pos;
                        } else {
                            if (bestSameY == null) bestSameY = pos;
                        }
                        break;
                    }
                }
            }
        }

        BlockPos chosen = bestHole != null ? bestHole :
                bestDiffY != null ? bestDiffY : bestSameY;

        if (chosen != null) {
            teleportToBlockTop(chosen);
        } else {
            teleportForward();
        }
    }
    private boolean isValidStandable(BlockPos pos) {
        if (mc.level == null) return false;
        BlockState feet = mc.level.getBlockState(pos);
        BlockState head = mc.level.getBlockState(pos.above());
        BlockState floor = mc.level.getBlockState(pos.below());
        if (floor.getCollisionShape(mc.level, pos.below()).isEmpty()) return false;
        if (!feet.getCollisionShape(mc.level, pos).isEmpty() || !head.getCollisionShape(mc.level, pos.above()).isEmpty()) {
            return false;
        }
        if (feet.is(Blocks.LAVA) || feet.is(Blocks.FIRE) || floor.is(Blocks.LAVA) || floor.is(Blocks.MAGMA_BLOCK)) {
            return false;
        }

        return true;
    }

    private BlockPos findStandable(int x, int z, int fromY) {
        for (int y = fromY; y >= mc.level.getMinY(); y--) {
            BlockPos block = new BlockPos(x, y, z);
            if (isValidStandable(block)) {
                return block;
            }
        }
        return null;
    }

    private void teleportToBlockTop(BlockPos block) {
        Vec3 dest = new Vec3(block.getX() + 0.5, block.getY(), block.getZ() + 0.5);
        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                dest.x, dest.y, dest.z, false, mc.player.horizontalCollision));
        mc.player.setPos(dest.x, dest.y, dest.z);
        mc.player.setDeltaMovement(0, 0, 0);
    }

    private boolean isHoldingMace() {
        return mc.player.getMainHandItem().is(Items.MACE)
                || mc.player.getOffhandItem().is(Items.MACE);
    }

    private boolean throwWindChargeDown() {
        int windSlot = -1;

        if (mc.player.getOffhandItem().is(Items.WIND_CHARGE)) {
            windSlot = 40;
        } else {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(Items.WIND_CHARGE)) {
                    windSlot = i;
                    break;
                }
            }
            if (windSlot == -1) {
                for (int i = 9; i < 36; i++) {
                    if (mc.player.getInventory().getItem(i).is(Items.WIND_CHARGE)) {
                        windSlot = i;
                        break;
                    }
                }
            }
        }

        if (windSlot == -1) return false;

        final boolean offhand = windSlot == 40;

        if (rotateMode.getValue() == RotateMode.NONE || Booger.rotationManager == null) {
            doThrow(offhand);
        } else {
            Booger.rotationManager.sync(new Angles(mc.player.getYRot(), 90.0f), 0, () -> doThrow(offhand),
                    resolveRotateMode(), this);
        }

        return true;
    }

    private void doThrow(boolean offhand) {
        if (offhand) {
            mc.gameMode.useItem(mc.player, InteractionHand.OFF_HAND);
            mc.player.swing(InteractionHand.OFF_HAND);
        } else if (switchMode.getValue() == SwitchMode.NONE) {
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            mc.player.swing(InteractionHand.MAIN_HAND);
        } else if (Booger.switchManager != null) {
            var lease = Booger.switchManager.switchToOwned(
                    s -> s.is(Items.WIND_CHARGE), resolveSwitchMode(), this);
            if (lease.isUsable()) {
                try {
                    mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                    mc.player.swing(InteractionHand.MAIN_HAND);
                } finally {
                    Booger.switchManager.revert(lease);
                }
            }
        }
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        return switch (rotateMode.getValue()) {
            case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
            case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
            case C06 -> AntiCheatModule.RotateMode.C06;
            default -> AntiCheatModule.RotateMode.NONE;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        return switch (switchMode.getValue()) {
            case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
            case SILENT -> AntiCheatModule.SwitchMode.SILENT;
            case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
            default -> AntiCheatModule.SwitchMode.NONE;
        };
    }

    private Player findTarget() {
        Player closest = null;
        double closestDist = targetRange.getValue() * targetRange.getValue();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;
            double d = mc.player.distanceToSqr(player);
            if (d <= closestDist) {
                closest = player;
                closestDist = d;
            }
        }
        return closest;
    }
}
