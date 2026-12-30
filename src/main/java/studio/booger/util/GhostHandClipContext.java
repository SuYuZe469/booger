package studio.booger.util;

import studio.booger.features.modules.player.GhostHandModule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class GhostHandClipContext extends ClipContext {
    public GhostHandClipContext(Vec3 from, Vec3 to, boolean includeFluids, Entity entity) {
        super(from, to, Block.OUTLINE, includeFluids ? Fluid.ANY : Fluid.NONE, entity);
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        return GhostHandModule.shouldIgnore(state) ? Shapes.empty() : super.getBlockShape(state, level, pos);
    }
}
