package studio.booger.features.modules.movement;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

public class ScaffoldModule extends Module {
    private static ScaffoldModule INSTANCE;

    public final Setting<Boolean> tower = bool("Tower", true);

    public final Setting<Boolean> packetPlace = bool("PacketPlace", false);
    public final Setting<Boolean> safeWalk = bool("SafeWalk", false);
    public final Setting<Boolean> rotate = bool("Rotate", true);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);

    public final Setting<Boolean> yawStep = bool("YawStep", false);
    public final Setting<Boolean> onlyLooking = bool("OnlyLooking", true);
    public final Setting<Double> fov = num("Fov", 20.0, 5.0, 360.0, 1.0);
    public final Setting<Integer> priority = num("Priority", 10, 0, 100);

    private BlockPos placePos;

    public ScaffoldModule() {
        super("Scaffold", "Places blocks below you with fast motion tower.", Category.MOVEMENT);
        INSTANCE = this;

        rotateMode.setVisibility(value -> rotate.getValue());
        yawStep.setVisibility(value -> rotate.getValue());
        onlyLooking.setVisibility(value -> rotate.getValue() && yawStep.getValue());
        fov.setVisibility(value -> rotate.getValue() && yawStep.getValue() && onlyLooking.getValue());
        priority.setVisibility(value -> rotate.getValue());
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == MoveEvent.class ? -100 : 0;
    }

    @Override
    public void onEnable() {
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        placePos = null;
    }

    @Override
    public void onDisable() {
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        placePos = null;
        if (Booger.switchManager != null) Booger.switchManager.revert();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.gameMode == null) return;

        updateMotionTower();

        int blockSlot = findBlockSlot();
        if (blockSlot < 0) {
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
            return;
        }

        BlockPos below = mc.player.blockPosition().below();
        Direction movementDirection = null;
        BlockPos candidate = below;

        if (!InteractionUtil.isPlaceable(candidate, false)) {
            movementDirection = getMovementDirection();
            if (movementDirection == null) return;
            candidate = below.relative(movementDirection);
            if (!InteractionUtil.isPlaceable(candidate, false)) return;
        }

        Direction side = movementDirection == null || candidate.equals(below)
                ? InteractionUtil.calcSide(candidate)
                : InteractionUtil.getPlaceSide(candidate, movementDirection.getOpposite(), 6.0);

        if (side != null && mc.level.getBlockState(candidate.relative(side)).canBeReplaced()) {
            side = null;
        }
        if (side == null) return;

        Vec3 hit = candidate.relative(side).getCenter()
                .add(-side.getStepX() * 0.5, -side.getStepY() * 0.5, -side.getStepZ() * 0.5);
        placePos = candidate;

        if (yawStep.getValue() && onlyLooking.getValue()
                && Booger.rotationManager != null
                && !Booger.rotationManager.inFov(Angles.pos(hit), fov.getValue().floatValue())) {
            return;
        }

        BlockPos finalCandidate = candidate;
        Direction finalSide = side;
        Runnable placeAction = () -> place(finalCandidate, finalSide);

        if (!rotate.getValue()) {
            placeAction.run();
            return;
        }

        RotateMode resolved = resolveRotateMode();
        if (resolved == RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(hit), priority.getValue(), placeAction);
        } else if (resolved == RotateMode.SMOOTH || resolved == RotateMode.ONTICK) {
            Booger.rotationManager.sync(Angles.pos(hit), priority.getValue(), placeAction,
                    resolved.toClientMode(), this, () -> isCurrentTarget(finalCandidate));
        } else {
            placeAction.run();
        }
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (!safeWalk.getValue() || nullCheck() || !mc.player.onGround()
                || mc.options.keyJump.isDown() || event.getVec() == null) return;
        event.setVec(backOffFromEdge(event.getVec()));
    }

    private void place(BlockPos candidate, Direction supportSide) {
        if (nullCheck() || mc.gameMode == null || !InteractionUtil.isPlaceable(candidate, false)) return;

        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (Booger.switchManager == null || !Booger.switchManager.switchTo(this::isBlockStack, mode)) return;

        try {
            InteractionUtil.place(candidate, false, net.minecraft.world.InteractionHand.MAIN_HAND,
                    packetPlace.getValue(), supportSide);
        } finally {
            Booger.switchManager.revert();
        }
    }

    private void updateMotionTower() {
        if (!isTowering()) return;

        if (mc.player.onGround()) {
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, 0.42, mc.player.getDeltaMovement().z);
        }

        else if (mc.player.getDeltaMovement().y < 0.1) {
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, -0.3, mc.player.getDeltaMovement().z);
        }
    }

    private boolean isTowering() {
        return tower.getValue() && mc.options.keyJump.isDown() && !isMoving();
    }

    public static boolean shouldDelayTowerJump() {
        ScaffoldModule module = INSTANCE;
        return module != null && module.isEnabled() && !nullCheck() && module.isTowering();
    }

    private boolean isCurrentTarget(BlockPos candidate) {
        return candidate != null && candidate.equals(placePos)
                && InteractionUtil.isPlaceable(candidate, false);
    }

    private int findBlockSlot() {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (isBlockStack(stack)) return slot;
        }
        return -1;
    }

    private boolean isBlockStack(ItemStack stack) {
        return stack != null && stack.getItem() instanceof BlockItem;
    }

    private boolean isMoving() {
        var input = mc.player.input.getMoveVector();
        return input.x != 0.0f || input.y != 0.0f;
    }

    private Direction getMovementDirection() {
        Vec2 input = mc.player.input.getMoveVector();
        if (input.x == 0.0f && input.y == 0.0f) return null;

        double yaw = Math.toRadians(mc.player.getYRot());
        double x = input.y * -Math.sin(yaw) + input.x * Math.cos(yaw);
        double z = input.y * Math.cos(yaw) + input.x * Math.sin(yaw);
        if (Math.abs(x) >= Math.abs(z)) {
            return x >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private Vec3 backOffFromEdge(Vec3 movement) {
        double x = movement.x;
        double z = movement.z;
        double step = 0.05;

        while (x != 0.0 && !hasGroundAfter(x, 0.0)) {
            double next = Math.copySign(Math.max(0.0, Math.abs(x) - step), x);
            if (next == x) break;
            x = next;
        }
        while (z != 0.0 && !hasGroundAfter(0.0, z)) {
            double next = Math.copySign(Math.max(0.0, Math.abs(z) - step), z);
            if (next == z) break;
            z = next;
        }
        while (x != 0.0 && z != 0.0 && !hasGroundAfter(x, z)) {
            double nextX = Math.copySign(Math.max(0.0, Math.abs(x) - step), x);
            double nextZ = Math.copySign(Math.max(0.0, Math.abs(z) - step), z);
            if (nextX == x && nextZ == z) break;
            x = nextX;
            z = nextZ;
        }
        return new Vec3(x, movement.y, z);
    }

    private boolean hasGroundAfter(double x, double z) {
        AABB box = mc.player.getBoundingBox().move(x, 0.0, z).move(0.0, -0.08, 0.0);
        return mc.level.getBlockCollisions(mc.player, box).iterator().hasNext();
    }

    private RotateMode resolveRotateMode() {
        RotateMode mode = rotateMode.getValue();
        if (mode != RotateMode.DEFAULT) return mode;
        AntiCheatModule settings = AntiCheatModule.getInstance();
        if (settings == null) return RotateMode.NONE;
        return switch (settings.rotateMode.getValue()) {
            case SMOOTH -> RotateMode.SMOOTH;
            case ONTICK -> RotateMode.ONTICK;
            case C06 -> RotateMode.C06;
            case NONE -> RotateMode.NONE;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode mode = switchMode.getValue();
        if (mode != SwitchMode.DEFAULT) return mode.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;

        public AntiCheatModule.RotateMode toClientMode() {
            return switch (this) {
                case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
                case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
                case C06 -> AntiCheatModule.RotateMode.C06;
                case DEFAULT, NONE -> AntiCheatModule.RotateMode.NONE;
            };
        }
    }

    public enum SwitchMode {
        DEFAULT, NONE, NORMAL, SILENT, INVENTORY;

        private AntiCheatModule.SwitchMode toClientMode() {
            return switch (this) {
                case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
                case SILENT -> AntiCheatModule.SwitchMode.SILENT;
                case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
                case DEFAULT, NONE -> AntiCheatModule.SwitchMode.NONE;
            };
        }
    }
}
