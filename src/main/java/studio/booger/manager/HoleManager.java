package studio.booger.manager;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.Feature;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.movement.HoleSnapModule;
import studio.booger.features.modules.movement.TeleportModule;
import studio.booger.features.modules.render.HoleESPModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class HoleManager extends Feature {
    private static final int RANGE = 15;

    private final List<Hole> holes = new ArrayList<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    public HoleManager() {
        EVENT_BUS.register(this);
    }

    @Subscribe
    private void onTick(TickEvent.Pre event) {
        holes.clear();
        if (mc.player == null || mc.level == null) return;

        if (!anyConsumerEnabled()) return;
        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();
        for (int x = -RANGE; x <= RANGE; x++) {
            for (int y = -RANGE; y < RANGE; y++) {
                for (int z = -RANGE; z <= RANGE; z++) {
                    pos.set(px + x, py + y, pz + z);
                    Hole hole = getHole(pos);
                    if (hole == null) continue;
                    holes.add(hole);
                }
            }
        }
    }

    private boolean anyConsumerEnabled() {
        if (Booger.moduleManager == null) return true;
        return isModEnabled(HoleESPModule.class) || isModEnabled(HoleSnapModule.class) || isModEnabled(TeleportModule.class);
    }

    private boolean isModEnabled(Class<? extends Module> type) {
        Module module = Booger.moduleManager.getModuleByClass(type);
        return module != null && module.isEnabled();
    }

    public boolean isEnterable(BlockPos pos) {
        if (mc.player == null || mc.level == null) return false;
        if (!mc.level.getBlockState(pos).isAir()) return false;
        for (int up = 1; up <= 3; up++) {
            if (!mc.level.getBlockState(pos.above(up)).isAir()) return false;
        }
        int playerY = mc.player.blockPosition().getY();
        if (playerY - 1 > pos.getY() && !mc.level.getBlockState(pos.above(4)).isAir()) return false;
        return playerY - 2 <= pos.getY() || mc.level.getBlockState(pos.above(5)).isAir();
    }

    @Nullable
    public Hole getHole(BlockPos pos) {
        if (mc.level.getBlockState(pos).getBlock() != Blocks.AIR)
            return null;
        HoleType type = classify(pos, 1, 1);
        if (type != null) return new Hole(pos.immutable(), type, 1, 1);
        for (Direction direction : new Direction[]{Direction.EAST, Direction.SOUTH}) {
            if (mc.level.getBlockState(pos.relative(direction)).getBlock() != Blocks.AIR) continue;
            type = classify(pos, direction.getStepX() == 0 ? 1 : 2, direction.getStepZ() == 0 ? 1 : 2);
            if (type != null) return new Hole(pos.immutable(), type, direction.getStepX() == 0 ? 1 : 2, direction.getStepZ() == 0 ? 1 : 2);
        }
        return null;
    }

    private HoleType classify(BlockPos origin, int width, int depth) {
        boolean safe = true;
        for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) {
            BlockPos p = origin.offset(x, 0, z);

            Block bottomBlock = mc.level.getBlockState(p.below()).getBlock();
            if (bottomBlock != Blocks.OBSIDIAN && bottomBlock != Blocks.BEDROCK) return null;
            if (!mc.level.getBlockState(p.above()).isAir()) return null;
            if (mc.level.getBlockState(p).getBlock() != Blocks.AIR) return null;
            if (bottomBlock == Blocks.OBSIDIAN) safe = false;

            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos side = p.relative(direction);
                if (side.getX() >= origin.getX() && side.getX() < origin.getX() + width
                        && side.getZ() >= origin.getZ() && side.getZ() < origin.getZ() + depth) continue;
                Block block = mc.level.getBlockState(side).getBlock();
                if (block == Blocks.OBSIDIAN) safe = false;
                else if (block != Blocks.BEDROCK) return null;
            }
        }
        if (width == 2 && depth == 2) return safe ? HoleType.WIDE_SAFE : HoleType.WIDE_UNSAFE;
        if (width == 2 || depth == 2) return safe ? HoleType.LONG_SAFE : HoleType.LONG_UNSAFE;
        return safe ? HoleType.SAFE : HoleType.UNSAFE;
    }

    public List<Hole> getHoles() {
        return holes;
    }

    public boolean isHole(BlockPos pos) {
        return holes.stream().anyMatch(hole -> hole.pos().equals(pos));
    }

    public record Hole(BlockPos pos, HoleType holeType, int width, int depth) {
        public Hole(BlockPos pos, HoleType holeType) { this(pos, holeType, 1, 1); }
    }

    public enum HoleType {
        SAFE, UNSAFE, LONG_SAFE, LONG_UNSAFE, WIDE_SAFE, WIDE_UNSAFE
    }
}
