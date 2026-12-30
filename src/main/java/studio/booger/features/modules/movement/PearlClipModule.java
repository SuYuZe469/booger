package studio.booger.features.modules.movement;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Oa7hInclude
public final class PearlClipModule extends Module {
    public static PearlClipModule INSTANCE;

    public final Setting<Mode> mode = mode("Mode", Mode.PEARL);
    public final Setting<Boolean> onEnable = bool("OnEnable", true);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", true);

    public final Setting<Boolean> breakBlock = bool("Break", true);
    public final Setting<Boolean> scaffolding = bool("Scaffolding", true);
    public final Setting<Boolean> packetMine = bool("PacketMine", false);
    public final Setting<Boolean> crystal = bool("Crystal", true);
    public final Setting<Boolean> itemFrame = bool("ItemFrame", true);
    public final Setting<Boolean> paint = bool("Paint", true);
    public final Setting<Boolean> rotate = bool("Rotate", true);

    public final Setting<Boolean> correct = bool("Correct", true);
    public final Setting<Boolean> dynamicPitch = bool("DynamicPitch", false);
    public final Setting<Double> factor = num("Factor", 0.5, 0.0, 1.0, 0.01);
    public final Setting<Boolean> onlyHard = bool("OnlyHard", false);
    public final Setting<Double> pitch = num("Pitch", 88.0, 0.0, 90.0, 1.0);

    public final Setting<Timing> timing = mode("Timing", Timing.ALL);
    public final Setting<Boolean> yawStep = bool("YawStep", true);
    public final Setting<Boolean> fallFlying = bool("FallFlying", true);
    public final Setting<Double> steps = num("Steps", 1.0, 0.0, 1.0, 0.01);
    public final Setting<Double> fov = num("Fov", 360.0, 0.0, 360.0, 0.1);
    public final Setting<Integer> priority = num("Priority", 1000000, 0, 1_000_000);
    public final Setting<Boolean> sync = bool("Sync", true);

    private boolean pendingThrow;
    private Vec3 stepTarget;

    public PearlClipModule() {
        super("PearlClip", "Throws a corrected ender pearl to phase through blocks.", Category.MOVEMENT);
        INSTANCE = this;

        scaffolding.setParent(breakBlock);
        packetMine.setParent(breakBlock);
        crystal.setParent(breakBlock);
        itemFrame.setParent(breakBlock);
        paint.setParent(breakBlock);
        rotate.setParent(breakBlock);
        dynamicPitch.setParent(correct);
        factor.setParent(dynamicPitch);
        onlyHard.setParent(dynamicPitch);
        fallFlying.setParent(yawStep);
        steps.setParent(yawStep);
        fov.setParent(yawStep);
        priority.setParent(yawStep);
        sync.setParent(yawStep);

        scaffolding.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        packetMine.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        crystal.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        itemFrame.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        paint.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        rotate.setVisibility(value -> breakBlock.getValue() && breakBlock.isExpanded());
        dynamicPitch.setVisibility(value -> correct.getValue() && correct.isExpanded());
        factor.setVisibility(value -> correct.getValue() && dynamicPitch.getValue()
                && dynamicPitch.isExpanded());
        onlyHard.setVisibility(value -> correct.getValue() && dynamicPitch.getValue()
                && dynamicPitch.isExpanded());
        pitch.setVisibility(value -> !correct.getValue() || !dynamicPitch.getValue());
        fallFlying.setVisibility(value -> yawStep.getValue() && yawStep.isExpanded());
        steps.setVisibility(value -> yawStep.getValue() && yawStep.isExpanded());
        fov.setVisibility(value -> yawStep.getValue() && yawStep.isExpanded());
        priority.setVisibility(value -> yawStep.getValue() && yawStep.isExpanded());
        sync.setVisibility(value -> yawStep.getValue() && yawStep.isExpanded());
    }

    @Oa7hExclude
    @Override
    public void onEnable() {
        pendingThrow = false;
        stepTarget = null;
        if (nullCheck() || !hasPearl()) {
            disable();
            return;
        }
        if (onEnable.getValue()) {
            tickPhase();
        }
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        pendingThrow = false;
        stepTarget = null;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Oa7hExclude
    @Override
    public String getDisplayInfo() {
        return mode.getValue().name();
    }

    @Oa7hExclude
    @Subscribe
    private void onPreTick(TickEvent.Pre event) {
        if (timing.getValue() != Timing.POST) tickPhase();
    }

    @Oa7hExclude
    @Override
    public void onTick() {
        if (timing.getValue() != Timing.PRE) tickPhase();
    }

    @Oa7hExclude
    private void tickPhase() {
        if (!isEnabled() || pendingThrow || nullCheck()) return;
        if (!hasPearl()) {
            disable();
            return;
        }
        if (!canUseHere()) return;
        if (clearObstruction()) return;

        if (!shouldYawStep()) {
            throwWithRotation(new Angles(correctYaw(), correctPitch()));
            return;
        }

        stepTarget = snappedTarget();
        Angles desired = Angles.pos(stepTarget);
        AntiCheatModule.RotateMode rotateMode = AntiCheatModule.globalRotateMode();
        if (rotateMode == AntiCheatModule.RotateMode.NONE || Booger.rotationManager == null) {
            throwWithRotation(new Angles(correctYaw(), correctPitch()));
            return;
        }

        Angles stepped = stepTowards(desired);
        Booger.rotationManager.sync(stepped, priority.getValue(), () -> {
        }, rotateMode, this, () -> isEnabled() && !pendingThrow && stepTarget != null);
        if (!Booger.rotationManager.inFov(desired, fov.getValue().floatValue())) return;

        if (sync.getValue()) {
            throwWithRotation(new Angles(correctYaw(), correctPitch()));
        } else {
            throwWithRotation(new Angles(Booger.rotationManager.getServerYaw(),
                    Booger.rotationManager.getServerPitch()));
        }
    }

    @Oa7hExclude
    private boolean canUseHere() {
        if (!onlyGround.getValue()) return true;
        return mc.player.onGround()
                || mc.level.getBlockState(mc.player.blockPosition()).getBlock() instanceof LadderBlock;
    }

    @Oa7hExclude
    private boolean clearObstruction() {
        if (!breakBlock.getValue()) return false;

        BlockPos self = mc.player.blockPosition();
        if (scaffolding.getValue()) {
            if (mc.level.getBlockState(self).getBlock() instanceof ScaffoldingBlock) {
                mine(self);
                return true;
            }
            BlockPos above = self.above();
            if (mc.level.getBlockState(above).getBlock() instanceof ScaffoldingBlock) {
                mine(above);
                return true;
            }
        }

        AABB playerBox = mc.player.getBoundingBox();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof EndCrystal endCrystal && crystal.getValue()) {
                if (endCrystal.getY() < mc.player.getY() && endCrystal.getBoundingBox().intersects(playerBox)) {
                    attack(endCrystal);
                    continue;
                }
            }
            if (entity instanceof ItemFrame frame && itemFrame.getValue()
                    && frame.getBoundingBox().intersects(new AABB(self))) {

                if (!frame.getItem().isEmpty()) attack(frame);
                attack(frame);
                continue;
            }
            if (entity instanceof Painting painting && paint.getValue()
                    && painting.getBoundingBox().intersects(new AABB(self))) {
                attack(painting);
            }
        }
        return false;
    }

    @Oa7hExclude
    private void mine(BlockPos pos) {
        InteractionUtil.breakBlock(pos);
        if (packetMine.getValue()) {
            SpeedMineModule speedMine = SpeedMineModule.INSTANCE;
            if (speedMine != null && speedMine.isEnabled()) speedMine.mine(pos);
        }
    }

    @Oa7hExclude
    private void attack(Entity entity) {
        if (mc.gameMode == null) return;
        Runnable attack = () -> mc.gameMode.attack(mc.player, entity);
        if (!rotate.getValue() || Booger.rotationManager == null) {
            attack.run();
        } else {
            Booger.rotationManager.rotateC06(Angles.entity(entity), priority.getValue(), attack);
        }
    }

    @Oa7hExclude
    private void throwWithRotation(Angles angles) {
        if (pendingThrow) return;
        pendingThrow = true;

        AntiCheatModule.RotateMode rotationMode = AntiCheatModule.globalRotateMode();
        Runnable action = () -> {
            try {
                if (sendPearl(angles.yRot(), angles.xRot())) disable();
                else pendingThrow = false;
            } finally {
                if (!isEnabled()) pendingThrow = false;
            }
        };

        if (Booger.rotationManager == null || rotationMode == AntiCheatModule.RotateMode.NONE) {
            action.run();
        } else if (rotationMode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(angles, priority.getValue(), action);
        } else {
            Booger.rotationManager.sync(angles, priority.getValue(), action, rotationMode, this,
                    () -> isEnabled() && pendingThrow);
        }
    }

    @Oa7hExclude
    private boolean sendPearl(float yaw, float pitch) {
        if (mc.player.connection == null) return false;
        if (mc.player.getOffhandItem().is(Items.ENDER_PEARL)) {
            sendPearlPacket(InteractionHand.OFF_HAND, yaw, pitch);
            return true;
        }

        if (Booger.switchManager == null) return false;
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                this::isPearl, AntiCheatModule.globalSwitchMode(), this);
        if (!lease.isUsable()) return false;
        try {
            sendPearlPacket(InteractionHand.MAIN_HAND, yaw, pitch);
            return true;
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private void sendPearlPacket(InteractionHand hand, float yaw, float pitch) {
        mc.player.connection.send(new ServerboundUseItemPacket(hand, 0, yaw, pitch));
        mc.player.swing(hand);
    }

    @Oa7hExclude
    private boolean hasPearl() {
        if (nullCheck()) return false;
        if (mc.player.getOffhandItem().is(Items.ENDER_PEARL)) return true;

        AntiCheatModule.SwitchMode switchMode = AntiCheatModule.globalSwitchMode();
        int limit = switchMode == AntiCheatModule.SwitchMode.INVENTORY ? 36 : 9;
        for (int slot = 0; slot < limit; slot++) {
            if (isPearl(mc.player.getInventory().getItem(slot))) return true;
        }
        return false;
    }

    @Oa7hExclude
    private boolean isPearl(ItemStack stack) {
        return stack != null && stack.is(Items.ENDER_PEARL);
    }

    @Oa7hExclude
    private boolean shouldYawStep() {
        if (!yawStep.getValue()) return false;
        if (fallFlying.getValue()) return true;
        ElytraFlyModule elytraFly = ElytraFlyModule.getInstance();
        return !mc.player.isFallFlying() && (elytraFly == null || !elytraFly.isEnabled());
    }

    @Oa7hExclude
    private Vec3 snappedTarget() {
        double x = mc.player.getX();
        double z = mc.player.getZ();
        return new Vec3(
                x + Mth.clamp(closest(x, Math.floor(x) + 0.241, Math.floor(x) + 0.759) - x, -0.2, 0.2),
                mc.player.getY() - 0.5,
                z + Mth.clamp(closest(z, Math.floor(z) + 0.241, Math.floor(z) + 0.759) - z, -0.2, 0.2)
        );
    }

    @Oa7hExclude
    private Angles stepTowards(Angles desired) {
        if (Booger.rotationManager == null || steps.getValue() >= 1.0) return desired;
        float progress = steps.getValue().floatValue();
        float yaw = Booger.rotationManager.getServerYaw();
        float pitch = Booger.rotationManager.getServerPitch();
        return new Angles(yaw + Mth.wrapDegrees(desired.yRot() - yaw) * progress,
                pitch + (desired.xRot() - pitch) * progress);
    }

    @Oa7hExclude
    private float correctYaw() {
        if (!correct.getValue()) return mc.player.getYRot();
        if (dynamicPitch.getValue()) return Angles.pos(correctTarget()).yRot();
        return Mth.wrapDegrees(Angles.pos(mc.player.blockPosition().getCenter()).yRot() - 180.0f);
    }

    @Oa7hExclude
    private float correctPitch() {
        if (correct.getValue() && dynamicPitch.getValue()) return Angles.pos(correctTarget()).xRot();
        return pitch.getValue().floatValue();
    }

    @Oa7hExclude
    private Vec3 correctTarget() {
        BlockPos base = mc.player.blockPosition();
        Vec3 center = base.getCenter();
        Vec3 closest = center;
        double closestDistance = Double.MAX_VALUE;
        for (int x : new int[]{1, -1}) {
            for (int z : new int[]{1, -1}) {
                BlockPos xPos = base.offset(x, 0, 0);
                BlockPos zPos = base.offset(0, 0, z);
                BlockPos diagonal = base.offset(x, 0, z);
                boolean candidate = onlyHard.getValue()
                        ? isHard(xPos) || isHard(zPos) || isHard(diagonal)
                        : !mc.level.getBlockState(xPos).isAir()
                        || !mc.level.getBlockState(zPos).isAir()
                        || !mc.level.getBlockState(diagonal).isAir();
                if (!candidate) continue;

                Vec3 point = center.add(x * factor.getValue(), 0.0, z * factor.getValue());
                double distance = point.distanceToSqr(mc.player.position());
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closest = point;
                }
            }
        }
        return closest;
    }

    @Oa7hExclude
    private boolean isHard(BlockPos pos) {
        return mc.level.getBlockState(pos).getDestroySpeed(mc.level, pos) < 0.0f;
    }

    @Oa7hExclude
    private static double closest(double value, double low, double high) {
        return high - value > value - low ? low : high;
    }

    public enum Mode {
        PEARL
    }

    public enum Timing {
        PRE,
        POST,
        ALL
    }
}
