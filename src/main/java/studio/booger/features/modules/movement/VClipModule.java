package studio.booger.features.modules.movement;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.models.Angles;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class VClipModule extends Module {
    public final Setting<Double> height = num("Height", 4.0, 1.0, 5.0, 1.0);
    public final Setting<Boolean> useWindCharge = bool("UseWindCharge", true);
    public final Setting<Integer> windChargeDelay = num("WindChargeDelay", 1, 0, 10);
    public final Setting<Boolean> auto = bool("Auto", true);
    public final Setting<Integer> autoCheckRange = num("CheckRange", 3, 1, 3);
    public final Setting<Integer> autoDelay = num("Delay", 5, 0, 100, 5);

    private int autoTickCounter;
    private boolean wasBlockedAbove;
    private boolean hasExecutedOnce;
    private int pendingClipTicks = -1;

    public VClipModule() {
        super("VClip", "Clips the player through the ceiling.", Category.MOVEMENT);
        windChargeDelay.setParent(useWindCharge);
        autoCheckRange.setParent(auto);
        autoDelay.setParent(auto);
    }

    @Override
    public void onEnable() {
        autoTickCounter = 0;
        wasBlockedAbove = false;
        hasExecutedOnce = false;
        pendingClipTicks = -1;
    }

    @Override
    public void onDisable() {
        wasBlockedAbove = false;
        hasExecutedOnce = false;
        pendingClipTicks = -1;
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Override
    public void onTick() {
        if (nullCheck()) return;

        if (pendingClipTicks > 0) {
            pendingClipTicks--;
            if (pendingClipTicks == 0) {
                doActualClip();
                pendingClipTicks = -1;
            }
            return;
        }
        if (pendingClipTicks == 0) {
            doActualClip();
            pendingClipTicks = -1;
            return;
        }

        if (auto.getValue()) {
            if (autoTickCounter++ < autoDelay.getValue()) return;
            autoTickCounter = 0;
            boolean shouldClip = shouldAutoClip();
            if (shouldClip && !wasBlockedAbove) startClipSequence();
            wasBlockedAbove = shouldClip;
            return;
        }

        if (!hasExecutedOnce) {
            hasExecutedOnce = true;
            startClipSequence();
        }
    }

    private void startClipSequence() {
        if (useWindCharge.getValue() && throwWindChargeDown()) {
            pendingClipTicks = windChargeDelay.getValue();
            if (pendingClipTicks <= 0) {
                doActualClip();
                pendingClipTicks = -1;
            }
            return;
        }
        doActualClip();
    }

    private boolean throwWindChargeDown() {
        if (Booger.switchManager == null || Booger.rotationManager == null || mc.player.connection == null) {
            return false;
        }

        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                this::isWindCharge, AntiCheatModule.SwitchMode.INVENTORY, this);
        if (!lease.isUsable()) return false;

        float yaw = mc.player.getYRot();
        try {
            Booger.rotationManager.rotateC06(new Angles(yaw, 90.0f), Integer.MAX_VALUE, () -> {
                mc.player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 0, yaw, 90.0f));
                mc.player.swing(InteractionHand.MAIN_HAND);
            });
            return true;
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private boolean shouldAutoClip() {
        BlockPos playerPos = mc.player.blockPosition();
        int checkRange = autoCheckRange.getValue();
        if (!isSolid(mc.level.getBlockState(playerPos.above(2)))) return false;

        boolean hasBlockInRange = false;
        for (int offset = 1; offset <= checkRange; offset++) {
            if (isSolid(mc.level.getBlockState(playerPos.above(offset)))) {
                hasBlockInRange = true;
                break;
            }
        }
        if (!hasBlockInRange) return false;

        for (int offset = checkRange + 1; offset <= checkRange + 2; offset++) {
            if (!isAirLike(mc.level.getBlockState(playerPos.above(offset)))) return false;
        }
        return true;
    }

    private boolean isSolid(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) return false;
        if (state.blocksMotion()) return true;
        return state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE) || state.is(Blocks.BARRIER);
    }

    private boolean isAirLike(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) return true;
        if (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE) || state.is(Blocks.BARRIER)) {
            return false;
        }
        return !state.blocksMotion();
    }

    private void doActualClip() {
        executeSameCommandClip();
        if (!auto.getValue()) disable();
    }

    private void executeSameCommandClip() {
        if (mc.player.connection == null) return;

        Vec3 target = mc.player.position().add(0.0, height.getValue(), 0.0);
        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(
                target.x, target.y, target.z, true, mc.player.horizontalCollision
        ));
        mc.player.setPos(target.x, target.y, target.z);
    }

    private boolean isWindCharge(ItemStack stack) {
        return stack.is(Items.WIND_CHARGE);
    }

    @Override
    public String getInfo() {
        return auto.getValue() ? "Auto" : "SameCommand";
    }
}
