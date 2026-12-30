package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.player.AutoPotModule;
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
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class HoleKickModule extends Module {

    public static final int ROTATION_PRIORITY = 800;
    public static HoleKickModule INSTANCE;

    public enum MoveFixMode { OFF, SPRINT_PACKET }

    public enum MineTarget { PISTON, REDSTONE }

    public enum SwingMode { AUTO, MAIN, OFF, PACKET, NONE }

    public enum ExplodeMode { NORMAL, PACKET }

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
        public AntiCheatModule.SwitchMode toClientMode() {
            return switch (this) {
                case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
                case SILENT -> AntiCheatModule.SwitchMode.SILENT;
                case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
                case DEFAULT, NONE -> AntiCheatModule.SwitchMode.NONE;
            };
        }
    }

    public enum Page { GENERAL, BREAK, SPECIAL, MINING, RENDER }
    public final Setting<Page> page = mode("Page", Page.BREAK);

    public final Setting<Double> targetRange = num("TargetRange", 6.0, 2.0, 6.0, 0.1);
    public final Setting<Double> placeRange = num("PlaceRange", 6.0, 2.0, 6.0, 0.1);
    public final Setting<Double> delay = num("Delay", 0.0, 0.0, 500.0, 1.0);
    public final Setting<Double> redstoneDelay = num("RedstoneDelay", 150.0, 50.0, 1000.0, 10.0);

    public final Setting<Boolean> rotate = bool("Rotate", true);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);

    public final Setting<Boolean> pauseOnMove = bool("PauseOnMove", false);
    public final Setting<Boolean> pauseOnUse = bool("PauseOnUse", true);
    public final Setting<Boolean> eatPause = bool("EatPause", true);
    public final Setting<Boolean> containerPause = bool("ContainerPause", true);
    public final Setting<MoveFixMode> moveFix = mode("MoveFix", MoveFixMode.OFF);

    public final Setting<Boolean> breakCrystal = bool("BreakCrystal", true);
    public final Setting<ExplodeMode> explodeMode = mode("ExplodeMode", ExplodeMode.PACKET);

    public final Setting<Boolean> sidePush = bool("SidePush", true);
    public final Setting<Long> sidePushDelay = num("SidePushDelay", 200L, 0L, 1000L, 10L);
    public final Setting<Double> sidePushMin = num("MinExposure", 10.0, 0.0, 100.0, 5.0);
    public final Setting<Double> sidePushMax = num("MaxExposure", 70.0, 0.0, 100.0, 5.0);

    public final Setting<Boolean> bedrockPush = bool("BedrockPush", true);
    public final Setting<Long> bedrockDelay = num("BedrockDelay", 200L, 0L, 1000L, 10L);

    public final Setting<Boolean> autoMine = bool("AutoMine", true);
    public final Setting<MineTarget> mineTarget = mode("MineTarget", MineTarget.PISTON);
    public final Setting<Double> mineDelay = num("MineDelay", 200.0, 0.0, 500.0, 10.0);
    public final Setting<Boolean> savePiston = bool("SavePiston", false);
    public final Setting<Integer> tryCount = num("TryCount", 3, 1, 20);
    public final Setting<Double> updateDelay = num("UpdateDelay", 2000.0, 500.0, 10000.0, 100.0);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> pistonColor = color("PistonColor", new Color(98, 207, 216, 21));
    public final Setting<Color> pistonOutline = color("PistonOutline", new Color(105, 216, 216, 255));
    public final Setting<Color> redstoneColor = color("RedstoneColor", new Color(98, 207, 216, 21));
    public final Setting<Color> redstoneOutline = color("RedstoneOutline", new Color(105, 216, 216, 255));

    private final Timer timer = new Timer();
    private final Timer pushActionTimer = new Timer();
    private final Timer bedrockTimer = new Timer();
    private final Timer sidePushTimer = new Timer();

    private Player currentTarget;
    private boolean isPushing;
    private BlockPos renderPistonPos;
    private BlockPos renderRedstonePos;

    private final Map<UUID, ActivePlan> targetPlans = new HashMap<>();
    private final Map<UUID, Integer> playerTryCountMap = new HashMap<>();
    private final Map<UUID, Long> playerCooldownMap = new HashMap<>();
    private final Map<BlockPos, Long> poweredPistons = new HashMap<>();
    private boolean wasSprinting = false;

    private UUID pushWaitId;
    private int pushWaitRemain;
    private static final int PUSH_WAIT_TICKS = 3;
    private static final double[] EXPOSURE_SAMPLES = {0.1, 0.3, 0.5, 0.7, 0.9};

    private static final class ActivePlan {
        final Direction pushDir;
        final BlockPos burrowOrigin;
        long lastActiveTime;

        ActivePlan(Direction pushDir, BlockPos burrowOrigin) {
            this.pushDir = pushDir;
            this.burrowOrigin = burrowOrigin;
            this.lastActiveTime = System.currentTimeMillis();
        }
    }

    private static class ValidGapRoute {
        final Direction pushDir;
        final Direction placeDir;
        final BlockPos basePos;
        final BlockPos exitPos;

        ValidGapRoute(Direction pushDir, Direction placeDir, BlockPos basePos, BlockPos exitPos) {
            this.pushDir = pushDir;
            this.placeDir = placeDir;
            this.basePos = basePos;
            this.exitPos = exitPos;
        }
    }

    public static class PushCandidate {
        public final Direction pushDir;
        public final Direction placeDir;
        public final BlockPos basePos;
        public final BlockPos exitPos;
        public final boolean isKickout;
        public double score;

        public PushCandidate(Direction pushDir, Direction placeDir, BlockPos basePos, BlockPos exitPos, boolean isKickout) {
            this.pushDir = pushDir;
            this.placeDir = placeDir;
            this.basePos = basePos;
            this.exitPos = exitPos;
            this.isKickout = isKickout;
        }
    }

    public HoleKickModule() {
        super("BlockOuter", "Violently kicks enemies out of holes using pistons.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    private void configureVisibility() {
        targetRange.setVisibility(v -> page.getValue() == Page.GENERAL);
        placeRange.setVisibility(v -> page.getValue() == Page.GENERAL);
        delay.setVisibility(v -> page.getValue() == Page.GENERAL);
        redstoneDelay.setVisibility(v -> page.getValue() == Page.GENERAL);
        rotate.setVisibility(v -> page.getValue() == Page.GENERAL);
        rotateMode.setVisibility(v -> page.getValue() == Page.GENERAL && rotate.getValue());
        switchMode.setVisibility(v -> page.getValue() == Page.GENERAL);
        swingMode.setVisibility(v -> page.getValue() == Page.GENERAL);
        pauseOnMove.setVisibility(v -> page.getValue() == Page.GENERAL);
        pauseOnUse.setVisibility(v -> page.getValue() == Page.GENERAL);
        eatPause.setVisibility(v -> page.getValue() == Page.GENERAL);
        containerPause.setVisibility(v -> page.getValue() == Page.GENERAL);
        moveFix.setVisibility(v -> page.getValue() == Page.GENERAL);

        breakCrystal.setVisibility(v -> page.getValue() == Page.BREAK);
        explodeMode.setVisibility(v -> page.getValue() == Page.BREAK && breakCrystal.getValue());

        sidePush.setVisibility(v -> page.getValue() == Page.SPECIAL);
        sidePushDelay.setVisibility(v -> page.getValue() == Page.SPECIAL && sidePush.getValue());
        sidePushMin.setVisibility(v -> page.getValue() == Page.SPECIAL && sidePush.getValue());
        sidePushMax.setVisibility(v -> page.getValue() == Page.SPECIAL && sidePush.getValue());
        bedrockPush.setVisibility(v -> page.getValue() == Page.SPECIAL);
        bedrockDelay.setVisibility(v -> page.getValue() == Page.SPECIAL && bedrockPush.getValue());

        autoMine.setVisibility(v -> page.getValue() == Page.MINING);
        mineTarget.setVisibility(v -> page.getValue() == Page.MINING && autoMine.getValue());
        mineDelay.setVisibility(v -> page.getValue() == Page.MINING && autoMine.getValue());
        savePiston.setVisibility(v -> page.getValue() == Page.MINING);
        tryCount.setVisibility(v -> page.getValue() == Page.MINING && savePiston.getValue());
        updateDelay.setVisibility(v -> page.getValue() == Page.MINING && savePiston.getValue());

        render.setVisibility(v -> page.getValue() == Page.RENDER);
        pistonColor.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        pistonOutline.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        redstoneColor.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        redstoneOutline.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
    }

    public boolean isActive() {
        return isEnabled() && isPushing && currentTarget != null;
    }

    public boolean isHoleKickTarget(BlockPos pos) {
        if (!isEnabled() || !isPushing || pos == null) return false;
        BlockPos currentTargetBlock = (mineTarget.getValue() == MineTarget.PISTON) ? renderPistonPos : renderRedstonePos;
        return pos.equals(currentTargetBlock);
    }

    @Override
    public void onEnable() {
        currentTarget = null;
        isPushing = false;
        renderPistonPos = null;
        renderRedstonePos = null;
        targetPlans.clear();
        playerTryCountMap.clear();
        playerCooldownMap.clear();
        poweredPistons.clear();
        pushActionTimer.reset();
        bedrockTimer.reset();
        sidePushTimer.reset();
    }

    @Override
    public void onDisable() {
        onEnable();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        if (!timer.passedMs(delay.getValue().longValue())) return;

        if (pauseOnMove.getValue() && isMoving()) return;
        if (pauseOnUse.getValue() && mc.player.isUsingItem()) return;
        if (containerPause.getValue() && mc.screen instanceof AbstractContainerScreen<?>) {
            isPushing = false;
            return;
        }
        if (shouldEatPause()) {
            isPushing = false;
            return;
        }

        AutoPotModule autoPot = Booger.moduleManager == null ? null : Booger.moduleManager.getModuleByClass(AutoPotModule.class);
        if (autoPot != null && autoPot.isEnabled() && autoPot.isActivelyThrowing()) return;

        if (!hasItem(Items.PISTON) && !hasItem(Items.STICKY_PISTON)) {
            isPushing = false;
            renderPistonPos = null;
            return;
        }
        if (!hasItem(Items.REDSTONE_BLOCK)) {
            isPushing = false;
            renderRedstonePos = null;
            return;
        }

        timer.reset();
        currentTarget = null;
        isPushing = false;

        List<Player> enemies = getEnemies();
        if (enemies.isEmpty()) {
            renderPistonPos = null;
            renderRedstonePos = null;
            targetPlans.clear();
            return;
        }

        if (savePiston.getValue()) cleanupRecords(enemies);

        long now = System.currentTimeMillis();
        targetPlans.entrySet().removeIf(e -> now - e.getValue().lastActiveTime > 2500L);
        poweredPistons.entrySet().removeIf(e -> now - e.getValue() > redstoneDelay.getValue().longValue() * 2);

        for (Player target : enemies) {
            UUID id = target.getUUID();
            ActivePlan existingPlan = targetPlans.get(id);

            List<BlockPos> burrowBlocks = getBurrowBlocks(target);
            if (burrowBlocks.isEmpty()) {
                pushWaitId = null;
                targetPlans.remove(id);
                continue;
            }

            int lowerBodyY = Mth.floor(target.getBoundingBox().minY);
            boolean isUpperBuried = false;
            boolean hasBedrock = false;

            for (BlockPos b : burrowBlocks) {
                if (b.getY() > lowerBodyY) isUpperBuried = true;
                if (mc.level.getBlockState(b).is(Blocks.BEDROCK)) hasBedrock = true;
            }

            boolean planIntersects = existingPlan != null && new AABB(existingPlan.burrowOrigin).inflate(1.6).intersects(target.getBoundingBox());

            if (isEscaped(target.blockPosition()) && !planIntersects
                    && !(sidePush.getValue() && isSidePushTarget(target))
                    && !hasBedrock) {
                targetPlans.remove(id);
                if (savePiston.getValue()) clearRecord(target);
                continue;
            }

            if (id.equals(pushWaitId)) {
                if (pushWaitRemain > 0) {
                    pushWaitRemain--;
                    currentTarget = target;
                    isPushing = true;
                    return;
                }
                pushWaitId = null;
            }

            if (isOnCooldown(target)) continue;

            if (bedrockPush.getValue() && hasBedrock) {
                List<BlockPos> bedrockBodyCells = getBodyCells(target);
                boolean fullyInBedrock = true;
                for (BlockPos c : bedrockBodyCells) {
                    if (!mc.level.getBlockState(c).blocksMotion()) {
                        fullyInBedrock = false;
                        break;
                    }
                }
                if (fullyInBedrock) {
                    targetPlans.remove(id);
                    if (savePiston.getValue()) clearRecord(target);
                    continue;
                }

                if (bedrockTimer.passedMs(bedrockDelay.getValue()) && tryBedrockPush(target, burrowBlocks)) {
                    bedrockTimer.reset();
                    currentTarget = target;
                    isPushing = true;
                    return;
                }
            }

            if (isUpperBuried) {
                if (sidePush.getValue() && isSidePushTarget(target)) {
                    if (sidePushTimer.passedMs(sidePushDelay.getValue()) && trySidePush(target)) {
                        sidePushTimer.reset();
                        currentTarget = target;
                        isPushing = true;
                        return;
                    }
                }

                continue;
            }

            List<PushCandidate> candidates = findViableCandidates(target, burrowBlocks);
            if (candidates.isEmpty()) continue;

            if (doPushSmart(target, candidates)) {
                currentTarget = target;
                isPushing = true;
                return;
            }
        }

        if (!isPushing) {
            renderPistonPos = null;
            renderRedstonePos = null;
        }
    }

    private List<PushCandidate> findViableCandidates(Player target, List<BlockPos> burrowBlocks) {
        List<PushCandidate> candidates = new ArrayList<>();
        Set<BlockPos> burrowSet = new HashSet<>(burrowBlocks);

        List<ValidGapRoute> validGapRoutes = new ArrayList<>();

        for (Direction pushDir : Direction.Plane.HORIZONTAL) {
            Direction placeDir = pushDir.getOpposite();

            for (BlockPos bPos : burrowBlocks) {
                BlockPos behind = bPos.relative(placeDir);
                if (burrowSet.contains(behind)) continue;

                BlockPos cursor = bPos.relative(pushDir);
                int depth = 0;
                while (burrowSet.contains(cursor) && depth < 6) {
                    cursor = cursor.relative(pushDir);
                    depth++;
                }

                BlockPos exit = cursor;
                boolean ceilingBlocked = mc.level.getBlockState(bPos.above(2)).blocksMotion();
                BlockPos exitVertical = ceilingBlocked ? exit.below() : exit.above();

                if (!mc.level.getBlockState(exit).blocksMotion() && !mc.level.getBlockState(exitVertical).blocksMotion()) {
                    validGapRoutes.add(new ValidGapRoute(pushDir, placeDir, bPos, exit));
                }
            }
        }

        if (validGapRoutes.isEmpty()) {
            return candidates;
        }

        List<PushCandidate> directKickouts = new ArrayList<>();

        for (ValidGapRoute route : validGapRoutes) {
            BlockPos pistonPos = route.basePos.relative(route.placeDir).above();
            if (!isPistonSlotViable(pistonPos, route.placeDir)) continue;

            if (isEntireBodyClear(target, burrowBlocks, route.pushDir, route.basePos)) {
                directKickouts.add(new PushCandidate(route.pushDir, route.placeDir, route.basePos, route.exitPos, true));
            }
        }

        if (!directKickouts.isEmpty()) {
            return directKickouts;
        }

        for (ValidGapRoute route : validGapRoutes) {
            Direction targetPushDir = route.pushDir;
            Direction perpA = targetPushDir.getClockWise();
            Direction perpB = targetPushDir.getCounterClockWise();

            for (BlockPos bPos : burrowBlocks) {
                if (dotPerp(bPos.subtract(route.basePos), perpA) != 0) {
                    for (Direction alignDir : new Direction[]{perpA, perpB}) {
                        BlockPos targetLinePos = bPos.relative(alignDir);
                        if (dotPerp(targetLinePos.subtract(route.basePos), perpA) == 0) {
                            Direction alignPlaceDir = alignDir.getOpposite();
                            BlockPos alignPistonPos = bPos.relative(alignPlaceDir).above();

                            if (isPistonSlotViable(alignPistonPos, alignPlaceDir)) {
                                candidates.add(new PushCandidate(alignDir, alignPlaceDir, bPos, targetLinePos, false));
                            }
                        }
                    }
                }
            }
        }

        return candidates;
    }

    private boolean isEntireBodyClear(Player target, List<BlockPos> burrowBlocks, Direction pushDir, BlockPos lineBase) {
        Direction perp = pushDir.getClockWise();
        for (BlockPos b : burrowBlocks) {
            if (dotPerp(b.subtract(lineBase), perp) != 0) {
                BlockPos checkAhead = b.relative(pushDir);
                while (burrowBlocks.contains(checkAhead)) {
                    checkAhead = checkAhead.relative(pushDir);
                }
                if (mc.level.getBlockState(checkAhead).blocksMotion()) {
                    return false;
                }
            }
        }
        return true;
    }

    private int dotPerp(BlockPos diff, Direction perp) {
        return diff.getX() * perp.getStepX() + diff.getZ() * perp.getStepZ();
    }

    private boolean doPushSmart(Player target, List<PushCandidate> candidates) {
        ActivePlan plan = targetPlans.get(target.getUUID());

        for (PushCandidate c : candidates) {
            double score = 0;

            if (c.isKickout) score += 5000.0;
            else score += 1000.0;

            if (plan != null && c.placeDir == plan.pushDir) score += 500.0;
            if (plan != null && c.placeDir == plan.pushDir.getOpposite()) score -= 9999.0;

            int extended = openSidesExtended(c.exitPos, c.placeDir);
            score += extended * 40;
            if (extended == 0) score -= 150;

            BlockPos pistonPos = c.basePos.relative(c.placeDir).above();
            if (canPlaceBlockStrict(pistonPos)) score += 25;
            if (InteractionUtil.getPlaceSide(pistonPos, placeRange.getValue()) != null) score += 15;

            BlockState pState = mc.level.getBlockState(pistonPos);
            if (pState.getBlock() instanceof PistonBaseBlock && checkPistonFacing(pistonPos, c.placeDir)) {
                score += 150;
            }
            c.score = score;
        }

        candidates.sort(Comparator.comparingDouble(c -> -c.score));

        for (PushCandidate best : candidates) {
            BlockPos pistonPos = best.basePos.relative(best.placeDir).above();
            BlockState state = mc.level.getBlockState(pistonPos);

            if (state.getBlock() instanceof PistonBaseBlock) {
                if (!checkPistonFacing(pistonPos, best.placeDir)) {
                    if (autoMine.getValue()) breakTargetInstant(pistonPos);
                    continue;
                }

                renderPistonPos = pistonPos;
                BlockPos powerPos = findAdjacentRedstone(pistonPos);
                bindPlan(target, best.placeDir, best.basePos);

                if (powerPos != null) {
                    renderRedstonePos = powerPos;
                    if (autoMine.getValue()) {
                        BlockPos targetToMine = (mineTarget.getValue() == MineTarget.PISTON) ? pistonPos : powerPos;
                        prepareSpeedMine(targetToMine);
                        if (pushActionTimer.passedMs(mineDelay.getValue().longValue())) {
                            breakTargetInstant(targetToMine);
                            recordTry(target);
                        }
                    }
                    return true;
                } else {
                    if (doPower(pistonPos, best.placeDir, best.basePos)) {
                        pushActionTimer.reset();
                        recordTry(target);
                        return true;
                    }
                }
            }

            if (tooCloseToSelf(pistonPos, target)) continue;
            clearCrystalAt(pistonPos);
            if (!canPlaceBlockStrict(pistonPos)) continue;

            if (InteractionUtil.getPlaceSide(pistonPos, placeRange.getValue()) == null) {
                if (downPower(pistonPos, best.basePos, best.placeDir)) break;
            }

            bindPlan(target, best.placeDir, best.basePos);
            doPiston(best.placeDir, pistonPos, best.basePos);
            pushActionTimer.reset();
            recordTry(target);
            return true;
        }

        return false;
    }

    private void bindPlan(Player target, Direction dir, BlockPos origin) {
        ActivePlan plan = targetPlans.computeIfAbsent(target.getUUID(), u -> new ActivePlan(dir, origin.immutable()));
        plan.lastActiveTime = System.currentTimeMillis();
    }

    private int openSidesExtended(BlockPos pos, Direction exclude) {
        int open = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (d == exclude) continue;
            BlockPos n = pos.relative(d);
            if (!mc.level.getBlockState(n).blocksMotion() && !mc.level.getBlockState(n.above()).blocksMotion()) {
                open++;
            }
        }
        return open;
    }

    private int openSides(BlockPos feet) {
        int open = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = feet.relative(d);
            if (!mc.level.getBlockState(n).blocksMotion() && !mc.level.getBlockState(n.above()).blocksMotion()) {
                open++;
            }
        }
        return open;
    }

    private boolean isEscaped(BlockPos feet) {
        return !mc.level.getBlockState(feet).blocksMotion() && openSides(feet) >= 3;
    }

    private boolean isIntersectingTarget(BlockPos pos, Player target) {
        if (mc.level == null || pos == null || target == null) return false;
        if (target.getY() - target.yo > 0.05) return false;
        if (target.getY() >= pos.getY() + 0.5) return false;

        BlockState state = mc.level.getBlockState(pos);
        if (!state.blocksMotion()) return false;

        VoxelShape shape = state.getCollisionShape(mc.level, pos);
        if (shape.isEmpty()) return false;

        VoxelShape worldShape = shape.move(pos.getX(), pos.getY(), pos.getZ());
        AABB box = target.getBoundingBox().deflate(0.04, 0.0, 0.04);
        return Shapes.joinIsNotEmpty(Shapes.create(box), worldShape, BooleanOp.AND);
    }

    private List<BlockPos> getBurrowBlocks(Player target) {
        List<BlockPos> list = new ArrayList<>();
        if (mc.level == null) return list;
        AABB box = target.getBoundingBox();

        int minX = Mth.floor(box.minX), maxX = Mth.floor(box.maxX);
        int minY = Mth.floor(box.minY), maxY = Mth.floor(box.maxY);
        int minZ = Mth.floor(box.minZ), maxZ = Mth.floor(box.maxZ);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    if (isIntersectingTarget(cursor, target)) {
                        list.add(cursor.immutable());
                    }
                }
            }
        }
        return list;
    }

    private double getExposurePercent(Player target) {
        AABB box = target.getBoundingBox().deflate(0.04, 0.0, 0.04);
        int minY = Mth.floor(box.minY), maxY = Mth.floor(box.maxY);
        int open = 0, total = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (double fx : EXPOSURE_SAMPLES) {
                for (double fz : EXPOSURE_SAMPLES) {
                    double x = box.minX + (box.maxX - box.minX) * fx;
                    double z = box.minZ + (box.maxZ - box.minZ) * fz;
                    cursor.set(Mth.floor(x), y, Mth.floor(z));
                    total++;
                    if (!mc.level.getBlockState(cursor).blocksMotion()) open++;
                }
            }
        }
        return total == 0 ? 0.0 : 100.0 * open / total;
    }

    private boolean isSidePushTarget(Player target) {
        double exposure = getExposurePercent(target);
        return exposure >= sidePushMin.getValue() && exposure <= sidePushMax.getValue();
    }

    private List<BlockPos> getBodyCells(Player target) {
        List<BlockPos> list = new ArrayList<>();
        AABB box = target.getBoundingBox().deflate(0.04, 0.0, 0.04);
        int minX = Mth.floor(box.minX), maxX = Mth.floor(box.maxX);
        int minY = Mth.floor(box.minY), maxY = Mth.floor(box.maxY);
        int minZ = Mth.floor(box.minZ), maxZ = Mth.floor(box.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (new AABB(x, y, z, x + 1.0, y + 1.0, z + 1.0).intersects(box)) {
                        list.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return list;
    }

    private BlockPos getPrimaryExposedAirCell(Player target) {
        AABB box = target.getBoundingBox().deflate(0.04, 0.0, 0.04);
        int feetY = Mth.floor(target.getY());

        BlockPos footCell = null;
        BlockPos chestCell = null;

        for (BlockPos cell : getBodyCells(target)) {
            if (new AABB(cell).intersects(box) && !mc.level.getBlockState(cell).blocksMotion()) {
                if (cell.getY() == feetY) {
                    footCell = cell;
                } else if (cell.getY() == feetY + 1) {
                    chestCell = cell;
                }
            }
        }
        return footCell != null ? footCell : chestCell;
    }

    private boolean trySidePush(Player target) {
        BlockPos airCell = getPrimaryExposedAirCell(target);
        if (airCell == null) return false;

        int feetY = Mth.floor(target.getY());

        for (Direction pushDir : Direction.Plane.HORIZONTAL) {
            if (!canExtract(target, pushDir)) continue;

            BlockPos destPos = airCell.relative(pushDir);
            if (mc.level.getBlockState(destPos).blocksMotion()) continue;

            BlockPos pistonPos = airCell.relative(pushDir.getOpposite());
            if (pistonPos.getY() > feetY + 1) continue;
            if (tooCloseToSelf(pistonPos, target)) continue;

            BlockState pistonState = mc.level.getBlockState(pistonPos);
            if (pistonState.getBlock() instanceof PistonBaseBlock) {
                if (!checkPistonFacing(pistonPos, pushDir.getOpposite())) {
                    if (autoMine.getValue()) breakTargetInstant(pistonPos);
                    continue;
                }
                bindPlan(target, pushDir.getOpposite(), airCell);
                if (findAdjacentRedstone(pistonPos) != null) {
                    recordTry(target);
                    startPushWait(target);
                    return true;
                }
                if (doPower(pistonPos, pushDir.getOpposite(), airCell)) {
                    recordTry(target);
                    startPushWait(target);
                    return true;
                }
                continue;
            }

            if (!canPlaceBlockStrict(pistonPos)) {
                if (isPistonDebris(pistonState) && autoMine.getValue()) {
                    breakTargetInstant(pistonPos);
                    continue;
                }
                continue;
            }

            if (InteractionUtil.getPlaceSide(pistonPos, placeRange.getValue()) == null) {
                downPower(pistonPos, airCell, pushDir.getOpposite());
                continue;
            }

            bindPlan(target, pushDir.getOpposite(), airCell);
            if (doPiston(pushDir.getOpposite(), pistonPos, airCell)) {
                recordTry(target);
                startPushWait(target);
                return true;
            }
        }
        return false;
    }

    private boolean tryBedrockPush(Player target, List<BlockPos> burrowBlocks) {
        List<BlockPos> bodyCells = getBodyCells(target);
        int feetY = Mth.floor(target.getY());

        for (BlockPos b : burrowBlocks) {
            if (!mc.level.getBlockState(b).is(Blocks.BEDROCK)) continue;
            for (Direction out : Direction.Plane.HORIZONTAL) {
                BlockPos exposed = b.relative(out);
                if (mc.level.getBlockState(exposed).blocksMotion()) continue;
                if (!bodyCells.contains(exposed)) continue;

                BlockPos pistonPos = exposed.relative(out);
                if (pistonPos.getY() > feetY + 1) continue;
                if (tooCloseToSelf(pistonPos, target)) continue;

                BlockState pistonState = mc.level.getBlockState(pistonPos);
                if (pistonState.getBlock() instanceof PistonBaseBlock) {
                    if (!checkPistonFacing(pistonPos, out)) continue;
                    bindPlan(target, out, b);
                    if (findAdjacentRedstone(pistonPos) != null) {
                        recordTry(target);
                        startPushWait(target);
                        return true;
                    }
                    if (doPower(pistonPos, out, b)) {
                        recordTry(target);
                        startPushWait(target);
                        return true;
                    }
                    continue;
                }

                if (!canPlaceBlockStrict(pistonPos)) continue;
                if (InteractionUtil.getPlaceSide(pistonPos, placeRange.getValue()) == null) continue;

                bindPlan(target, out, b);
                if (doPiston(out, pistonPos, b)) {
                    recordTry(target);
                    startPushWait(target);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean canExtract(Player target, Direction dir) {
        AABB box = target.getBoundingBox().deflate(0.04, 0.0, 0.04);
        Direction.Axis axis = dir.getAxis();
        boolean xAxis = axis == Direction.Axis.X;
        boolean positive = dir.getAxisDirection().getStep() > 0;
        double lo = xAxis ? box.minX : box.minZ;
        double hi = xAxis ? box.maxX : box.maxZ;
        double bLo = xAxis ? box.minZ : box.minX;
        double bHi = xAxis ? box.maxZ : box.maxX;

        int aMin = Mth.floor(positive ? lo : lo - 1.0);
        int aMax = Mth.floor(positive ? hi + 1.0 : hi);
        int bMin = Mth.floor(bLo), bMax = Mth.floor(bHi);
        int yMin = Mth.floor(box.minY), yMax = Mth.floor(box.maxY);

        double needed = 0.0;
        double available = 1.0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int a = aMin; a <= aMax; a++) {
            for (int b = bMin; b <= bMax; b++) {
                for (int y = yMin; y <= yMax; y++) {
                    if (xAxis) cursor.set(a, y, b); else cursor.set(b, y, a);
                    BlockState state = mc.level.getBlockState(cursor);
                    if (!state.blocksMotion()) continue;

                    double cMin = a, cMax = a + 1.0;
                    boolean transverse = bHi > b && bLo < b + 1.0 && box.maxY > y && box.minY < y + 1.0;
                    if (!transverse) continue;

                    if (cMax > lo && cMin < hi) {
                        needed = Math.max(needed, positive ? cMax - lo : hi - cMin);
                    } else if (positive ? cMin >= hi : cMax <= lo) {
                        available = Math.min(available, Math.max(0.0, positive ? cMin - hi : lo - cMax));
                    }
                }
            }
        }
        return available >= needed - 1.0E-6;
    }

    private boolean isPistonDebris(BlockState s) {
        return s.getBlock() instanceof PistonBaseBlock
                || s.getBlock() instanceof PistonHeadBlock
                || s.getBlock() == Blocks.MOVING_PISTON;
    }

    private boolean isPistonSlotViable(BlockPos pistonPos, Direction i) {
        BlockState state = mc.level.getBlockState(pistonPos);
        if (state.getBlock() instanceof PistonBaseBlock) {
            return checkPistonFacing(pistonPos, i);
        }
        if (isPistonDebris(state) && autoMine.getValue()) {
            breakTargetInstant(pistonPos);
        }
        return state.canBeReplaced();
    }

    private void prepareSpeedMine(BlockPos pos) {
        SpeedMineModule speedMine = SpeedMineModule.INSTANCE;
        if (speedMine != null && speedMine.isEnabled()) {
            BlockPos currentMine = SpeedMineModule.getBreakPos();
            if (currentMine == null || !currentMine.equals(pos)) {
                speedMine.mine(pos);
            }
        }
    }

    private void breakTargetInstant(BlockPos pos) {
        SpeedMineModule speedMine = SpeedMineModule.INSTANCE;
        if (speedMine != null && speedMine.isEnabled()) {
            BlockPos currentMine = SpeedMineModule.getBreakPos();
            if (currentMine != null && currentMine.equals(pos)) {
                speedMine.breakCurrentInstant();
            } else {
                speedMine.mine(pos);
            }
        }
    }

    private boolean doPiston(Direction lookDir, BlockPos pos, BlockPos targetPos) {
        Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());
        if (side == null) return false;

        renderPistonPos = pos;
        float pistonYaw = dirToYaw(lookDir);
        float pistonPitch = calcSafePistonPitch(pos);

        Runnable placeAction = () -> {
            beginPlaceFix();
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof PistonBaseBlock,
                    resolveSwitchMode(), this);
            boolean placed = false;
            if (lease.isUsable()) {
                placed = InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side);
                Booger.switchManager.revert(lease);
            }
            endPlaceFix();

            if (!placed) return;
            if (findAdjacentRedstone(pos) != null) {
                pushActionTimer.reset();
                return;
            }
            doPower(pos, lookDir, targetPos);
        };

        executeWithRotation(new Angles(pistonYaw, pistonPitch), placeAction);
        return true;
    }

    private boolean doPower(BlockPos pistonPos, Direction pistonDir, BlockPos targetPos) {
        Long lastPowerTime = poweredPistons.get(pistonPos);
        if (lastPowerTime != null && System.currentTimeMillis() - lastPowerTime < redstoneDelay.getValue().longValue()) {
            return true;
        }

        Direction facing = getPistonFacing(pistonPos);
        Direction pushDir = pistonDir.getOpposite();
        BlockPos dest = targetPos.relative(pushDir);

        for (Direction d : Direction.values()) {
            if (d == facing) continue;
            BlockPos powerPos = pistonPos.relative(d);

            if (powerPos.equals(dest) || powerPos.equals(dest.above())) continue;

            clearCrystalAt(powerPos);
            if (!doPowerAt(powerPos)) {
                poweredPistons.put(pistonPos.immutable(), System.currentTimeMillis());
                return true;
            }
        }
        return false;
    }

    private boolean doPowerAt(BlockPos powerPos) {
        if (!canPlaceBlockStrict(powerPos)) return true;

        Direction side = InteractionUtil.getPlaceSide(powerPos, placeRange.getValue());
        if (side == null) return true;

        Vec3 hitVec = InteractionUtil.getPlaceHitVec(powerPos, side);
        Runnable placeAction = () -> {
            beginPlaceFix();
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.REDSTONE_BLOCK), resolveSwitchMode(), this);
            if (lease.isUsable()) {
                InteractionUtil.place(powerPos, false, InteractionHand.MAIN_HAND, true, side);
                Booger.switchManager.revert(lease);
            }
            endPlaceFix();
        };

        renderRedstonePos = powerPos;
        executeWithRotation(Angles.pos(hitVec), placeAction);
        return false;
    }

    private boolean downPower(BlockPos pistonPos, BlockPos targetPos, Direction pistonDir) {
        if (InteractionUtil.getPlaceSide(pistonPos, placeRange.getValue()) != null) return false;
        BlockPos below = pistonPos.below();

        Direction pushDir = pistonDir.getOpposite();
        BlockPos dest = targetPos.relative(pushDir);
        if (below.equals(dest) || below.equals(dest.above())) return true;

        if (!canPlaceBlockStrict(below)) return true;

        Direction side = InteractionUtil.getPlaceSide(below, placeRange.getValue());
        if (side == null) return true;

        Vec3 hitVec = InteractionUtil.getPlaceHitVec(below, side);
        Runnable placeAction = () -> {
            beginPlaceFix();
            SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                    stack -> stack.is(Items.REDSTONE_BLOCK), resolveSwitchMode(), this);
            if (lease.isUsable()) {
                InteractionUtil.place(below, false, InteractionHand.MAIN_HAND, true, side);
                Booger.switchManager.revert(lease);
            }
            endPlaceFix();
        };

        renderRedstonePos = below;
        executeWithRotation(Angles.pos(hitVec), placeAction);
        return false;
    }

    private BlockPos findAdjacentRedstone(BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos side = pos.relative(d);
            if (mc.level.getBlockState(side).is(Blocks.REDSTONE_BLOCK)) return side;
        }
        return null;
    }

    private boolean canPlaceBlockStrict(BlockPos pos) {
        if (mc.player.getEyePosition().distanceToSqr(pos.getCenter()) > placeRange.getValue() * placeRange.getValue()) {
            return false;
        }
        if (!mc.level.getBlockState(pos).canBeReplaced()) {
            return false;
        }
        AABB box = new AABB(pos);
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, box, Entity::isAlive)) {
            if (!(entity instanceof ItemEntity) && !(entity instanceof ExperienceOrb)) {
                return false;
            }
        }
        return true;
    }

    private void executeWithRotation(Angles angles, Runnable action) {
        if (!rotate.getValue() || Booger.rotationManager == null || rotateMode.getValue() == RotateMode.NONE) {
            action.run();
            return;
        }
        RotateMode mode = rotateMode.getValue();
        if (mode == RotateMode.C06) {
            Booger.rotationManager.rotateC06(angles, ROTATION_PRIORITY, action);
        } else {
            Booger.rotationManager.sync(angles, ROTATION_PRIORITY, action, mode.toClientMode(), this, this::isEnabled);
        }
    }

    private void clearCrystalAt(BlockPos pos) {
        if (!breakCrystal.getValue() || mc.level == null) return;

        if (explodeMode.getValue() == ExplodeMode.PACKET) {
            for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(pos).inflate(2.0))) {
                if (crystal.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= 4.0) {
                    mc.player.connection.send(ServerboundInteractPacket.createAttackPacket(crystal, mc.player.isShiftKeyDown()));
                    swing(InteractionHand.MAIN_HAND);
                    return;
                }
            }
        } else {
            for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(pos).inflate(2.0))) {
                if (crystal.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= 4.0) {
                    mc.gameMode.attack(mc.player, crystal);
                    swing(InteractionHand.MAIN_HAND);
                    return;
                }
            }
        }
    }

    private boolean checkPistonFacing(BlockPos pistonPos, Direction i) {
        Direction facing = getPistonFacing(pistonPos);
        return facing != null && facing.getOpposite() == i;
    }

    private Direction getPistonFacing(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof PistonBaseBlock) {
            return state.getValue(BlockStateProperties.FACING);
        }
        return null;
    }

    private float calcSafePistonPitch(BlockPos pistonPos) {
        double dy = (pistonPos.getY() + 0.5) - (mc.player.getY() + mc.player.getEyeHeight());
        double dx = (pistonPos.getX() + 0.5) - mc.player.getX();
        double dz = (pistonPos.getZ() + 0.5) - mc.player.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontalDist)));
        return (float) Math.max(-30.0, Math.min(30.0, pitch));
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

    private boolean tooCloseToSelf(BlockPos pos, Player target) {
        double hDiff = mc.player.getY() - target.getY();
        return (hDiff <= -1.0 || hDiff >= 2.0) && mc.player.distanceToSqr(pos.getCenter()) < 6.76;
    }

    private boolean isMoving() {
        return mc.player.zza != 0.0f || mc.player.xxa != 0.0f;
    }

    private boolean shouldEatPause() {
        if (!eatPause.getValue()) return false;
        if (mc.player.isUsingItem()) return mc.player.getUseItem().getItem() instanceof PotionItem || mc.player.getUseItem().has(net.minecraft.core.component.DataComponents.FOOD);
        return false;
    }

    private boolean hasItem(net.minecraft.world.item.Item item) {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).is(item)) return true;
        }
        return false;
    }

    private List<Player> getEnemies() {
        List<Player> list = new ArrayList<>();
        double maxDistSq = targetRange.getValue() * targetRange.getValue();
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            if (mc.player.distanceToSqr(p) <= maxDistSq) list.add(p);
        }
        return list;
    }

    private boolean isOnCooldown(Player target) {
        if (!savePiston.getValue()) return false;
        Long end = playerCooldownMap.get(target.getUUID());
        if (end != null) {
            if (System.currentTimeMillis() < end) return true;
            playerCooldownMap.remove(target.getUUID());
            playerTryCountMap.remove(target.getUUID());
        }
        return false;
    }

    private void recordTry(Player target) {
        if (!savePiston.getValue()) return;
        UUID id = target.getUUID();
        int count = playerTryCountMap.getOrDefault(id, 0) + 1;
        playerTryCountMap.put(id, count);
        if (count >= tryCount.getValue()) {
            playerCooldownMap.put(id, System.currentTimeMillis() + updateDelay.getValue().longValue());
            playerTryCountMap.remove(id);
        }
    }

    private void clearRecord(Player target) {
        playerTryCountMap.remove(target.getUUID());
        playerCooldownMap.remove(target.getUUID());
    }

    private void cleanupRecords(List<Player> enemies) {
        Set<UUID> alive = new HashSet<>();
        for (Player p : enemies) alive.add(p.getUUID());
        playerTryCountMap.keySet().removeIf(u -> !alive.contains(u));
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode mode = switchMode.getValue();
        if (mode != SwitchMode.DEFAULT) return mode.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    private void beginPlaceFix() {
        if (moveFix.getValue() == MoveFixMode.OFF) return;
        if (moveFix.getValue() == MoveFixMode.SPRINT_PACKET) {
            wasSprinting = mc.player.isSprinting();
            if (wasSprinting) mc.player.connection.send(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
        }
    }

    private void endPlaceFix() {
        if (moveFix.getValue() == MoveFixMode.OFF) return;
        if (moveFix.getValue() == MoveFixMode.SPRINT_PACKET && wasSprinting) {
            mc.player.connection.send(new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
        }
    }

    private void startPushWait(Player target) {
        pushWaitId = target.getUUID();
        pushWaitRemain = PUSH_WAIT_TICKS;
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

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue()) return;
        if (renderPistonPos != null) {
            RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(renderPistonPos), pistonColor.getValue());
            RenderUtil.drawBox(event.getMatrix(), new AABB(renderPistonPos), pistonOutline.getValue(), 1.5f);
        }
        if (renderRedstonePos != null) {
            RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(renderRedstonePos), redstoneColor.getValue());
            RenderUtil.drawBox(event.getMatrix(), new AABB(renderRedstonePos), redstoneOutline.getValue(), 1.5f);
        }
    }
}
