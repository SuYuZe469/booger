package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AutoWebModule extends Module {
    public static final int ROTATION_PRIORITY = 600;

    public static AutoWebModule INSTANCE;

    public static boolean force;
    public static boolean ignore;

    public final Setting<Page> page = mode("Page", Page.GENERAL);

    public final Setting<Long> placeDelay = num("PlaceDelay", 50L, 0L, 500L, 1L);
    public final Setting<Integer> blocksPer = num("BlocksPer", 2, 1, 10);
    public final Setting<Integer> predictTicks = num("PredictTicks", 21, 0, 50);
    public final Setting<Integer> maxWebs = num("MaxWebs", 8, 1, 8);
    public final Setting<Double> placeRange = num("PlaceRange", 5.0, 0.0, 6.0, 0.1);
    public final Setting<Double> targetRange = num("TargetRange", 6.2, 0.0, 8.0, 0.1);
    public final Setting<Boolean> detectMining = bool("DetectMining", true);
    public final Setting<Timing> timing = mode("Timing", Timing.PRE);
    public final Setting<Boolean> feet = bool("Feet", true);
    public final Setting<Boolean> feetExtend = bool("FeetExtend", false);
    public final Setting<Boolean> face = bool("Face", false);
    public final Setting<Boolean> down = bool("Down", false);
    public final Setting<Boolean> usingPause = bool("UsingPause", true);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);

    public final Setting<Boolean> rotate = bool("Rotate", false);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<Boolean> yawStep = bool("YawStep", false);
    public final Setting<Boolean> whenElytra = bool("FallFlying", true);
    public final Setting<Double> steps = num("Steps", 0.3, 0.1, 1.0, 0.01);
    public final Setting<Boolean> onlyLooking = bool("OnlyLooking", true);
    public final Setting<Double> fov = num("Fov", 20.0, 0.0, 360.0, 0.1);
    public final Setting<Integer> priority = num("Priority", 10, 0, 100);

    private final Timer timer = new Timer();
    private final Set<BlockPos> attemptedPositions = new LinkedHashSet<>();
    private BlockPos pendingRotation;
    private boolean pendingIgnore;
    private int progress;

    public AutoWebModule() {
        super("AutoWeb", "Places cobwebs in nearby enemy positions.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class || eventType == TickEvent.Post.class
                ? ROTATION_PRIORITY
                : 0;
    }

    private void configureVisibility() {
        Setting<?>[] general = {
                placeDelay, blocksPer, predictTicks, maxWebs, placeRange, targetRange,
                detectMining, timing, feet, feetExtend, face, down, usingPause, switchMode, swingMode
        };
        for (Setting<?> setting : general) setting.setVisibility(value -> page.getValue() == Page.GENERAL);

        rotate.setVisibility(value -> page.getValue() == Page.ROTATE);
        rotateMode.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue());
        yawStep.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue());
        yawStep.setParent(rotate);
        whenElytra.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue() && yawStep.getValue());
        whenElytra.setParent(yawStep);
        steps.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue() && yawStep.getValue());
        steps.setParent(yawStep);
        onlyLooking.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue() && yawStep.getValue());
        onlyLooking.setParent(yawStep);
        fov.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue()
                && yawStep.getValue() && onlyLooking.getValue());
        fov.setParent(onlyLooking);
        priority.setVisibility(value -> page.getValue() == Page.ROTATE && rotate.getValue() && yawStep.getValue());
        priority.setParent(yawStep);
    }

    @Override
    public void onEnable() {
        force = false;
        ignore = false;
        attemptedPositions.clear();
        pendingRotation = null;
        pendingIgnore = false;
        progress = 0;
        timer.setMs(placeDelay.getValue());
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Override
    public void onDisable() {
        force = false;
        ignore = false;
        attemptedPositions.clear();
        pendingRotation = null;
        pendingIgnore = false;
        progress = 0;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Override
    public String getDisplayInfo() {
        return pendingRotation == null ? null : "Working";
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (timing.getValue() == Timing.POST) return;
        update();
    }

    @Subscribe
    public void onPostTick(TickEvent.Post event) {
        if (timing.getValue() == Timing.PRE) return;
        update();
    }

    private void update() {
        if (nullCheck() || mc.gameMode == null) return;
        if (pendingRotation != null) {
            if (!isPendingPlacementValid(pendingRotation)) {
                pendingRotation = null;
                pendingIgnore = false;
                if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
            } else {
                return;
            }
        }
        if (!force && !timer.passedMs(placeDelay.getValue())) return;
        if (!hasUsableWeb()) return;
        if (usingPause.getValue() && mc.player.isUsingItem()) return;

        attemptedPositions.clear();
        progress = 0;
        ignore = force;
        try {
            for (Player player : enemies()) {
                if (progress >= blocksPer.getValue()) return;

                AABB predictedBox = predictBox(player);
                AABB currentBox = player.getBoundingBox();

                List<BlockPos> feetPositions = collectPositions(0.0, predictedBox, currentBox);
                List<BlockPos> facePositions = collectPositions(1.1, predictedBox, currentBox);

                int webs = countWebs(predictedBox, currentBox);

                if (feet.getValue()) {
                    boolean alreadyHasFeetWeb = false;
                    for (BlockPos p : feetPositions) {
                        if (isWebBlock(p)) {
                            alreadyHasFeetWeb = true;
                            break;
                        }
                    }
                    if (!alreadyHasFeetWeb || ignore) {
                        for (BlockPos pos : feetPositions) {
                            PlacementAttempt attempt = placeWeb(pos);
                            if (attempt == PlacementAttempt.PENDING) return;
                            if (attempt == PlacementAttempt.PLACED) {
                                webs++;
                                break;
                            }
                        }
                    }
                }

                if (down.getValue()) {
                    Vec3 center = predictedBox.getCenter();
                    PlacementAttempt attempt = placeWeb(
                            BlockPos.containing(center.x, predictedBox.minY - 0.8, center.z));
                    if (attempt == PlacementAttempt.PENDING) return;
                }

                if (webs >= maxWebs.getValue() && !ignore) continue;

                if (feetExtend.getValue()) {
                    for (BlockPos pos : feetPositions) {
                        PlacementAttempt attempt = placeWeb(pos);
                        if (attempt == PlacementAttempt.PENDING) return;
                        if (attempt == PlacementAttempt.PLACED && ++webs >= maxWebs.getValue()) break;
                    }
                }

                if (webs >= maxWebs.getValue() && !ignore) continue;
                if (!face.getValue()) continue;

                for (BlockPos pos : facePositions) {
                    PlacementAttempt attempt = placeWeb(pos);
                    if (attempt == PlacementAttempt.PENDING) return;
                    if (attempt == PlacementAttempt.PLACED && ++webs >= maxWebs.getValue()) break;
                }
            }
        } finally {
            ignore = false;
        }
    }

    private PlacementAttempt placeWeb(BlockPos pos) {
        if (pos == null || !attemptedPositions.add(pos.immutable()) || progress >= blocksPer.getValue()) {
            return PlacementAttempt.SKIPPED;
        }
        if (detectMining.getValue() && isMining(pos)) return PlacementAttempt.SKIPPED;
        boolean allowExisting = ignore && mc.level.getBlockState(pos).is(Blocks.COBWEB);
        if (!canPlaceWeb(pos, allowExisting)) return PlacementAttempt.SKIPPED;

        Direction support = InteractionUtil.getPlaceSide(pos, placeRange.getValue());
        if (support == null || pos.getY() >= 320) return PlacementAttempt.SKIPPED;
        Vec3 hit = InteractionUtil.getPlaceHitVec(pos, support);

        if (advanceYawStep(hit)) return PlacementAttempt.PENDING;

        RotationRequest request = rotationRequest();
        if (request == RotationRequest.NONE) {
            return placeNow(pos, support, allowExisting) ? PlacementAttempt.PLACED : PlacementAttempt.SKIPPED;
        }
        if (request == RotationRequest.C06) {
            final boolean[] placed = {false};
            Booger.rotationManager.rotateC06(Angles.pos(hit), effectivePriority(),
                    () -> placed[0] = placeNow(pos, support, allowExisting));
            return placed[0] ? PlacementAttempt.PLACED : PlacementAttempt.SKIPPED;
        }

        pendingRotation = pos.immutable();
        pendingIgnore = allowExisting;
        Booger.rotationManager.sync(Angles.pos(hit), effectivePriority(), () -> {
                    try {
                        placeNow(pos, support, allowExisting);
                    } finally {
                        if (pos.equals(pendingRotation)) {
                            pendingRotation = null;
                            pendingIgnore = false;
                        }
                    }
                }, request.toClientMode(), this,
                () -> isPendingPlacementValid(pos));
        return PlacementAttempt.PENDING;
    }

    private boolean placeNow(BlockPos pos, Direction support, boolean allowExisting) {
        if (!isEnabled() || nullCheck() || !canPlaceWeb(pos, allowExisting)) return false;
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (Booger.switchManager == null) return false;
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(this::isCobweb, mode, this);
        if (!lease.isUsable()) return false;

        try {
            if (!isCobweb(mc.player.getMainHandItem())) return false;
            boolean placed = InteractionUtil.placeIgnoringEntities(pos, InteractionHand.MAIN_HAND, false, support, allowExisting);
            if (placed) {
                swing(InteractionHand.MAIN_HAND);
                progress++;
                force = false;
                timer.reset();
            }
            return placed;
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private boolean advanceYawStep(Vec3 hit) {
        if (!shouldYawStep() || Booger.rotationManager == null) return false;
        Angles target = Angles.pos(hit);
        if (Booger.rotationManager.inFov(target, fov.getValue().floatValue())) return false;

        float fraction = steps.getValue().floatValue();
        float currentYaw = Booger.rotationManager.getServerYaw();
        float currentPitch = Booger.rotationManager.getServerPitch();
        Angles next = new Angles(
                currentYaw + Mth.wrapDegrees(target.yRot() - currentYaw) * fraction,
                currentPitch + (target.xRot() - currentPitch) * fraction
        );
        Booger.rotationManager.sync(next, effectivePriority(), () -> {
        }, AntiCheatModule.RotateMode.SMOOTH, this, this::isEnabled);
        return onlyLooking.getValue();
    }

    private boolean isPendingPlacementValid(BlockPos pos) {
        boolean valid = isEnabled() && pos != null && pos.equals(pendingRotation)
                && canPlaceWeb(pos, pendingIgnore)
                && InteractionUtil.getPlaceSide(pos, placeRange.getValue()) != null;
        if (!valid && pos != null && pos.equals(pendingRotation)) {
            pendingRotation = null;
            pendingIgnore = false;
        }
        return valid;
    }

    private boolean canPlaceWeb(BlockPos pos, boolean allowExisting) {
        if (mc.level == null || pos == null) return false;
        BlockState state = mc.level.getBlockState(pos);
        return state.canBeReplaced() || (allowExisting && state.is(Blocks.COBWEB));
    }

    private boolean hasUsableWeb() {
        if (isCobweb(mc.player.getMainHandItem())) return true;
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (mode == AntiCheatModule.SwitchMode.NONE) return false;
        int limit = mode == AntiCheatModule.SwitchMode.INVENTORY ? 36 : 9;
        for (int slot = 0; slot < limit; slot++) {
            if (isCobweb(mc.player.getInventory().getItem(slot))) return true;
        }
        return false;
    }

    private boolean isCobweb(ItemStack stack) {
        return stack != null && stack.is(Items.COBWEB);
    }

    private boolean isMining(BlockPos pos) {
        return pos.equals(SpeedMineModule.getBreakPos()) || pos.equals(SpeedMineModule.secondPos);
    }

    private List<Player> enemies() {
        if (nullCheck()) return List.of();
        double range = targetRange.getValue();
        double rangeSqr = range * range;
        List<Player> result = new ArrayList<>();
        for (Player player : mc.level.getEntitiesOfClass(Player.class,
                mc.player.getBoundingBox().inflate(range), Entity::isAlive)) {
            if (player == mc.player || !player.isAlive()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;
            if (mc.player.distanceToSqr(player) <= rangeSqr) result.add(player);
        }
        return result;
    }

    private AABB predictBox(Player player) {
        int ticks = predictTicks.getValue();
        if (ticks <= 0) return player.getBoundingBox();
        return CrystalPrediction.predict(mc.level, player, ticks,
                new CrystalPrediction.Settings(false, 1.0, 1.0, 1.0));
    }

    private List<BlockPos> collectPositions(double yOffset, AABB... boxes) {
        Set<BlockPos> result = new LinkedHashSet<>();
        final double eps = 1.0E-3;
        for (AABB box : boxes) {
            double yy = box.minY + yOffset;
            if (yOffset > 0 && yy >= box.maxY) continue;

            int y = Mth.floor(yy + eps);
            int minX = Mth.floor(box.minX + eps), maxX = Mth.floor(box.maxX - eps);
            int minZ = Mth.floor(box.minZ + eps), maxZ = Mth.floor(box.maxZ - eps);
            Vec3 c = box.getCenter();

            List<BlockPos> local = new ArrayList<>();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    local.add(new BlockPos(x, y, z));
                }
            }
            local.sort(Comparator.comparingDouble(p -> {
                double dx = p.getX() + 0.5 - c.x;
                double dz = p.getZ() + 0.5 - c.z;
                return dx * dx + dz * dz;
            }));
            result.addAll(local);
        }
        return new ArrayList<>(result);
    }

    private boolean isWebBlock(BlockPos pos) {
        return mc.level.getBlockState(pos).is(Blocks.COBWEB) && !isMining(pos);
    }

    private int countWebs(AABB... boxes) {
        Set<BlockPos> checked = new LinkedHashSet<>();
        int webs = 0;
        for (double yo : new double[]{0.0, 1.1}) {
            for (BlockPos pos : collectPositions(yo, boxes)) {
                if (checked.add(pos) && isWebBlock(pos)) webs++;
            }
        }
        return webs;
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
        if (shouldYawStep()) return RotationRequest.NONE;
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

    public enum Page { GENERAL, ROTATE }
    public enum Timing { ALL, PRE, POST }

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
        NONE, SMOOTH, ONTICK, C06;

        private AntiCheatModule.RotateMode toClientMode() {
            return this == SMOOTH ? AntiCheatModule.RotateMode.SMOOTH : AntiCheatModule.RotateMode.ONTICK;
        }
    }

    private enum PlacementAttempt { SKIPPED, PLACED, PENDING }
}
