package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AutoMineModule extends Module {

    public static final List<Block> HARD = List.of(
            Blocks.OBSIDIAN, Blocks.ENDER_CHEST, Blocks.NETHERITE_BLOCK,
            Blocks.CRYING_OBSIDIAN, Blocks.RESPAWN_ANCHOR, Blocks.ANCIENT_DEBRIS,
            Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL
    );

    public static AutoMineModule INSTANCE;

    public final Setting<Double> targetRange = num("TargetRange", 6.0, 0.0, 8.0, 0.1);
    public final Setting<Double> range = num("Range", 6.0, 0.0, 8.0, 0.1);

    public final Setting<Boolean> burrow = bool("Burrow", true);
    public final Setting<Boolean> head = bool("Head", false);
    public final Setting<Boolean> face = bool("Face", true);
    public final Setting<Boolean> down = bool("Down", false);
    public final Setting<Boolean> web = bool("Web", true);
    public final Setting<Boolean> surround = bool("Surround", true);
    public final Setting<Boolean> priorityOwn = bool("PriorityOwn", true);
    public final Setting<Boolean> forceDouble = bool("ForceDouble", true);

    public AutoMineModule() {
        super("AutoCity", "Break Enemy's burrow or surround.", Category.COMBAT);
        INSTANCE = this;
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || SpeedMineModule.INSTANCE == null || !SpeedMineModule.INSTANCE.isEnabled()) return;
        if (this.priorityOwn.getValue() && SpeedMineModule.INSTANCE.shouldPauseForManualTarget()) {
            return;
        }

        Player target = closestTarget();
        if (target == null) return;

        this.doBreak(target);
    }

    private void doBreak(Player player) {
        BlockPos currentBreak = SpeedMineModule.getBreakPos();
        BlockPos secondBreak = SpeedMineModule.secondPos;

        boolean hasMain = currentBreak != null && !mc.level.getBlockState(currentBreak).isAir();
        boolean hasSecond = secondBreak != null && !mc.level.getBlockState(secondBreak).isAir() && !secondBreak.equals(currentBreak);

        if (hasMain && hasSecond) {
            return;
        }

        boolean currentIsValidWeakness = false;
        if (hasMain) {
            double[] yOffset = new double[]{-0.8, 0.3, 1.1};
            double[] xzOffset = new double[]{0.3, -0.3};

            for (Player enemy : enemies()) {
                for (double y : yOffset) {
                    boolean allowWeb = (y != -0.8 && y != 0.3);
                    for (double x : xzOffset) {
                        for (double z : xzOffset) {
                            BlockPos offsetPos = BlockPos.containing(enemy.getX() + x, enemy.getY() + y, enemy.getZ() + z);
                            if (offsetPos.equals(currentBreak) && this.isValidBlock(offsetPos, allowWeb)) {
                                currentIsValidWeakness = true;
                                break;
                            }
                        }
                    }
                }
            }
        }

        if (!this.forceDouble.getValue() && currentIsValidWeakness) {
            return;
        }

        double[] xzOffset = new double[]{0.3, -0.3};
        List<Float> yList = new ArrayList<>();
        if (this.down.getValue()) yList.add(-0.8F);
        if (this.head.getValue()) yList.add(2.3F);
        if (this.burrow.getValue()) yList.add(0.3F);
        if (this.face.getValue()) yList.add(1.1F);

        for (float y : yList) {
            boolean allowWeb = (y != -0.8F && y != 0.3F);
            for (double offset : xzOffset) {
                BlockPos offsetPos = BlockPos.containing(player.getX() + offset, player.getY() + y, player.getZ() + offset);
                if (this.canBreak(offsetPos, allowWeb)) {
                    SpeedMineModule.INSTANCE.mine(offsetPos);
                    return;
                }
            }
        }

        for (float y : yList) {
            boolean allowWeb = (y != -0.8F && y != 0.3F);
            for (double offset1 : xzOffset) {
                for (double offset2 : xzOffset) {
                    BlockPos offsetPos = BlockPos.containing(player.getX() + offset2, player.getY() + y, player.getZ() + offset1);
                    if (this.canBreak(offsetPos, allowWeb)) {
                        SpeedMineModule.INSTANCE.mine(offsetPos);
                        return;
                    }
                }
            }
        }

        if (this.surround.getValue()) {
            BlockPos feetPos = player.blockPosition();

            for (Direction i : Direction.Plane.HORIZONTAL) {
                BlockPos sidePos = feetPos.relative(i);
                if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(sidePos)) <= this.range.getValue()
                        && (mc.level.getBlockState(sidePos).isAir() || sidePos.equals(currentBreak))
                        && this.canPlaceCrystal(sidePos, false)
                        && !sidePos.equals(secondBreak)) {
                    return;
                }
            }

            List<BlockPos> list = new ArrayList<>();
            for (Direction ix : Direction.Plane.HORIZONTAL) {
                BlockPos sidePos = feetPos.relative(ix);
                if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(sidePos)) <= this.range.getValue()
                        && this.canBreak(sidePos, true)
                        && this.canPlaceCrystal(sidePos, true)
                        && !this.isSurroundPos(sidePos)) {
                    list.add(sidePos);
                }
            }

            if (!list.isEmpty()) {
                BlockPos best = list.stream()
                        .min(Comparator.comparingDouble(p -> p.distToCenterSqr(mc.player.getEyePosition())))
                        .orElse(null);
                if (best != null) {
                    SpeedMineModule.INSTANCE.mine(best);
                    return;
                }
            } else {
                for (Direction ixx : Direction.Plane.HORIZONTAL) {
                    BlockPos sidePos = feetPos.relative(ixx);
                    if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(sidePos)) <= this.range.getValue()
                            && this.canBreak(sidePos, true)
                            && this.canPlaceCrystal(sidePos, false)) {
                        list.add(sidePos);
                    }
                }

                if (!list.isEmpty()) {
                    BlockPos best = list.stream()
                            .min(Comparator.comparingDouble(p -> p.distToCenterSqr(mc.player.getEyePosition())))
                            .orElse(null);
                    if (best != null) {
                        SpeedMineModule.INSTANCE.mine(best);
                    }
                }
            }
        }
    }

    private boolean canBreak(BlockPos pos, boolean allowWeb) {
        if (pos == null) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof TrapDoorBlock && pos.equals(SpeedMineModule.getBreakPos())) {
            return false;
        }

        if (pos.equals(SpeedMineModule.getBreakPos())) {
            return false;
        }

        if (pos.equals(SpeedMineModule.secondPos)) {
            return false;
        }

        return this.isValidBlock(pos, allowWeb)
                && SpeedMineModule.INSTANCE.getClickSideStrict(pos) != null;
    }

    private boolean isValidBlock(BlockPos pos, boolean allowWeb) {
        if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > SpeedMineModule.INSTANCE.range.getValue()) {
            return false;
        }
        if (SpeedMineModule.INSTANCE.getClickSideStrict(pos) == null) {
            return false;
        }

        Block block = mc.level.getBlockState(pos).getBlock();
        if (HARD.contains(block)) {
            return true;
        }
        return allowWeb && this.web.getValue() && block == Blocks.COBWEB;
    }

    public boolean canPlaceCrystal(BlockPos pos, boolean requireSolidBase) {
        BlockPos belowPos = pos.below();
        Block baseBlock = mc.level.getBlockState(belowPos).getBlock();
        if (requireSolidBase && baseBlock != Blocks.BEDROCK && baseBlock != Blocks.OBSIDIAN) {
            return false;
        }
        if (mc.level.getBlockState(pos.above()).isAir()) {
            return noEntityBlockCrystal(pos) && noEntityBlockCrystal(pos.above());
        }
        return noEntityBlockCrystal(pos);
    }

    private boolean noEntityBlockCrystal(BlockPos pos) {
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), Entity::isAlive)) {
            if (!(entity instanceof ItemEntity) && !(entity instanceof ExperienceOrb) && !(entity instanceof EndCrystal) && !(entity instanceof ArmorStand)) {
                return false;
            }
        }
        return true;
    }

    private boolean isSurroundPos(BlockPos pos) {
        BlockPos self = BlockPos.containing(mc.player.getX(), mc.player.getY() + 0.5, mc.player.getZ());
        for (Direction i : Direction.Plane.HORIZONTAL) {
            if (self.relative(i).equals(pos)) return true;
        }
        return false;
    }

    private Player closestTarget() {
        Player closest = null;
        double closestDistance = targetRange.getValue();
        for (Player player : enemies()) {
            double distance = mc.player.distanceTo(player);
            if (distance < closestDistance) {
                closest = player;
                closestDistance = distance;
            }
        }
        return closest;
    }

    private List<Player> enemies() {
        List<Player> list = new ArrayList<>();
        double maxDistSq = targetRange.getValue() * targetRange.getValue();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;
            if (mc.player.distanceToSqr(player) <= maxDistSq) {
                list.add(player);
            }
        }
        return list;
    }
}
