package studio.booger.features.modules.combat.CrystalAura;

import studio.booger.Booger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class PlaceInteraction {
    private final BlockPos pos;
    private final Block block;
    private final Direction direction;
    private final InteractionHand hand;

    public PlaceInteraction(BlockPos pos, Block block, Direction direction, InteractionHand hand) {
        this.pos = pos;
        this.block = block;
        this.direction = direction;
        this.hand = hand;
    }

    public BlockPos getPos() { return pos; }

    public BlockPos getInteractPos() {
        return pos.relative(direction.getOpposite());
    }

    public Vec3 getInteractVec() {
        return Vec3.atCenterOf(getInteractPos()).add(direction.getStepX() * 0.5, direction.getStepY() * 0.5, direction.getStepZ() * 0.5);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PlaceInteraction)) return false;
        PlaceInteraction that = (PlaceInteraction) o;
        return pos.equals(that.pos);
    }

    @Override
    public int hashCode() {
        return pos.hashCode();
    }
}
