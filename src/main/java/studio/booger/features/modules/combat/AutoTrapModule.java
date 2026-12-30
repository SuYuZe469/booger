package studio.booger.features.modules.combat;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.AutoCrystal.CrystalPrediction;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AutoTrapModule extends Module {

    public static final int ROTATION_PRIORITY = 750;

    public static AutoTrapModule INSTANCE;

    public final Setting<Long> delay = num("Delay", 100L, 0L, 500L, 1L);
    public final Setting<TargetMode> targetMode = mode("TargetMode", TargetMode.SINGLE);
    public final Setting<HeadMode> blockForHead = mode("BlockForHead", HeadMode.OBSIDIAN);
    public final Setting<Double> placeRange = num("PlaceRange", 6.0, 1.0, 6.0, 0.1);
    public final Setting<Integer> blocksPer = num("BlocksPer", 8, 1, 8);
    public final Setting<Integer> predictTicks = num("PredictTicks", 4, 0, 50);
    public final Setting<Boolean> rotate = bool("Rotate", false);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);

    public final Setting<Boolean> yawStep = bool("YawStep", false);
    public final Setting<Boolean> whenElytra = bool("FallFlying", true);
    public final Setting<Double> steps = num("Steps", 0.05, 0.0, 1.0, 0.01);
    public final Setting<Boolean> onlyLooking = bool("OnlyLooking", true);
    public final Setting<Double> fov = num("Fov", 20.0, 0.0, 360.0, 0.1);
    public final Setting<Integer> priority = num("Priority", 10, 0, 100);
    public final Setting<Boolean> autoDisable = bool("AutoDisable", false);
    public final Setting<Double> range = num("Range", 5.3, 1.0, 8.0, 0.1);
    public final Setting<Boolean> detectMining = bool("DetectMining", true);
    public final Setting<Boolean> helper = bool("Helper", true);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);
    public final Setting<Boolean> onlyCrawling = bool("OnlyCrawling", false);
    public final Setting<Boolean> checkElytra = bool("CheckElytra", false);
    public final Setting<Boolean> extend = bool("Extend", true);
    public final Setting<Boolean> antiStep = bool("AntiStep", true);
    public final Setting<Boolean> onlyBreak = bool("OnlyBreak", false);
    public final Setting<Boolean> antiVClip = bool("AntiVClip", true);
    public final Setting<Integer> vClipHeight = num("VClipHeight", 4, 3, 10);
    public final Setting<Boolean> head = bool("Head", true);
    public final Setting<Boolean> headExtend = bool("HeadExtend", true);
    public final Setting<Boolean> chestUp = bool("ChestUp", true);
    public final Setting<Boolean> onlyBreaking = bool("OnlyBreaking", false);
    public final Setting<Boolean> chest = bool("Chest", true);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", false);
    public final Setting<Boolean> ignoreCrawling = bool("IgnoreCrawling", false);
    public final Setting<Boolean> legs = bool("Legs", true);
    public final Setting<Boolean> legAnchor = bool("LegAnchor", true);
    public final Setting<Boolean> down = bool("Down", false);
    public final Setting<Boolean> onlyHole = bool("OnlyHole", false);
    public final Setting<Boolean> skipBedrockHole = bool("SkipBedrockHole", true);
    public final Setting<Boolean> breakCrystal = bool("Break", true);
    public final Setting<Boolean> usingPause = bool("UsingPause", true);
    public final Setting<Boolean> selfGround = bool("SelfGround", false);

    private final Timer timer = new Timer();
    private final Set<BlockPos> trapPositions = new HashSet<>();
    private final Set<BlockPos> attemptedPositions = new LinkedHashSet<>();

    private Player target;
    private PendingPlacement pendingPlacement;
    private int progress;

    public AutoTrapModule() {
        super("AutoTrap", "Traps nearby enemies with configurable block layers.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? ROTATION_PRIORITY : 0;
    }

    private void configureVisibility() {
        rotateMode.setVisibility(value -> rotate.getValue());
        yawStep.setVisibility(value -> rotate.getValue());
        yawStep.setParent(rotate);
        whenElytra.setVisibility(value -> rotate.getValue() && yawStep.getValue());
        whenElytra.setParent(yawStep);
        steps.setVisibility(value -> rotate.getValue() && yawStep.getValue());
        steps.setParent(yawStep);
        onlyLooking.setVisibility(value -> rotate.getValue() && yawStep.getValue());
        onlyLooking.setParent(yawStep);
        fov.setVisibility(value -> rotate.getValue() && yawStep.getValue() && onlyLooking.getValue());
        fov.setParent(onlyLooking);
        priority.setVisibility(value -> rotate.getValue() && yawStep.getValue());
        priority.setParent(yawStep);

        checkElytra.setParent(onlyCrawling);
        onlyBreak.setParent(antiStep);
        vClipHeight.setParent(antiVClip);
        onlyBreaking.setParent(chestUp);
        onlyGround.setParent(chest);
        ignoreCrawling.setParent(chest);
        legAnchor.setParent(legs);
    }

    @Override
    public void onEnable() {
        target = null;
        pendingPlacement = null;
        progress = 0;
        trapPositions.clear();
        attemptedPositions.clear();
        timer.setMs(delay.getValue());
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Override
    public void onDisable() {
        target = null;
        pendingPlacement = null;
        progress = 0;
        trapPositions.clear();
        attemptedPositions.clear();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Override
    public String getDisplayInfo() {
        return target == null ? null : target.getDisplayName().getString();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.gameMode == null) return;

        if (pendingPlacement != null) {
            if (isPendingValid(pendingPlacement)) return;
            pendingPlacement = null;
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        }

        if (selfGround.getValue() && !mc.player.onGround()) return;
        if (usingPause.getValue() && mc.player.isUsingItem()) return;
        if (!timer.passedMs(delay.getValue())) return;

        trapPositions.clear();
        attemptedPositions.clear();
        progress = 0;
        target = null;

        if (targetMode.getValue() == TargetMode.SINGLE) {
            Player closest = closestEnemy();
            if (closest == null) {
                if (autoDisable.getValue()) disable();
                return;
            }
            target = closest;
            trapTarget(closest);
            return;
        }

        List<Player> enemies = enemies();
        if (enemies.isEmpty()) {
            if (autoDisable.getValue()) disable();
            return;
        }
        for (Player enemy : enemies) {
            if (pendingPlacement != null || progress >= blocksPer.getValue()) return;
            target = enemy;
            trapTarget(enemy);
        }
    }

    private void trapTarget(Player enemy) {
        BlockPos current = enemy.blockPosition();
        if (onlyHole.getValue() && !isHole(current)) return;
        if (skipBedrockHole.getValue() && isInBedrockHole(enemy)) return;
        if (onlyCrawling.getValue() && !isCrawling(enemy) && !isEligibleElytraTarget(enemy)) return;

        Vec3 predicted = predict(enemy);
        trap(enemy, BlockPos.containing(predicted.x, predicted.y, predicted.z));
    }

    private void trap(Player enemy, BlockPos position) {
        if (position == null || pendingPlacement != null || progress >= blocksPer.getValue()) return;
        if (!trapPositions.add(position.immutable())) return;

        boolean crawling = isCrawling(enemy);
        int headOffset = crawling ? 1 : 2;
        int chestOffset = crawling ? 0 : 1;

        if (legs.getValue()) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos leg = position.relative(direction);
                if (haltAfter(tryPlace(leg, legAnchor.getValue() ? BlockChoice.ANCHOR : BlockChoice.OBSIDIAN))) return;
                if (needsHelper(leg) && haltAfter(tryPlaceObsidian(helperFor(leg, null)))) return;
            }
        }

        if (headExtend.getValue()) {
            for (int x : new int[]{1, 0, -1}) {
                for (int z : new int[]{1, 0, -1}) {
                    BlockPos offset = position.offset(z, 0, x);
                    if (!occupies(enemy, offset)) continue;
                    if (haltAfter(tryPlace(offset.above(headOffset), headBlockChoice()))) return;
                }
            }
        }

        if (head.getValue()) {
            BlockPos headPos = position.above(headOffset);
            if (canReplace(headPos) && InteractionUtil.getPlaceSide(headPos, placeRange.getValue()) == null) {
                BlockPos support = helperFor(headPos, null);
                if (support != null && haltAfter(tryPlaceObsidian(support))) return;
                if (support == null && haltAfter(placeHeadHelper(position, chestOffset))) return;
            }
            if (haltAfter(tryPlace(headPos, headBlockChoice()))) return;
        }

        if (antiStep.getValue() && (!onlyBreak.getValue() || isMining(position.above(headOffset)))) {
            BlockPos antiStepPos = position.above(3);
            if (needsHelper(antiStepPos)
                    && haltAfter(tryPlaceObsidian(helperFor(antiStepPos, Direction.DOWN)))) return;
            if (haltAfter(tryPlaceObsidian(antiStepPos))) return;
        }

        if (antiVClip.getValue()) {
            for (int height = headOffset + 1; height <= vClipHeight.getValue(); height++) {
                BlockPos vclip = position.above(height);
                if (!canReplace(vclip)) break;
                if (needsHelper(vclip)
                        && haltAfter(tryPlaceObsidian(helperFor(vclip, Direction.DOWN)))) return;
                if (haltAfter(tryPlaceObsidian(vclip))) return;
            }
        }

        if (down.getValue()) {
            BlockPos below = position.below();
            if (haltAfter(tryPlaceObsidian(below))) return;
            if (needsHelper(below) && haltAfter(tryPlaceObsidian(helperFor(below, null)))) return;
        }

        if (chestUp.getValue()) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (onlyBreaking.getValue() && !isMining(position.above(headOffset))) continue;
                BlockPos chestTop = position.relative(direction).above(headOffset);
                if (haltAfter(tryPlaceObsidian(chestTop))) return;
                if (needsHelper(chestTop) && haltAfter(tryPlaceObsidian(helperFor(chestTop, null)))) return;
                if (needsHelper(chestTop.below()) && haltAfter(tryPlaceObsidian(helperFor(chestTop.below(), null)))) return;
            }
        }

        if (chest.getValue() && (!onlyGround.getValue() || enemy.onGround())
                && (!ignoreCrawling.getValue() || !crawling)) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos chestPos = position.relative(direction).above(chestOffset);
                if (haltAfter(tryPlaceObsidian(chestPos))) return;
                if (needsHelper(chestPos) && haltAfter(tryPlaceObsidian(helperFor(chestPos, null)))) return;
                if (needsHelper(chestPos.below()) && haltAfter(tryPlaceObsidian(helperFor(chestPos.below(), null)))) return;
            }
        }

        if (extend.getValue()) {
            for (int x : new int[]{1, 0, -1}) {
                for (int z : new int[]{1, 0, -1}) {
                    BlockPos offset = position.offset(x, 0, z);
                    if (occupies(enemy, offset)) trap(enemy, offset);
                    if (pendingPlacement != null || progress >= blocksPer.getValue()) return;
                }
            }
        }
    }

    private PlacementResult placeHeadHelper(BlockPos position, int chestOffset) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = position.relative(direction).above(chestOffset);
            if (canPlace(side)) return tryPlaceObsidian(side);
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos sideBelow = position.relative(direction).above(chestOffset).below();
            if (canPlace(sideBelow)) return tryPlaceObsidian(sideBelow);
        }
        return PlacementResult.SKIPPED;
    }

    private PlacementResult tryPlaceObsidian(BlockPos position) {
        return tryPlace(position, BlockChoice.OBSIDIAN);
    }

    private PlacementResult tryPlace(BlockPos position, BlockChoice requestedChoice) {
        if (position == null || pendingPlacement != null || progress >= blocksPer.getValue()) {
            return PlacementResult.SKIPPED;
        }
        BlockPos immutable = position.immutable();
        if (attemptedPositions.contains(immutable) || (detectMining.getValue() && isMining(immutable)) || !canPlace(immutable)) {
            return PlacementResult.SKIPPED;
        }

        BlockChoice choice = resolveChoice(requestedChoice);
        if (choice == null) return PlacementResult.SKIPPED;

        Direction support = InteractionUtil.getPlaceSide(immutable, placeRange.getValue());
        if (support == null) return PlacementResult.SKIPPED;
        Vec3 hit = InteractionUtil.getPlaceHitVec(immutable, support);
        attemptedPositions.add(immutable);

        if (advanceYawStep(hit)) return PlacementResult.PENDING;

        RotationRequest request = rotationRequest();
        PendingPlacement placement = new PendingPlacement(immutable, support, choice);
        if (request == RotationRequest.NONE) {
            return placeNow(placement) ? PlacementResult.PLACED : PlacementResult.SKIPPED;
        }
        if (request == RotationRequest.C06) {
            final boolean[] placed = {false};
            Booger.rotationManager.rotateC06(Angles.pos(hit), effectivePriority(),
                    () -> placed[0] = placeNow(placement));
            return placed[0] ? PlacementResult.PLACED : PlacementResult.SKIPPED;
        }

        pendingPlacement = placement;
        Booger.rotationManager.sync(Angles.pos(hit), effectivePriority(), () -> {
            try {
                placeNow(placement);
            } finally {
                if (pendingPlacement == placement) pendingPlacement = null;
            }
        }, request.toClientMode(), this, () -> isPendingValid(placement));
        return PlacementResult.PENDING;
    }

    private boolean placeNow(PendingPlacement placement) {
        if (!isEnabled() || nullCheck() || !canPlace(placement.position())) return false;
        if (breakCrystal.getValue()) breakCrystals(placement.position());

        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (Booger.switchManager == null) return false;
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                stack -> matchesChoice(stack, placement.choice()), mode, this);
        if (!lease.isUsable()) return false;

        try {
            if (!matchesChoice(mc.player.getMainHandItem(), placement.choice())) return false;
            boolean placed = InteractionUtil.place(placement.position(), false, InteractionHand.MAIN_HAND,
                    true, placement.support());
            if (placed) {
                swing(InteractionHand.MAIN_HAND);
                progress++;
                timer.reset();
            }
            return placed;
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private boolean isPendingValid(PendingPlacement placement) {
        return isEnabled() && placement != null && pendingPlacement == placement
                && canPlace(placement.position())
                && resolveChoice(placement.choice()) != null
                && InteractionUtil.getPlaceSide(placement.position(), placeRange.getValue()) != null;
    }

    private boolean advanceYawStep(Vec3 hit) {
        if (!shouldYawStep() || !onlyLooking.getValue() || Booger.rotationManager == null) return false;
        Angles targetAngles = Angles.pos(hit);
        if (Booger.rotationManager.inFov(targetAngles, fov.getValue().floatValue())) return false;

        float fraction = steps.getValue().floatValue();
        float yaw = Booger.rotationManager.getServerYaw();
        float pitch = Booger.rotationManager.getServerPitch();
        Angles next = new Angles(
                yaw + Mth.wrapDegrees(targetAngles.yRot() - yaw) * fraction,
                pitch + (targetAngles.xRot() - pitch) * fraction
        );
        Booger.rotationManager.sync(next, effectivePriority(), () -> {
        }, AntiCheatModule.RotateMode.SMOOTH, this, this::isEnabled);
        return true;
    }

    private boolean haltAfter(PlacementResult result) {
        return result == PlacementResult.PENDING || pendingPlacement != null || progress >= blocksPer.getValue();
    }

    private BlockPos helperFor(BlockPos position, Direction ignoredDirection) {
        if (!helper.getValue() || position == null) return null;
        for (Direction direction : Direction.values()) {
            if (direction == ignoredDirection) continue;
            BlockPos candidate = position.relative(direction);
            if (detectMining.getValue() && isMining(candidate)) continue;
            if (canPlace(candidate)) return candidate;
        }
        return null;
    }

    private boolean needsHelper(BlockPos position) {
        return position != null && canReplace(position)
                && InteractionUtil.getPlaceSide(position, placeRange.getValue()) == null;
    }

    private boolean canPlace(BlockPos position) {
        return position != null && canReplace(position)
                && !hasBlockingEntity(position)
                && InteractionUtil.getPlaceSide(position, placeRange.getValue()) != null;
    }

    private boolean canReplace(BlockPos position) {
        if (position == null || !mc.level.getBlockState(position).canBeReplaced()) return false;
        return mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(position))
                <= placeRange.getValue() * placeRange.getValue();
    }

    private boolean hasBlockingEntity(BlockPos position) {
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(position), Entity::isAlive)) {
            if (entity instanceof ItemEntity || entity instanceof ExperienceOrb
                    || entity instanceof ThrownExperienceBottle || entity instanceof AbstractArrow) continue;
            if (entity instanceof EndCrystal && breakCrystal.getValue()) continue;
            return true;
        }
        return false;
    }

    private void breakCrystals(BlockPos position) {
        if (usingPause.getValue() && mc.player.isUsingItem()) return;
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(position), Entity::isAlive)) {
            if (mc.player.distanceToSqr(crystal) > 36.0) continue;
            mc.gameMode.attack(mc.player, crystal);
            swing(InteractionHand.MAIN_HAND);
        }
    }

    private BlockChoice headBlockChoice() {
        return switch (blockForHead.getValue()) {
            case OBSIDIAN -> BlockChoice.OBSIDIAN;
            case ANCHOR -> BlockChoice.ANCHOR;
            case WEB -> BlockChoice.WEB;
            case CONCRETE -> BlockChoice.CONCRETE;
        };
    }

    private BlockChoice resolveChoice(BlockChoice requested) {
        if (requested != BlockChoice.OBSIDIAN && hasChoice(requested)) return requested;
        return hasChoice(BlockChoice.OBSIDIAN) ? BlockChoice.OBSIDIAN : null;
    }

    private boolean hasChoice(BlockChoice choice) {
        if (matchesChoice(mc.player.getMainHandItem(), choice)) return true;
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (mode == AntiCheatModule.SwitchMode.NONE) return false;
        int limit = mode == AntiCheatModule.SwitchMode.INVENTORY ? 36 : 9;
        for (int slot = 0; slot < limit; slot++) {
            if (matchesChoice(mc.player.getInventory().getItem(slot), choice)) return true;
        }
        return false;
    }

    private boolean matchesChoice(ItemStack stack, BlockChoice choice) {
        if (stack == null || stack.isEmpty()) return false;
        return switch (choice) {
            case OBSIDIAN -> stack.is(Items.OBSIDIAN);
            case ANCHOR -> stack.is(Items.RESPAWN_ANCHOR);
            case WEB -> stack.is(Items.COBWEB);
            case CONCRETE -> stack.getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof ConcretePowderBlock;
        };
    }

    private Player closestEnemy() {
        Player closest = null;
        double closestDistance = Double.MAX_VALUE;
        for (Player player : enemies()) {
            double distance = mc.player.distanceToSqr(player);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = player;
            }
        }
        return closest;
    }

    private List<Player> enemies() {
        double radius = range.getValue();
        double radiusSqr = radius * radius;
        List<Player> result = new ArrayList<>();
        for (Player player : mc.level.getEntitiesOfClass(Player.class,
                mc.player.getBoundingBox().inflate(radius), Entity::isAlive)) {
            if (player == mc.player || player.isSpectator() || player.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;
            if (mc.player.distanceToSqr(player) <= radiusSqr) result.add(player);
        }
        return result;
    }

    private Vec3 predict(Player player) {
        int ticks = predictTicks.getValue();
        if (ticks <= 0) return player.position();
        AABB box = CrystalPrediction.predict(mc.level, player, ticks,
                new CrystalPrediction.Settings(false, 1.0, 1.0, 1.0));
        return new Vec3((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
    }

    private boolean isEligibleElytraTarget(Player player) {
        return checkElytra.getValue()
                && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)
                && (mc.player.getY() >= player.getY() + 1.0 || player.isFallFlying());
    }

    private boolean occupies(Player player, BlockPos position) {
        return position != null && !mc.player.getBoundingBox().intersects(new AABB(position))
                && player.getBoundingBox().intersects(new AABB(position));
    }

    private boolean isCrawling(Player player) {
        return player.getPose() == Pose.SWIMMING && !player.isInWater();
    }

    private boolean isMining(BlockPos position) {
        return position != null && (position.equals(SpeedMineModule.getBreakPos())
                || position.equals(SpeedMineModule.secondPos));
    }

    private boolean isHole(BlockPos position) {
        int hardSides = 0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (isHardHoleBlock(position.relative(direction))) hardSides++;
        }
        return hardSides > 3 && !mc.level.getBlockState(position.below()).getCollisionShape(mc.level, position.below()).isEmpty();
    }

    private boolean isInBedrockHole(Player player) {
        BlockPos position = player.blockPosition();
        if (!mc.level.getBlockState(position.below()).is(Blocks.BEDROCK)) return false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!mc.level.getBlockState(position.relative(direction)).is(Blocks.BEDROCK)) return false;
        }
        return true;
    }

    private boolean isHardHoleBlock(BlockPos position) {
        Block block = mc.level.getBlockState(position).getBlock();
        return block == Blocks.BEDROCK || block == Blocks.OBSIDIAN || block == Blocks.ENDER_CHEST
                || block == Blocks.NETHERITE_BLOCK || block == Blocks.CRYING_OBSIDIAN
                || block == Blocks.RESPAWN_ANCHOR || block == Blocks.ANCIENT_DEBRIS
                || block == Blocks.ANVIL;
    }

    private boolean shouldYawStep() {
        return rotate.getValue() && yawStep.getValue()
                && (whenElytra.getValue() || !mc.player.isFallFlying());
    }

    private int effectivePriority() {
        return ROTATION_PRIORITY + priority.getValue();
    }

    private RotationRequest rotationRequest() {
        if (!rotate.getValue() || Booger.rotationManager == null) return RotationRequest.NONE;
        if (shouldYawStep()) return RotationRequest.SMOOTH;
        return switch (resolveRotateMode()) {
            case C06 -> RotationRequest.C06;
            case SMOOTH -> RotationRequest.SMOOTH;
            case ONTICK -> RotationRequest.ONTICK;
            case DEFAULT, NONE -> RotationRequest.NONE;
        };
    }

    private RotateMode resolveRotateMode() {
        RotateMode configured = rotateMode.getValue();
        if (configured != RotateMode.DEFAULT) return configured;
        AntiCheatModule settings = AntiCheatModule.getInstance();
        if (settings == null) return RotateMode.NONE;
        return switch (settings.rotateMode.getValue()) {
            case NONE -> RotateMode.NONE;
            case SMOOTH -> RotateMode.SMOOTH;
            case ONTICK -> RotateMode.ONTICK;
            case C06 -> RotateMode.C06;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode configured = switchMode.getValue();
        if (configured != SwitchMode.DEFAULT) return configured.toClientMode();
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

    public enum TargetMode { SINGLE, MULTI }

    public enum HeadMode { OBSIDIAN, ANCHOR, WEB, CONCRETE }

    public enum RotateMode { DEFAULT, NONE, SMOOTH, ONTICK, C06 }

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

    private enum RotationRequest {
        NONE,
        SMOOTH,
        ONTICK,
        C06;

        private AntiCheatModule.RotateMode toClientMode() {
            return switch (this) {
                case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
                case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
                case C06 -> AntiCheatModule.RotateMode.C06;
                case NONE -> AntiCheatModule.RotateMode.NONE;
            };
        }
    }

    private enum BlockChoice { OBSIDIAN, ANCHOR, WEB, CONCRETE }

    private enum PlacementResult { SKIPPED, PLACED, PENDING }

    private record PendingPlacement(BlockPos position, Direction support, BlockChoice choice) {
    }
}
