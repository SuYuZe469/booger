package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.Comparator;
import java.util.function.Predicate;

public final class PistonCrystalModule extends Module {

    public static final int ROTATION_PRIORITY = 860;
    public static PistonCrystalModule INSTANCE;

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;

        AntiCheatModule.RotateMode toClientMode() {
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

        AntiCheatModule.SwitchMode toClientMode() {
            return switch (this) {
                case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
                case SILENT -> AntiCheatModule.SwitchMode.SILENT;
                case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
                case DEFAULT, NONE -> AntiCheatModule.SwitchMode.NONE;
            };
        }
    }

    public enum SwingMode {
        AUTO, MAIN, OFF, PACKET, NONE
    }

    private enum CleanupStage {
        NONE,
        WAIT_MINE_DELAY,
        MINE_REDSTONE
    }

    public final Setting<Double> targetRange = num("TargetRange", 10.0, 2.0, 10.0, 0.5);
    public final Setting<Double> placeRange = num("PlaceRange", 6.0, 2.0, 6.0, 0.1);
    public final Setting<Long> placeDelay = num("PlaceDelay", 50L, 0L, 300L, 5L);
    public final Setting<Long> posUpdateDelay = num("PosUpdateDelay", 250L, 50L, 1000L, 25L);
    public final Setting<Long> confirmTimeout = num("ConfirmTimeout", 300L, 100L, 1000L, 50L);
    public final Setting<Boolean> strict = bool("Strict", false);

    public final Setting<Boolean> onlyHole = bool("OnlyHole", false);

    public final Setting<Boolean> autoMine = bool("AutoMine", true);
    public final Setting<Long> mineDelay = num("MineDelay", 150L, 0L, 1000L, 10L);

    public final Setting<Boolean> fire = bool("Fire", true);
    public final Setting<Boolean> pauseOnUse = bool("PauseOnUse", true);
    public final Setting<Boolean> containerPause = bool("ContainerPause", true);

    public final Setting<Boolean> rotate = bool("Rotate", true);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.PACKET);

    public final Setting<Long> pushStuckTimeout = num("PushStuckTimeout", 800L, 200L, 5000L, 50L);

    public final Setting<Boolean> render = bool("Render", false);
    public final Setting<Color> pistonColor = color("PistonColor", 0, 150, 255, 80);
    public final Setting<Color> crystalColor = color("CrystalBaseColor", 150, 0, 255, 80);
    public final Setting<Color> redstoneColor = color("RedstoneColor", 255, 50, 50, 80);

    private final Timer placeTimer = new Timer();
    private final Timer scanTimer = new Timer();

    private final Timer pistonAttemptTimer = new Timer();
    private final Timer crystalAttemptTimer = new Timer();
    private final Timer redstoneAttemptTimer = new Timer();

    private final Timer mineDelayTimer = new Timer();
    private final Timer pistonStuckTimer = new Timer();
    private boolean pistonWasExtended = false;

    private Player target;
    private Player lastTarget;

    private BlockPos bestPistonPos;
    private BlockPos bestCrystalBase;
    private BlockPos bestHolePos;
    private BlockPos bestRedstonePos;

    private Direction bestFacing;
    private Direction lockedSide;

    private double bestDistance = Double.MAX_VALUE;

    private CleanupStage cleanupStage = CleanupStage.NONE;
    private BlockPos cleanupRedstonePos;

    public PistonCrystalModule() {
        super("PistonCrystal", "Stable locked piston crystal engine.", Category.COMBAT);
        INSTANCE = this;

        rotateMode.setVisibility(v -> rotate.getValue());
        confirmTimeout.setVisibility(v -> strict.getValue());
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {
        resetState();

        if (Booger.rotationManager != null) {
            Booger.rotationManager.cancel(this);
        }

        if (Booger.switchManager != null) {
            Booger.switchManager.revertOwned(this);
        }
    }

    private void resetState() {
        target = null;
        lastTarget = null;

        bestPistonPos = null;
        bestCrystalBase = null;
        bestHolePos = null;
        bestRedstonePos = null;
        bestFacing = null;
        lockedSide = null;

        bestDistance = Double.MAX_VALUE;

        placeTimer.reset();
        scanTimer.reset();

        pistonAttemptTimer.reset();
        crystalAttemptTimer.reset();
        redstoneAttemptTimer.reset();

        pistonWasExtended = false;
        pistonStuckTimer.reset();

        clearCleanup();
    }

    private void clearActivePlan() {
        bestPistonPos = null;
        bestCrystalBase = null;
        bestHolePos = null;
        bestRedstonePos = null;
        bestFacing = null;
        bestDistance = Double.MAX_VALUE;

        pistonWasExtended = false;
        pistonStuckTimer.reset();
    }

    private void clearCleanup() {
        cleanupStage = CleanupStage.NONE;
        cleanupRedstonePos = null;
        mineDelayTimer.reset();
    }

    private boolean isConfirmReady(Timer attemptTimer) {
        if (!strict.getValue()) {
            return true;
        }

        return attemptTimer.passedMs(confirmTimeout.getValue());
    }

    private boolean isInBedrockHole(Player player) {
        BlockPos feetPos = player.blockPosition();

        if (isBedrockHole1x1(feetPos)) {
            return true;
        }

        return isBedrockHole1x2(feetPos);
    }

    private boolean isBedrockHole1x1(BlockPos feetPos) {
        if (!mc.level.getBlockState(feetPos.below()).is(Blocks.BEDROCK)) {
            return false;
        }

        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!mc.level.getBlockState(feetPos.relative(dir)).is(Blocks.BEDROCK)) {
                return false;
            }
        }

        return true;
    }

    private boolean isBedrockHole1x2(BlockPos feetPos) {
        BlockPos upperPos = feetPos.above();

        if (!mc.level.getBlockState(feetPos.below()).is(Blocks.BEDROCK)) {
            return false;
        }

        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!mc.level.getBlockState(feetPos.relative(dir)).is(Blocks.BEDROCK)) {
                return false;
            }
        }

        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!mc.level.getBlockState(upperPos.relative(dir)).is(Blocks.BEDROCK)) {
                return false;
            }
        }

        return true;
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) {
            return;
        }

        if (pauseOnUse.getValue() && mc.player.isUsingItem()) {
            return;
        }

        if (containerPause.getValue() && mc.screen instanceof AbstractContainerScreen<?>) {
            return;
        }

        if (!autoMine.getValue()) {
            clearCleanup();
        }

        target = findTarget();

        if (target == null) {
            if (cleanupStage != CleanupStage.NONE && autoMine.getValue()) {
                updatePostPushCleanup();
                return;
            }

            resetState();
            return;
        }

        if (onlyHole.getValue() && !isInBedrockHole(target)) {
            if (cleanupStage != CleanupStage.NONE && autoMine.getValue()) {
                updatePostPushCleanup();
            }
            clearActivePlan();
            return;
        }

        if (target != lastTarget) {
            lastTarget = target;
            lockedSide = null;
            clearActivePlan();
            scanTimer.reset();
        }

        BlockPos targetPos = target.blockPosition();

        boolean crystalInHole = checkAndAttackPushedCrystal(targetPos);

        if (crystalInHole && autoMine.getValue()) {
            beginPostPushCleanup();
        }

        if (cleanupStage != CleanupStage.NONE && autoMine.getValue()) {
            updatePostPushCleanup();
            return;
        }

        if (crystalInHole) {
            return;
        }

        if (!hasItem(this::isPistonItem)
                || !hasItem(stack -> stack.is(Items.REDSTONE_BLOCK))
                || !hasItem(stack -> stack.is(Items.END_CRYSTAL))) {
            return;
        }

        if (scanTimer.passedMs(posUpdateDelay.getValue()) || bestPistonPos == null) {
            scanTimer.reset();
            searchBestSetup(targetPos);
        }

        if (bestPistonPos != null && placeTimer.passedMs(placeDelay.getValue())) {
            placeTimer.reset();
            doPistonPipeline();
        }
    }

    private void searchBestSetup(BlockPos targetPos) {
        if (isCurrentSetupStillValid(targetPos)) {
            return;
        }

        clearActivePlan();

        if (lockedSide != null) {
            searchHoleLevel(targetPos.above(), lockedSide);

            if (bestPistonPos == null) {
                searchHoleLevel(targetPos.above(2), lockedSide);
            }
        }

        if (bestPistonPos == null) {
            searchHoleLevel(targetPos.above(), null);

            if (bestPistonPos == null) {
                searchHoleLevel(targetPos.above(2), null);
            }
        }

        if (bestFacing != null) {
            lockedSide = bestFacing.getOpposite();
        }
    }

    private boolean isCurrentSetupStillValid(BlockPos targetPos) {
        if (bestPistonPos == null
                || bestCrystalBase == null
                || bestHolePos == null
                || bestRedstonePos == null
                || bestFacing == null) {
            return false;
        }

        if (!bestHolePos.equals(targetPos.above())
                && !bestHolePos.equals(targetPos.above(2))) {
            return false;
        }

        return isWithinPlaceRange(Vec3.atCenterOf(bestPistonPos))
                && isWithinPlaceRange(new Vec3(
                bestCrystalBase.getX() + 0.5,
                bestCrystalBase.getY() + 1.0,
                bestCrystalBase.getZ() + 0.5
        ))
                && isWithinPlaceRange(Vec3.atCenterOf(bestRedstonePos));
    }

    private void searchHoleLevel(BlockPos holePos, Direction onlyDir) {
        if (!mc.level.getBlockState(holePos).canBeReplaced()) {
            return;
        }

        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (onlyDir != null && dir != onlyDir) {
                continue;
            }

            BlockPos crystalPos = holePos.relative(dir);
            BlockPos crystalBase = crystalPos.below();

            if (!canPlanCrystal(crystalBase)) {
                continue;
            }

            Direction pushDir = dir.getOpposite();

            checkPistonCandidate(crystalPos.relative(dir), pushDir, crystalBase, holePos);
            checkPistonCandidate(crystalPos.relative(dir).above(), pushDir, crystalBase, holePos);

            int offsetX = dir.getStepZ();
            int offsetZ = dir.getStepX();

            checkPistonCandidate(crystalPos.relative(dir).offset(offsetX, 0, offsetZ), pushDir, crystalBase, holePos);
            checkPistonCandidate(crystalPos.relative(dir).offset(-offsetX, 0, -offsetZ), pushDir, crystalBase, holePos);
        }
    }

    private void checkPistonCandidate(
            BlockPos pistonPos,
            Direction pushDir,
            BlockPos crystalBase,
            BlockPos holePos
    ) {
        BlockPos crystalPos = crystalBase.above();

        if (!isWithinPlaceRange(Vec3.atCenterOf(pistonPos))) {
            return;
        }

        if (!canPlanCrystal(crystalBase)) {
            return;
        }

        BlockState pistonState = mc.level.getBlockState(pistonPos);

        boolean correctPiston = pistonState.getBlock() instanceof PistonBaseBlock
                && pistonState.getValue(BlockStateProperties.FACING) == pushDir;

        if (correctPiston && pistonState.getValue(BlockStateProperties.EXTENDED)) {
            return;
        }

        if (!correctPiston) {
            if (!canPlace(pistonPos)) {
                return;
            }

            if (hasBlockingEntity1x1(pistonPos)) {
                return;
            }
        }

        if (!isPistonPushPlanValid(pistonPos, pushDir, crystalPos)) {
            return;
        }

        BlockPos plannedRedstone = findPlannedRedstonePosition(pistonPos, crystalPos, holePos, pushDir);

        if (plannedRedstone == null) {
            return;
        }

        double distance = mc.player.distanceToSqr(Vec3.atCenterOf(pistonPos));

        if (distance < bestDistance) {
            bestDistance = distance;

            bestPistonPos = pistonPos.immutable();
            bestCrystalBase = crystalBase.immutable();
            bestHolePos = holePos.immutable();
            bestRedstonePos = plannedRedstone.immutable();
            bestFacing = pushDir;
        }
    }

    private boolean canPlanCrystal(BlockPos crystalBase) {
        BlockPos crystalPos = crystalBase.above();
        BlockPos crystalTopPos = crystalPos.above();

        if (!isCrystalBase(mc.level.getBlockState(crystalBase))) {
            return false;
        }

        if (!mc.level.getBlockState(crystalPos).canBeReplaced()) {
            return false;
        }

        if (!mc.level.getBlockState(crystalTopPos).canBeReplaced()) {
            return false;
        }

        if (hasBlockingEntity1x1(crystalPos)) {
            return false;
        }

        if (hasBlockingEntity1x1(crystalTopPos)) {
            return false;
        }

        return isWithinPlaceRange(new Vec3(
                crystalBase.getX() + 0.5,
                crystalBase.getY() + 1.0,
                crystalBase.getZ() + 0.5
        ));
    }

    private AABB getPlannedCrystalBox(BlockPos crystalPos) {
        return new AABB(crystalPos)
                .inflate(0.5, 0.0, 0.5)
                .expandTowards(0.0, 1.0, 0.0);
    }

    private boolean isPistonPushPlanValid(BlockPos pistonPos, Direction facing, BlockPos crystalPos) {
        BlockPos pistonHeadPos = pistonPos.relative(facing);

        if (!mc.level.getBlockState(pistonHeadPos).canBeReplaced()) {
            return false;
        }

        AABB pistonHeadBox = new AABB(pistonHeadPos);
        AABB crystalBox = getPlannedCrystalBox(crystalPos);

        return pistonHeadBox.intersects(crystalBox);
    }

    private BlockPos findPlannedRedstonePosition(
            BlockPos pistonPos,
            BlockPos crystalPos,
            BlockPos holePos,
            Direction facing
    ) {
        BlockPos back = pistonPos.relative(facing.getOpposite());

        if (isValidPlannedRedstoneSpot(back, crystalPos, holePos)) {
            return back.immutable();
        }

        for (Direction direction : Direction.values()) {
            if (direction == facing || direction == facing.getOpposite()) {
                continue;
            }

            BlockPos candidate = pistonPos.relative(direction);

            if (isValidPlannedRedstoneSpot(candidate, crystalPos, holePos)) {
                return candidate.immutable();
            }
        }

        return null;
    }

    private boolean isValidPlannedRedstoneSpot(BlockPos pos, BlockPos crystalPos, BlockPos holePos) {
        if (pos.equals(crystalPos) || pos.equals(holePos) || pos.equals(holePos.above())) {
            return false;
        }

        if (!isWithinPlaceRange(Vec3.atCenterOf(pos))) {
            return false;
        }

        BlockState state = mc.level.getBlockState(pos);

        if (state.is(Blocks.REDSTONE_BLOCK)) {
            return false;
        }

        if (!canPlace(pos)) {
            return false;
        }

        if (hasBlockingEntity1x1(pos)) {
            return false;
        }

        return !new AABB(pos).intersects(getPlannedCrystalBox(crystalPos));
    }

    private void doPistonPipeline() {
        if (cleanupStage != CleanupStage.NONE) {
            return;
        }

        if (bestPistonPos == null
                || bestCrystalBase == null
                || bestHolePos == null
                || bestRedstonePos == null
                || bestFacing == null) {
            return;
        }

        BlockPos crystalPos = bestCrystalBase.above();
        BlockState pistonState = mc.level.getBlockState(bestPistonPos);

        if (!isPistonReady(bestPistonPos, bestFacing)) {
            pistonWasExtended = false;

            if (pistonState.getBlock() instanceof PistonBaseBlock) {
                mineBlockRaw(bestPistonPos);
                return;
            }

            if (!isPistonPushPlanValid(bestPistonPos, bestFacing, crystalPos)) {
                return;
            }

            if (!canPlace(bestPistonPos)) {
                return;
            }

            if (hasBlockingEntity1x1(bestPistonPos)) {
                return;
            }

            if (!isConfirmReady(pistonAttemptTimer)) {
                return;
            }

            pistonAttemptTimer.reset();
            placePiston(bestPistonPos, bestFacing);
            return;
        }

        boolean extendedNow = isPistonExtended(bestPistonPos);

        if (extendedNow) {
            if (!pistonWasExtended) {
                pistonWasExtended = true;
                pistonStuckTimer.reset();
            }

            if (pistonStuckTimer.passedMs(pushStuckTimeout.getValue())) {
                mineBlockRaw(bestPistonPos);
                pistonWasExtended = false;
                return;
            }

            return;
        } else {
            pistonWasExtended = false;
        }

        if (!isCrystalPresentAtBase(bestCrystalBase)) {
            if (!canPlanCrystal(bestCrystalBase)) {
                return;
            }

            if (!isConfirmReady(crystalAttemptTimer)) {
                return;
            }

            crystalAttemptTimer.reset();
            placeCrystal(bestCrystalBase);
            return;
        }

        if (fire.getValue()
                && hasItem(stack -> stack.is(Items.FLINT_AND_STEEL))
                && !mc.level.getBlockState(bestHolePos).is(Blocks.FIRE)) {
            if (doFire(bestHolePos)) {
                return;
            }
        }

        BlockState redstoneState = mc.level.getBlockState(bestRedstonePos);

        if (redstoneState.is(Blocks.REDSTONE_BLOCK)) {
            return;
        }

        if (!canPlace(bestRedstonePos)) {
            return;
        }

        if (hasBlockingEntity1x1(bestRedstonePos)) {
            return;
        }

        if (!isConfirmReady(redstoneAttemptTimer)) {
            return;
        }

        redstoneAttemptTimer.reset();
        placeBlock(bestRedstonePos, stack -> stack.is(Items.REDSTONE_BLOCK));
    }

    private boolean isPistonReady(BlockPos pistonPos, Direction facing) {
        BlockState state = mc.level.getBlockState(pistonPos);

        return state.getBlock() instanceof PistonBaseBlock
                && state.getValue(BlockStateProperties.FACING) == facing;
    }

    private boolean isPistonExtended(BlockPos pistonPos) {
        BlockState state = mc.level.getBlockState(pistonPos);

        return state.getBlock() instanceof PistonBaseBlock
                && state.getValue(BlockStateProperties.EXTENDED);
    }

    private boolean isCrystalPresentAtBase(BlockPos basePos) {
        double centerX = basePos.getX() + 0.5;
        double centerZ = basePos.getZ() + 0.5;
        AABB box = new AABB(basePos.above()).inflate(0.5);

        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, box, Entity::isAlive)) {

            double distSq = (crystal.getX() - centerX) * (crystal.getX() - centerX)
                    + (crystal.getZ() - centerZ) * (crystal.getZ() - centerZ);
            if (distSq < 0.25) {
                return true;
            }
        }
        return false;
    }

    private boolean checkAndAttackPushedCrystal(BlockPos targetPos) {
        BlockPos[] checkPositions = new BlockPos[]{
                targetPos,
                targetPos.above(),
                targetPos.above(2),
                bestHolePos,
                bestHolePos != null ? bestHolePos.above() : null
        };

        for (BlockPos hole : checkPositions) {
            if (hole == null) continue;

            EndCrystal validCrystal = findPushedCrystalForHole(hole);
            if (validCrystal != null) {
                breakCrystal(validCrystal);
                return true;
            }
        }

        return false;
    }

    private EndCrystal findPushedCrystalForHole(BlockPos holePos) {
        AABB holeBox = new AABB(holePos);
        double holeCenterX = holePos.getX() + 0.5;
        double holeCenterZ = holePos.getZ() + 0.5;

        for (EndCrystal crystal : mc.level.getEntitiesOfClass(
                EndCrystal.class,
                holeBox.inflate(1.2),
                Entity::isAlive
        )) {

            if (bestCrystalBase != null) {
                double baseCenterX = bestCrystalBase.getX() + 0.5;
                double baseCenterZ = bestCrystalBase.getZ() + 0.5;

                double distToHole = (crystal.getX() - holeCenterX) * (crystal.getX() - holeCenterX)
                        + (crystal.getZ() - holeCenterZ) * (crystal.getZ() - holeCenterZ);

                double distToBase = (crystal.getX() - baseCenterX) * (crystal.getX() - baseCenterX)
                        + (crystal.getZ() - baseCenterZ) * (crystal.getZ() - baseCenterZ);

                boolean pistonExtended = bestPistonPos != null && isPistonExtended(bestPistonPos);
                if (!pistonExtended && distToBase <= distToHole) {
                    continue;
                }

                if (distToHole < distToBase || crystal.getBoundingBox().intersects(holeBox)) {
                    return crystal;
                }
            } else {

                if (crystal.getBoundingBox().intersects(holeBox)
                        || crystal.distanceToSqr(holeCenterX, holePos.getY() + 0.5, holeCenterZ) < 1.0) {
                    return crystal;
                }
            }
        }

        return null;
    }

    private void breakCrystal(EndCrystal crystal) {
        if (crystal == null || !crystal.isAlive()) {
            return;
        }

        Vec3 aim = new Vec3(
                crystal.getX(),
                crystal.getY() + crystal.getBbHeight() * 0.5,
                crystal.getZ()
        );

        executeWithRotation(Angles.pos(aim), () -> {
            mc.player.connection.send(
                    ServerboundInteractPacket.createAttackPacket(
                            crystal,
                            mc.player.isShiftKeyDown()
                    )
            );

            swing(InteractionHand.MAIN_HAND, null);
        });
    }

    private void beginPostPushCleanup() {
        if (cleanupStage != CleanupStage.NONE) {
            return;
        }

        if (SpeedMineModule.INSTANCE == null || !SpeedMineModule.INSTANCE.isEnabled()) {
            return;
        }

        if (bestRedstonePos == null) {
            return;
        }

        cleanupRedstonePos = bestRedstonePos.immutable();

        mineDelayTimer.reset();
        cleanupStage = CleanupStage.WAIT_MINE_DELAY;
    }

    private void updatePostPushCleanup() {
        if (cleanupRedstonePos == null) {
            clearCleanup();
            return;
        }

        switch (cleanupStage) {
            case NONE -> {
            }

            case WAIT_MINE_DELAY -> {
                if (!mineDelayTimer.passedMs(mineDelay.getValue())) {
                    return;
                }

                cleanupStage = CleanupStage.MINE_REDSTONE;
            }

            case MINE_REDSTONE -> {
                BlockState redstoneState = mc.level.getBlockState(cleanupRedstonePos);

                if (redstoneState.is(Blocks.REDSTONE_BLOCK)) {
                    mineBlockRaw(cleanupRedstonePos);
                    return;
                }

                finishPostPushCleanup();
            }
        }
    }

    private void finishPostPushCleanup() {
        clearCleanup();

        pistonAttemptTimer.reset();
        crystalAttemptTimer.reset();
        redstoneAttemptTimer.reset();
        placeTimer.reset();
    }

    private void mineBlockRaw(BlockPos pos) {
        if (!autoMine.getValue()) {
            return;
        }

        if (pos == null || SpeedMineModule.unbreakable(pos)) {
            return;
        }

        if (SpeedMineModule.INSTANCE != null && SpeedMineModule.INSTANCE.isEnabled()) {
            SpeedMineModule.INSTANCE.mine(pos);
        }
    }

    private boolean doFire(BlockPos holePos) {
        if (mc.level.getBlockState(holePos).is(Blocks.FIRE)) {
            return true;
        }

        BlockPos below = holePos.below();

        if (!mc.level.getBlockState(below).canBeReplaced()) {
            return placeBlock(holePos, stack -> stack.is(Items.FLINT_AND_STEEL));
        }

        return false;
    }

    private boolean placeBlock(BlockPos pos, Predicate<ItemStack> matcher) {
        BlockState current = mc.level.getBlockState(pos);

        if (matcher.test(new ItemStack(current.getBlock().asItem()))) {
            return true;
        }

        Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());

        if (side == null || Booger.switchManager == null) {
            return false;
        }

        Vec3 hit = InteractionUtil.getPlaceHitVec(pos, side);

        Runnable action = () -> {
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    matcher,
                    resolveSwitchMode(),
                    this
            );

            if (!lease.isUsable()) {
                return;
            }

            try {
                InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side);
            } finally {
                Booger.switchManager.revert(lease);
            }
        };

        executeWithRotation(Angles.pos(hit), action);
        return true;
    }

    private boolean placePiston(BlockPos pos, Direction pushDir) {
        Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());

        if (side == null || Booger.switchManager == null) {
            return false;
        }

        float yaw = dirToYaw(pushDir.getOpposite());
        float pitch = calcSafePitch(pos);

        Runnable action = () -> {
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    this::isPistonItem,
                    resolveSwitchMode(),
                    this
            );

            if (!lease.isUsable()) {
                return;
            }

            try {
                InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side);
            } finally {
                Booger.switchManager.revert(lease);
            }
        };

        executeWithRotation(new Angles(yaw, pitch), action);
        return true;
    }

    private boolean placeCrystal(BlockPos basePos) {
        if (Booger.switchManager == null) {
            return false;
        }

        BlockHitResult hit = new BlockHitResult(
                new Vec3(
                        basePos.getX() + 0.5,
                        basePos.getY() + 1.0,
                        basePos.getZ() + 0.5
                ),
                Direction.UP,
                basePos,
                false
        );

        Runnable action = () -> {
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.END_CRYSTAL),
                    resolveSwitchMode(),
                    this
            );

            if (!lease.isUsable()) {
                return;
            }

            try {
                InteractionResult result = mc.gameMode.useItemOn(
                        mc.player,
                        InteractionHand.MAIN_HAND,
                        hit
                );

                swing(InteractionHand.MAIN_HAND, result);
            } finally {
                Booger.switchManager.revert(lease);
            }
        };

        executeWithRotation(hit.getLocation(), action);
        return true;
    }

    private void executeWithRotation(Angles angles, Runnable action) {
        AntiCheatModule.RotateMode mode = resolveRotateMode();

        if (!rotate.getValue()
                || angles == null
                || mode == AntiCheatModule.RotateMode.NONE
                || Booger.rotationManager == null) {
            action.run();
            return;
        }

        if (mode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(angles, ROTATION_PRIORITY, action);
            return;
        }

        Booger.rotationManager.sync(angles, ROTATION_PRIORITY, action, mode, this, this::isEnabled);
    }
    private void executeWithRotation(Vec3 aim, Runnable action) {
        executeWithRotation(Angles.pos(aim), action);
    }

    private boolean canPlace(BlockPos pos) {
        return mc.level.getBlockState(pos).canBeReplaced()
                && InteractionUtil.getPlaceSide(pos, placeRange.getValue()) != null;
    }

    private boolean isWithinPlaceRange(Vec3 pos) {
        double range = placeRange.getValue();

        return mc.player.getEyePosition().distanceToSqr(pos) <= range * range;
    }

    private boolean isCrystalBase(BlockState state) {
        return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
    }

    private boolean hasBlockingEntity1x1(BlockPos pos) {
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), Entity::isAlive)) {
            if (!(entity instanceof ItemEntity) && !(entity instanceof ExperienceOrb)) {
                return true;
            }
        }

        return false;
    }

    private float calcSafePitch(BlockPos pos) {
        double dy = (pos.getY() + 0.5) - (mc.player.getY() + mc.player.getEyeHeight());
        double dx = (pos.getX() + 0.5) - mc.player.getX();
        double dz = (pos.getZ() + 0.5) - mc.player.getZ();

        double distance = Math.sqrt(dx * dx + dz * dz);

        float pitch = (float) -Math.toDegrees(Math.atan2(dy, distance));

        return Math.max(-25.0f, Math.min(25.0f, pitch));
    }

    private float dirToYaw(Direction dir) {
        return switch (dir) {
            case EAST -> -90.0f;
            case WEST -> 90.0f;
            case NORTH -> 180.0f;
            case SOUTH -> 0.0f;
            default -> mc.player.getYRot();
        };
    }

    private boolean isPistonItem(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof PistonBaseBlock;
    }

    private boolean hasItem(Predicate<ItemStack> matcher) {
        for (int slot = 0; slot < 36; slot++) {
            if (matcher.test(mc.player.getInventory().getItem(slot))) {
                return true;
            }
        }

        return false;
    }

    private void swing(InteractionHand hand, InteractionResult result) {
        switch (swingMode.getValue()) {
            case NONE -> {
            }
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> mc.player.connection.send(new ServerboundSwingPacket(hand));
            case AUTO -> mc.player.swing(hand);
        }
    }

    private Player findTarget() {
        return mc.level.players().stream()
                .filter(player -> player != mc.player)
                .filter(Player::isAlive)
                .filter(player -> !player.isSpectator())
                .filter(player -> !player.isCreative())
                .filter(player -> Booger.friendManager == null
                        || !Booger.friendManager.isFriend(player))
                .filter(player -> mc.player.distanceToSqr(player)
                        <= targetRange.getValue() * targetRange.getValue())
                .min(Comparator.<Player>comparingDouble(
                                player -> mc.player.distanceToSqr(player))
                        .thenComparingInt(Entity::getId))
                .orElse(null);
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        RotateMode current = rotateMode.getValue();

        if (current != RotateMode.DEFAULT) {
            return current.toClientMode();
        }

        AntiCheatModule antiCheat = AntiCheatModule.getInstance();

        return antiCheat == null
                ? AntiCheatModule.RotateMode.NONE
                : antiCheat.rotateMode.getValue();
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode current = switchMode.getValue();

        if (current != SwitchMode.DEFAULT) {
            return current.toClientMode();
        }

        AntiCheatModule antiCheat = AntiCheatModule.getInstance();

        return antiCheat == null
                ? AntiCheatModule.SwitchMode.NONE
                : antiCheat.switchMode.getValue();
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue() || bestPistonPos == null) {
            return;
        }

        RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(bestPistonPos), pistonColor.getValue());

        if (bestCrystalBase != null) {
            RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(bestCrystalBase), crystalColor.getValue());
        }

        if (bestRedstonePos != null) {
            RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(bestRedstonePos), redstoneColor.getValue());
        }
    }
}
