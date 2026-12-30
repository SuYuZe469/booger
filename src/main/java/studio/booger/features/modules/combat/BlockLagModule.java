package studio.booger.features.modules.combat;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BlockLagModule extends Module {

    public static final int ROTATION_PRIORITY = 800;

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);
    public final Setting<LagBackMode> lagMode = mode("LagMode", LagBackMode.SMART);
    public final Setting<LagBackMode> aboveLagMode = mode("MoveLagMode", LagBackMode.SMART);
    public final Setting<Boolean> disable = bool("Disable", true);
    public final Setting<Boolean> jumpDisable = bool("JumpDisable", true);
    public final Setting<Long> delay = num("Delay", 500L, 0L, 1000L);
    public final Setting<Long> webTime = num("WebTime", 0L, 0L, 500L);
    public final Setting<Boolean> enderChest = bool("EnderChest", true);
    public final Setting<Double> cuiCanHeight = num("CuiCanHeight", -2.5, -10.0, 10.0, 0.1);
    public final Setting<Boolean> antiLag = bool("AntiLag", false);
    public final Setting<Boolean> single = bool("SingleBlock", false);
    public final Setting<Boolean> detectMine = bool("DetectMining", false);
    public final Setting<Boolean> headFill = bool("HeadFill", true);
    public final Setting<Boolean> usingPause = bool("UsingPause", true);
    public final Setting<Boolean> down = bool("Down", true);
    public final Setting<Boolean> noSelfPos = bool("NoSelfPos", false);
    public final Setting<Boolean> packetPlace = bool("PacketPlace", false);
    public final Setting<Boolean> sound = bool("Sound", true);
    public final Setting<Integer> blocksPer = num("BlocksPer", 4, 1, 4);
    public final Setting<Boolean> breakCrystal = bool("Break", true);
    public final Setting<Boolean> wait = bool("Wait", true);
    public final Setting<Boolean> fakeMove = bool("FakeMove", true);
    public final Setting<Boolean> center = bool("AllowCenter", true);
    public final Setting<Double> preCorrect = num("PreCorrect", 0.617, 0.0, 1.0, 0.001);
    public final Setting<Double> moveDis = num("MoveDis", 0.255, 0.0, 1.0, 0.001);
    public final Setting<Double> moveDis2 = num("MoveDis2", 0.16, 0.0, 1.0, 0.001);
    public final Setting<Double> moveCorrect2 = num("Correct", 0.106, 0.0, 1.0, 0.001);
    public final Setting<Double> yOffset = num("YOffset", 0.032, 0.0, 1.0, 0.001);
    public final Setting<Double> smartX = num("SmartXZ", 2.0, 0.0, 10.0, 0.1);
    public final Setting<Double> smartUp = num("SmartUp", 10.0, 0.0, 10.0, 0.1);
    public final Setting<Double> smartDown = num("SmartDown", 0.0, 0.0, 10.0, 0.1);
    public final Setting<Double> smartDistance = num("SmartDistance", 7.0, 0.0, 10.0, 0.1);

    private final Timer timer = new Timer();
    private final Timer webTimer = new Timer();
    private final List<BlockPos> placeQueue = new ArrayList<>();
    private boolean placing;
    private boolean above;
    private boolean switched;
    private boolean disableNextTick;
    private int movementLockTicks;

    public BlockLagModule() {
        super("BlockLag", "ForeverHack Burrow port.", Category.COMBAT);
        jumpDisable.setVisibility(value -> !disable.getValue());
        delay.setVisibility(value -> !disable.getValue());
        wait.setVisibility(value -> disable.getValue());
        center.setParent(fakeMove);
        preCorrect.setParent(fakeMove);
        moveDis.setParent(fakeMove);
        moveDis2.setParent(fakeMove);
        moveCorrect2.setParent(fakeMove);
        yOffset.setParent(fakeMove);
        smartX.setVisibility(value -> usesSmartLag());
        smartUp.setVisibility(value -> usesSmartLag());
        smartDown.setVisibility(value -> usesSmartLag());
        smartDistance.setVisibility(value -> usesSmartLag());
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? ROTATION_PRIORITY : 0;
    }

    @Override
    public void onEnable() {
        placeQueue.clear();
        placing = false;
        switched = false;
        disableNextTick = false;
        movementLockTicks = 0;
    }

    @Override
    public void onDisable() {
        placeQueue.clear();
        placing = false;
        disableNextTick = false;
        movementLockTicks = 0;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        revertSwitch();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (disableNextTick) {
            disable();
            return;
        }
        if (movementLockTicks > 0) movementLockTicks--;
        if (nullCheck() || mc.gameMode == null || placing) return;
        if (!disable.getValue() && jumpDisable.getValue() && mc.options.keyJump.isDown()) {
            disable();
            return;
        }
        if (isInWeb()) {
            webTimer.reset();
            return;
        }
        if (usingPause.getValue() && mc.player.isUsingItem()) return;
        if (!webTimer.passedMs(webTime.getValue())) return;
        if (!disable.getValue() && !timer.passedMs(delay.getValue())) return;
        if (!mc.player.onGround()) return;
        if (antiLag.getValue() && !hasCollision(mc.player.blockPosition().below())) return;
        if (single.getValue() && isInsideBlock()) {
            if (disable.getValue()) disable();
            return;
        }

        beginBurrow();
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (placing || movementLockTicks > 0) {
            event.setX(0.0);
            event.setZ(0.0);
        }
    }

    private void beginBurrow() {
        if (!hasUsableBlock()) {
            disable();
            return;
        }

        double offset = single.getValue() ? 0.0 : 0.3;
        BlockPos pos1 = blockPos(mc.player.getX() + offset, mc.player.getY() + 0.5, mc.player.getZ() + offset);
        BlockPos pos2 = blockPos(mc.player.getX() - offset, mc.player.getY() + 0.5, mc.player.getZ() + offset);
        BlockPos pos3 = blockPos(mc.player.getX() + offset, mc.player.getY() + 0.5, mc.player.getZ() - offset);
        BlockPos pos4 = blockPos(mc.player.getX() - offset, mc.player.getY() + 0.5, mc.player.getZ() - offset);
        BlockPos pos5 = blockPos(mc.player.getX() + offset, mc.player.getY() + 1.5, mc.player.getZ() + offset);
        BlockPos pos6 = blockPos(mc.player.getX() - offset, mc.player.getY() + 1.5, mc.player.getZ() + offset);
        BlockPos pos7 = blockPos(mc.player.getX() + offset, mc.player.getY() + 1.5, mc.player.getZ() - offset);
        BlockPos pos8 = blockPos(mc.player.getX() - offset, mc.player.getY() + 1.5, mc.player.getZ() - offset);
        BlockPos pos9 = blockPos(mc.player.getX() + offset, mc.player.getY() - 1.0, mc.player.getZ() + offset);
        BlockPos pos10 = blockPos(mc.player.getX() - offset, mc.player.getY() - 1.0, mc.player.getZ() + offset);
        BlockPos pos11 = blockPos(mc.player.getX() + offset, mc.player.getY() - 1.0, mc.player.getZ() - offset);
        BlockPos pos12 = blockPos(mc.player.getX() - offset, mc.player.getY() - 1.0, mc.player.getZ() - offset);
        BlockPos playerPos = mc.player.blockPosition();

        boolean fillHead = false;
        if (!canPlace(pos1) && !canPlace(pos2) && !canPlace(pos3) && !canPlace(pos4)) {
            boolean headBlocked = !headFill.getValue()
                    || (!canPlace(pos5) && !canPlace(pos6) && !canPlace(pos7) && !canPlace(pos8));
            boolean downBlocked = !down.getValue() || (!canPlace(pos9) && !canPlace(pos10) && !canPlace(pos11) && !canPlace(pos12));
            if (headBlocked && downBlocked) {
                if (!wait.getValue() && disable.getValue()) disable();
                return;
            }
            fillHead = !headBlocked;
        }

        attackCrystals(pos1);
        attackCrystals(pos2);
        attackCrystals(pos3);
        attackCrystals(pos4);

        above = false;
        BlockPos headPos = playerPos.above(2);
        if (!fillHead && !isCrawling() && !isTrapped(headPos)
                && !isTrapped(headPos.east()) && !isTrapped(headPos.west())
                && !isTrapped(headPos.south()) && !isTrapped(headPos.north())
                && !isTrapped(headPos.east().north()) && !isTrapped(headPos.west().north())
                && !isTrapped(headPos.east().south()) && !isTrapped(headPos.west().south())) {
            sendPos(mc.player.getX(), mc.player.getY() + 0.4199999868869781, mc.player.getZ());
            sendPos(mc.player.getX(), mc.player.getY() + 0.7531999805212017, mc.player.getZ());
            sendPos(mc.player.getX(), mc.player.getY() + 0.9999957640154541, mc.player.getZ());
            sendPos(mc.player.getX(), mc.player.getY() + 1.1661092609382138, mc.player.getZ());
        } else {
            above = true;
            if (!fakeMove.getValue()) {
                if (!wait.getValue() && disable.getValue()) disable();
                return;
            }
            if (!fakeMove()) return;
        }

        if (Booger.switchManager == null || !Booger.switchManager.switchTo(this::isBurrowBlock, resolveSwitchMode())) return;
        switched = Booger.switchManager.isSwitched();
        mc.player.setDeltaMovement(0.0, mc.player.getDeltaMovement().y, 0.0);
        timer.reset();
        placeQueue.clear();
        placeQueue.add(playerPos);
        placeQueue.add(pos1);
        placeQueue.add(pos2);
        placeQueue.add(pos3);
        placeQueue.add(pos4);
        if (down.getValue()) {
            placeQueue.add(pos9);
            placeQueue.add(pos10);
            placeQueue.add(pos11);
            placeQueue.add(pos12);
        }
        if (headFill.getValue() && above) {
            placeQueue.add(pos5);
            placeQueue.add(pos6);
            placeQueue.add(pos7);
            placeQueue.add(pos8);
        }
        placing = true;
        executeAfterRotation();
    }

    private void executeAfterRotation() {
        if (!isEnabled() || nullCheck()) return;
        Runnable batch = this::placeBatch;
        RotateMode mode = resolveRotateMode();
        Angles down = new Angles(mc.player.getYRot(), 90.0f);
        switch (mode) {
            case C06 -> Booger.rotationManager.rotateC06(down, ROTATION_PRIORITY, batch);
            case SMOOTH, ONTICK -> Booger.rotationManager.sync(down, ROTATION_PRIORITY, batch, mode.toClientMode(), this,
                    () -> isEnabled() && placing);
            case DEFAULT, NONE -> batch.run();
        }
    }

    private void placeBatch() {
        if (!isEnabled() || nullCheck()) return;
        int progress = 0;
        Set<BlockPos> attempted = new HashSet<>();
        for (BlockPos target : placeQueue) {
            if (progress >= blocksPer.getValue() || !attempted.add(target) || !canPlace(target)) continue;
            Direction support = InteractionUtil.getPlaceSide(target, 6.0);
            if (support == null) continue;
            progress++;
            if (sound.getValue()) {
                mc.level.playLocalSound(target, SoundEvents.STONE_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 0.8f, false);
            }

            InteractionUtil.placeInSelf(target, InteractionHand.MAIN_HAND, packetPlace.getValue(), support);
        }
        finishBurrow();
    }

    private void finishBurrow() {
        if (!placing) return;
        placing = false;
        revertSwitch();
        sendLagBack(above ? aboveLagMode.getValue() : lagMode.getValue());
        movementLockTicks = 1;
        disableNextTick = disable.getValue();
    }

    private void sendLagBack(LagBackMode mode) {
        switch (mode) {
            case SMART -> sendSmartLag();
            case INVALID -> {
                for (int i = 0; i < 20; i++) sendPos(mc.player.getX(), mc.player.getY() + 1337.0, mc.player.getZ());
            }
            case TROLL_HACK -> sendPos(mc.player.getX(), mc.player.getY() + 2.3400880035762786, mc.player.getZ());
            case CUI_CAN -> sendPos(mc.player.getX(), mc.player.getY() - cuiCanHeight.getValue(), mc.player.getZ());
            case TO_VOID -> sendPos(mc.player.getX(), -70.0, mc.player.getZ());
            case TO_VOID_2 -> sendPos(mc.player.getX(), -7.0, mc.player.getZ());
            case NORMAL -> sendPos(mc.player.getX(), mc.player.getY() + 1.9, mc.player.getZ());
            case ROTATION -> {
                mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(-180.0f, -90.0f, false, mc.player.horizontalCollision));
                mc.player.connection.send(new ServerboundMovePlayerPacket.Rot(180.0f, 90.0f, false, mc.player.horizontalCollision));
            }
            case FLY -> {
                sendPos(mc.player.getX(), mc.player.getY() + 1.16610926093821, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 1.170005801788139, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 1.2426308013947485, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 2.3400880035762786, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 2.640088003576279, mc.player.getZ());
            }
            case GLIDE -> {
                sendPos(mc.player.getX(), mc.player.getY() + 1.1001, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 1.0605, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 1.0802, mc.player.getZ());
                sendPos(mc.player.getX(), mc.player.getY() + 1.1127, mc.player.getZ());
            }
        }
    }

    private void sendSmartLag() {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (double x = mc.player.getX() - smartX.getValue(); x < mc.player.getX() + smartX.getValue(); x++) {
            for (double z = mc.player.getZ() - smartX.getValue(); z < mc.player.getZ() + smartX.getValue(); z++) {
                for (double y = mc.player.getY() - smartDown.getValue(); y < mc.player.getY() + smartUp.getValue(); y++) {
                    BlockPos candidate = blockPos(x, y, z);
                    double distance = mc.player.distanceToSqr(candidate.getCenter());
                    double distanceFromFloor = mc.player.distanceToSqr(candidate.getCenter().add(0.0, -0.5, 0.0));
                    if (canMove(candidate) && distanceFromFloor >= smartDistance.getValue() * smartDistance.getValue()
                            && distance < bestDistance) {
                        best = candidate;
                        bestDistance = distance;
                    }
                }
            }
        }
        if (best != null) sendPos(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
    }

    private boolean fakeMove() {
        List<BlockPos> nearby = new ArrayList<>();
        for (double x : new double[]{1.0, 0.0, -1.0}) {
            for (double z : new double[]{1.0, 0.0, -1.0}) nearby.add(blockPos(mc.player.getX() + x, mc.player.getY(), mc.player.getZ() + z));
        }
        for (BlockPos pos : nearby) {
            if (intersectsPlayer(pos) && !mc.level.getBlockState(pos).canBeReplaced()
                    && (!headFill.getValue() || !mc.level.getBlockState(pos.above()).canBeReplaced())) {
                gotoPos(pos);
                return true;
            }
        }
        BlockPos target = nearest(nearby, pos -> !pos.equals(mc.player.blockPosition()) && intersectsPlayer(pos) && canMove(pos));
        if (target != null) {
            gotoPos(target);
            return true;
        }
        target = nearest(nearby, pos -> !pos.equals(mc.player.blockPosition()) && intersectsPlayer(pos));
        if (target != null) {
            gotoPos(target);
            return true;
        }
        if (!center.getValue()) return false;
        List<BlockPos> cardinal = List.of(mc.player.blockPosition().east(), mc.player.blockPosition().west(),
                mc.player.blockPosition().north(), mc.player.blockPosition().south());
        target = nearest(cardinal, this::canMove);
        if (target != null) {
            gotoPos(target);
            return true;
        }
        if (!wait.getValue() && disable.getValue()) disable();
        return false;
    }

    private BlockPos nearest(List<BlockPos> positions, java.util.function.Predicate<BlockPos> predicate) {
        BlockPos target = null;
        double distance = Double.MAX_VALUE;
        for (BlockPos pos : positions) {
            if (!predicate.test(pos)) continue;
            double current = mc.player.position().distanceTo(pos.getCenter().add(0.0, -0.5, 0.0));
            if (current < distance) {
                target = pos;
                distance = current;
            }
        }
        return target;
    }

    private void gotoPos(BlockPos target) {
        double targetX = target.getX() + 0.5;
        double targetZ = target.getZ() + 0.5;
        double x = mc.player.getX();
        double z = mc.player.getZ();
        double y = mc.player.getY() + yOffset.getValue();
        x = moveTowards(x, targetX, preCorrect.getValue(), false, y, z, true);
        z = moveTowards(z, targetZ, preCorrect.getValue(), false, y, x, false);
        x = moveTowards(x, targetX, moveDis.getValue(), true, y, z, true);
        z = moveTowards(z, targetZ, moveDis.getValue(), true, y, x, false);
        x = moveTowards(x, targetX, moveDis2.getValue(), true, y, z, true);
        z = moveTowards(z, targetZ, moveDis2.getValue(), true, y, x, false);
        x = moveTowards(x, targetX, moveCorrect2.getValue(), false, y, z, true);
        z = moveTowards(z, targetZ, moveCorrect2.getValue(), false, y, x, false);
    }

    private double moveTowards(double value, double target, double step, boolean repeat, double y, double other, boolean xAxis) {
        if (step <= 0.0) return value;
        while (Math.abs(value - target) >= step) {
            value += value > target ? -step : step;
            if (xAxis) sendPos(value, y, other); else sendPos(other, y, value);
            if (!repeat) break;
        }
        return value;
    }

    private boolean canPlace(BlockPos pos) {
        if (noSelfPos.getValue() && pos.equals(mc.player.blockPosition())) return false;
        if (InteractionUtil.getPlaceSide(pos, 6.0) == null || !mc.level.getBlockState(pos).canBeReplaced()) return false;
        if (detectMine.getValue() && isMining(pos)) return false;
        return !hasBlockingEntity(pos);
    }

    private boolean hasBlockingEntity(BlockPos pos) {
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), Entity::isAlive)) {
            if (entity == mc.player || entity instanceof ItemEntity || entity instanceof ExperienceOrb
                    || entity instanceof ThrownExperienceBottle || entity instanceof AbstractArrow) continue;
            if (entity instanceof EndCrystal && breakCrystal.getValue()) continue;
            return true;
        }
        return false;
    }

    private void attackCrystals(BlockPos pos) {
        if (!breakCrystal.getValue()) return;
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(pos), Entity::isAlive)) {
            if (mc.player.distanceToSqr(crystal) <= 36.0) {
                mc.gameMode.attack(mc.player, crystal);

                swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    private boolean isBurrowBlock(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        return item.getBlock() == Blocks.OBSIDIAN || (enderChest.getValue() && item.getBlock() == Blocks.ENDER_CHEST);
    }

    private boolean hasUsableBlock() {
        if (isBurrowBlock(mc.player.getInventory().getItem(mc.player.getInventory().getSelectedSlot()))) return true;
        return switch (resolveSwitchMode()) {
            case INVENTORY -> containsBlock(36);
            case NORMAL, SILENT -> containsBlock(9);
            case NONE -> false;
        };
    }

    private boolean containsBlock(int slots) {
        for (int slot = 0; slot < slots; slot++) {
            if (isBurrowBlock(mc.player.getInventory().getItem(slot))) return true;
        }
        return false;
    }

    private boolean usesSmartLag() {
        return lagMode.getValue() == LagBackMode.SMART || aboveLagMode.getValue() == LagBackMode.SMART;
    }

    private boolean canMove(BlockPos pos) {
        return mc.level.getBlockState(pos).isAir() && mc.level.getBlockState(pos.above()).isAir();
    }

    private boolean isTrapped(BlockPos pos) {
        return (hasCollision(pos) || mc.level.getBlockState(pos).is(Blocks.COBWEB)) && intersectsPlayer(pos.below(2));
    }

    private boolean isInWeb() {
        AABB box = mc.player.getBoundingBox();
        BlockPos min = blockPos(box.minX, box.minY, box.minZ);
        BlockPos max = blockPos(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) if (mc.level.getBlockState(pos).is(Blocks.COBWEB)) return true;
        return false;
    }

    private boolean isInsideBlock() {
        return mc.level.getBlockCollisions(mc.player, mc.player.getBoundingBox()).iterator().hasNext();
    }

    private boolean isMining(BlockPos pos) {
        return mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit
                && hit.getBlockPos().equals(pos);
    }

    private boolean isCrawling() {
        return mc.player.getPose() == net.minecraft.world.entity.Pose.SWIMMING && !mc.player.isInWater();
    }

    private boolean hasCollision(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return !state.getCollisionShape(mc.level, pos).isEmpty();
    }

    private boolean intersectsPlayer(BlockPos pos) {
        return mc.player.getBoundingBox().intersects(new AABB(pos));
    }

    private void sendPos(double x, double y, double z) {
        mc.player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, false, mc.player.horizontalCollision));
    }

    private void revertSwitch() {
        if (switched && Booger.switchManager != null) Booger.switchManager.revert();
        switched = false;
    }

    private RotateMode resolveRotateMode() {
        if (rotateMode.getValue() != RotateMode.DEFAULT) return rotateMode.getValue();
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
        if (switchMode.getValue() != SwitchMode.DEFAULT) return switchMode.getValue().toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    private void swing(InteractionHand hand) {
        if (mc.player == null) return;
        switch (swingMode.getValue()) {
            case NONE -> {}
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> {
                if (mc.player.connection != null) {
                    mc.player.connection.send(new ServerboundSwingPacket(hand));
                }
            }
            case AUTO -> mc.player.swing(hand);
        }
    }

    private static BlockPos blockPos(double x, double y, double z) {
        return BlockPos.containing(x, y, z);
    }

    public enum LagBackMode { SMART, INVALID, TROLL_HACK, TO_VOID, CUI_CAN, TO_VOID_2, NORMAL, ROTATION, FLY, GLIDE }

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;

        private AntiCheatModule.RotateMode toClientMode() {
            return this == SMOOTH ? AntiCheatModule.RotateMode.SMOOTH : AntiCheatModule.RotateMode.ONTICK;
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

    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
