package studio.booger.features.modules.movement;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.inventory.InventoryUtil;
import studio.booger.util.inventory.Result;
import studio.booger.util.inventory.ResultType;
import studio.booger.util.models.Angles;
import mixin.render.AccessorClientLevel;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

@Oa7hInclude
public class HighJumpModule extends Module {
    public static HighJumpModule INSTANCE;

    public final Setting<Double> throwDelay = num("ThrowDelay", 100.0, 0.0, 2000.0, 10.0);
    public final Setting<Double> upJumpSpeed = num("UpSpeed", 4.0, 0.1, 5.0, 0.1);
    public final Setting<Double> forwardSpeed = num("ForwardSpeed", 0.0, 0.0, 10.0, 0.1);
    public final Setting<Double> maintainTime = num("MaintainTime", 1000.0, 100.0, 5000.0, 10.0);

    private long boostStartTime;
    private boolean hasThrown;
    private boolean hasJumped;

    public HighJumpModule() {
        super("HighJump", "Throws a wind charge down and rides the explosion upward", Category.MOVEMENT);
        INSTANCE = this;
    }

    @Oa7hExclude
    @Override
    public String getDisplayInfo() {
        return "WindJump";
    }

    @Oa7hExclude
    @Override
    public void onEnable() {
        if (nullCheck()) return;

        hasThrown = false;
        hasJumped = false;
        boostStartTime = 0L;

        if (!throwWindChargeDown()) {
            disable();
            return;
        }

        hasThrown = true;
        boostStartTime = System.currentTimeMillis();
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        hasThrown = false;
        boostStartTime = 0L;
        if (mc.player != null) {
            Vec3 velocity = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(0.0, velocity.y, 0.0);
        }
    }

    @Oa7hExclude
    @Subscribe
    private void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        handleWindJumpUpdate();
    }

    @Oa7hExclude
    private void handleWindJumpUpdate() {
        if (mc.player == null || !hasThrown || boostStartTime == 0L) return;

        long now = System.currentTimeMillis();
        long elapsed = now - boostStartTime;
        long waitTime = throwDelay.getValue().longValue();
        long totalTime = waitTime + maintainTime.getValue().longValue();

        if (elapsed >= waitTime && elapsed < totalTime) {
            if (!hasJumped) {
                if (mc.player.onGround()) {
                    mc.player.jumpFromGround();
                }
                Vec3 velocity = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(velocity.x, upJumpSpeed.getValue(), velocity.z);
                hasJumped = true;
            }

            double yaw = Math.toRadians(mc.player.getYRot());
            double speed = forwardSpeed.getValue();
            Vec3 velocity = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(-Math.sin(yaw) * speed, velocity.y, Math.cos(yaw) * speed);
        } else if (elapsed >= totalTime) {
            disable();
        }
    }

    @Oa7hExclude
    private boolean throwWindChargeDown() {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) return false;

        int slot = findItem(Items.WIND_CHARGE, true);
        if (slot == -1) return false;

        Result result = resultFor(slot);
        if (result == null || !result.found()) return false;

        int previousSlot = mc.player.getInventory().getSelectedSlot();
        if (!InventoryUtil.swap(result)) return false;

        float yaw = mc.player.getYRot();
        float pitch = 90.0F;
        try {
            Booger.rotationManager.rotateC06(new Angles(yaw, pitch), 90, () -> {
                var predictions = ((AccessorClientLevel) mc.level)
                        .booger$getBlockStatePredictionHandler().startPredicting();
                try {
                    mc.getConnection().send(new ServerboundUseItemPacket(
                            InteractionHand.MAIN_HAND, predictions.currentSequence(), yaw, pitch));
                } finally {
                    predictions.close();
                }
                mc.player.swing(InteractionHand.MAIN_HAND);
            });
            return true;
        } finally {
            InventoryUtil.swapBack(result, previousSlot);
            mc.gameMode.ensureHasSentCarriedItem();
        }
    }

    @Oa7hExclude
    private Result resultFor(int slot) {
        if (slot < 0 || slot >= mc.player.getInventory().getContainerSize()) return null;
        return new Result(slot, mc.player.getInventory().getItem(slot),
                slot < 9 ? ResultType.HOTBAR : ResultType.INVENTORY);
    }

    @Oa7hExclude
    private int findItem(Item item, boolean inventory) {
        int bound = inventory ? mc.player.getInventory().getContainerSize() : 9;
        for (int i = 0; i < bound; i++) {
            if (mc.player.getInventory().getItem(i).is(item)) return i;
        }
        return -1;
    }
}
