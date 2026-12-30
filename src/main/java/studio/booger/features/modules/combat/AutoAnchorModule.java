package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.AutoCrystal.AutoCrystalDamage;
import studio.booger.features.modules.combat.AutoCrystal.CrystalPrediction;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AutoAnchorModule extends Module {
    public static AutoAnchorModule INSTANCE;
    private static final DecimalFormat DF = new DecimalFormat("0.0");

    public enum Page { GENERAL, CALC, ROTATION, RENDER }
    public enum RotateMode { DEFAULT, NONE, SMOOTH, ONTICK, C06 }
    public enum SwitchMode { DEFAULT, NONE, NORMAL, SILENT, INVENTORY }
    public enum SwingMode { AUTO, MAIN, OFF, PACKET, NONE }

    public final Setting<Page> page = mode("Page", Page.GENERAL);

    public final Setting<Double> targetRange = num("TargetRange", 10.0, 1.0, 15.0, 0.5);
    public final Setting<Double> placeRange = num("PlaceRange", 5.0, 1.0, 6.0, 0.1);
    public final Setting<Long> placeDelay = num("Delay", 40L, 0L, 500L, 5L);
    public final Setting<Boolean> detectMining = bool("DetectMining", true);
    public final Setting<Boolean> breakCrystal = bool("BreakCrystal", true);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.PACKET);

    public final Setting<Boolean> asynchronous = bool("Async", true);
    public final Setting<Boolean> prediction = bool("Prediction", true);
    public final Setting<Integer> predictTicks = num("PredictTicks", 2, 0, 10);
    public final Setting<Boolean> predictSelf = bool("PredictSelf", true);
    public final Setting<Double> minDamage = num("MinDamage", 4.0, 1.0, 36.0, 0.5);
    public final Setting<Double> maxSelfDamage = num("MaxSelfDamage", 10.0, 1.0, 36.0, 0.5);
    public final Setting<Double> damageRatio = num("DamageRatio", 1.2, 0.1, 3.0, 0.1);
    public final Setting<Boolean> safety = bool("Safety", true);
    public final Setting<Boolean> ignoreNakeds = bool("IgnoreNakeds", false);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> fill = color("Fill", 255, 120, 0, 40);
    public final Setting<Color> box = color("Box", 255, 140, 0, 255);
    public final Setting<Boolean> renderDamage = bool("RenderDamage", true);

    private final ExecutorService calculationExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "AutoAnchor-Calc-Thread");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean isCalculating = new AtomicBoolean(false);

    private final Timer timer = new Timer();
    private volatile TargetPos currentTarget;

    private static final CrystalPrediction.Settings PREDICTION_SETTINGS =
            new CrystalPrediction.Settings(false, 1.0, 1.0, 1.0);

    public AutoAnchorModule() {
        super("AutoAnchor", "Automatically places, charges and explodes respawn anchors.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    private void configureVisibility() {
        targetRange.setVisibility(v -> page.getValue() == Page.GENERAL);
        placeRange.setVisibility(v -> page.getValue() == Page.GENERAL);
        placeDelay.setVisibility(v -> page.getValue() == Page.GENERAL);
        detectMining.setVisibility(v -> page.getValue() == Page.GENERAL);
        breakCrystal.setVisibility(v -> page.getValue() == Page.GENERAL);
        switchMode.setVisibility(v -> page.getValue() == Page.GENERAL);
        swingMode.setVisibility(v -> page.getValue() == Page.GENERAL);

        asynchronous.setVisibility(v -> page.getValue() == Page.CALC);
        prediction.setVisibility(v -> page.getValue() == Page.CALC);
        predictTicks.setVisibility(v -> page.getValue() == Page.CALC && prediction.getValue());
        predictSelf.setVisibility(v -> page.getValue() == Page.CALC && prediction.getValue());
        minDamage.setVisibility(v -> page.getValue() == Page.CALC);
        maxSelfDamage.setVisibility(v -> page.getValue() == Page.CALC);
        damageRatio.setVisibility(v -> page.getValue() == Page.CALC);
        safety.setVisibility(v -> page.getValue() == Page.CALC);
        ignoreNakeds.setVisibility(v -> page.getValue() == Page.CALC);

        rotateMode.setVisibility(v -> page.getValue() == Page.ROTATION);

        render.setVisibility(v -> page.getValue() == Page.RENDER);
        fill.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        box.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        renderDamage.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
    }

    @Override
    public void onEnable() {
        currentTarget = null;
        isCalculating.set(false);
        timer.reset();
    }

    @Override
    public void onDisable() {
        currentTarget = null;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Override
    public String getDisplayInfo() {
        if (currentTarget != null && currentTarget.target() != null) {
            return currentTarget.target().getName().getString() + ", " + DF.format(currentTarget.targetDamage());
        }
        return null;
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.player.isSpectator()) {
            currentTarget = null;
            return;
        }

        if (mc.level.dimension() == Level.NETHER) {
            currentTarget = null;
            return;
        }

        if (!hasItem(Items.RESPAWN_ANCHOR) || !hasItem(Items.GLOWSTONE)) {
            currentTarget = null;
            return;
        }

        if (asynchronous.getValue()) {
            requestAsyncCalculation();
        } else {
            currentTarget = calculateBestAnchor();
        }

        if (currentTarget != null && timer.passedMs(placeDelay.getValue())) {
            executeAnchorAction(currentTarget);
            timer.reset();
        }
    }

    private void executeAnchorAction(TargetPos target) {
        BlockPos pos = target.pos();
        if (pos == null) return;

        if (detectMining.getValue() && isMining(pos)) {
            return;
        }

        Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());
        if (side == null) return;
        Vec3 hitVec = InteractionUtil.getPlaceHitVec(pos, side);

        executeWithRotation(hitVec, () -> {
            BlockState state = mc.level.getBlockState(pos);

            if (!(state.getBlock() instanceof RespawnAnchorBlock)) {

                if (isBlockedByEntities(pos)) return;

                if (breakCrystal.getValue()) {
                    breakBlockingCrystals(pos);
                }

                SwitchManager.Lease anchorLease = Booger.switchManager.switchToOwned(
                        s -> s.is(Items.RESPAWN_ANCHOR), resolveSwitchMode(), this);
                if (anchorLease.isUsable()) {
                    try {
                        InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side);
                        swing(InteractionHand.MAIN_HAND);
                    } finally {
                        Booger.switchManager.revert(anchorLease);
                    }
                }
                return;
            }

            int charges = state.getValue(RespawnAnchorBlock.CHARGE);

            if (charges < 1) {
                SwitchManager.Lease glowstoneLease = Booger.switchManager.switchToOwned(
                        s -> s.is(Items.GLOWSTONE), resolveSwitchMode(), this);
                if (glowstoneLease.isUsable()) {
                    try {
                        useBlock(pos, side);
                    } finally {
                        Booger.switchManager.revert(glowstoneLease);
                    }
                }
            }

            SwitchManager.Lease explodeLease = Booger.switchManager.switchToOwned(
                    s -> !s.is(Items.GLOWSTONE), resolveSwitchMode(), this);
            if (explodeLease.isUsable()) {
                try {
                    useBlock(pos, side);
                } finally {
                    Booger.switchManager.revert(explodeLease);
                }
            }
        });
    }

    private void useBlock(BlockPos pos, Direction side) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), side, pos, false);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        swing(InteractionHand.MAIN_HAND);
    }

    private void breakBlockingCrystals(BlockPos pos) {
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(pos), Entity::isAlive)) {
            if (mc.player.distanceToSqr(crystal) > 36.0) continue;
            mc.gameMode.attack(mc.player, crystal);
            swing(InteractionHand.MAIN_HAND);
        }
    }

    private void requestAsyncCalculation() {
        if (isCalculating.compareAndSet(false, true)) {
            List<Player> targetCandidates = getTargetSnapshots();
            calculationExecutor.execute(() -> {
                try {
                    currentTarget = calculateBestAnchorInternal(targetCandidates);
                } catch (Throwable ignored) {
                } finally {
                    isCalculating.set(false);
                }
            });
        }
    }

    private TargetPos calculateBestAnchor() {
        return calculateBestAnchorInternal(getTargetSnapshots());
    }

    private TargetPos calculateBestAnchorInternal(List<Player> targets) {
        if (mc.player == null || mc.level == null || targets.isEmpty()) return null;

        BlockPos playerPos = mc.player.blockPosition();
        int radius = (int) Math.ceil(placeRange.getValue());
        double maxReachSqr = placeRange.getValue() * placeRange.getValue();

        BlockPos bestPos = null;
        Player bestTarget = null;
        double bestTargetDmg = 0.0;
        double bestSelfDmg = 0.0;

        int selfTicks = (prediction.getValue() && predictSelf.getValue()) ? predictTicks.getValue() : 0;
        AABB selfBox = predictedBox(mc.player, selfTicks);

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = playerPos.offset(x, y, z);
                    if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > maxReachSqr) continue;

                    BlockState state = mc.level.getBlockState(pos);
                    boolean isAnchor = state.getBlock() instanceof RespawnAnchorBlock;

                    if (!state.canBeReplaced() && !isAnchor) continue;

                    if (!isAnchor && isBlockedByEntities(pos)) continue;

                    if (InteractionUtil.getPlaceSide(pos, placeRange.getValue()) == null) continue;
                    if (detectMining.getValue() && isMining(pos)) continue;

                    Vec3 explosionVec = Vec3.atCenterOf(pos);

                    float selfDmg = calculateAnchorDamage(mc.player, selfBox, explosionVec, pos);

                    if (safety.getValue()) {
                        float selfHp = mc.player.getHealth() + mc.player.getAbsorptionAmount();
                        if (selfDmg >= selfHp) continue;
                    }
                    if (selfDmg > maxSelfDamage.getValue()) continue;

                    for (Player target : targets) {
                        int targetTicks = prediction.getValue() ? predictTicks.getValue() : 0;
                        AABB targetBox = predictedBox(target, targetTicks);

                        float targetDmg = calculateAnchorDamage(target, targetBox, explosionVec, pos);

                        if (targetDmg < minDamage.getValue()) continue;
                        if (targetDmg / Math.max(1.0f, selfDmg) < damageRatio.getValue()) continue;

                        if (targetDmg > bestTargetDmg) {
                            bestTargetDmg = targetDmg;
                            bestSelfDmg = selfDmg;
                            bestPos = pos;
                            bestTarget = target;
                        }
                    }
                }
            }
        }

        if (bestPos != null && bestTarget != null) {
            return new TargetPos(bestTarget, bestPos, bestTargetDmg, bestSelfDmg);
        }
        return null;
    }

    private float calculateAnchorDamage(Player entity, AABB box, Vec3 explosionVec, BlockPos anchorPos) {
        return AutoCrystalDamage.calculate(
                mc.level,
                entity,
                box,
                explosionVec,
                null,
                false,
                true,
                Set.of(anchorPos)
        ) * 0.833f;
    }

    private boolean isBlockedByEntities(BlockPos pos) {
        AABB box = new AABB(pos);
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, box, Entity::isAlive)) {
            if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) continue;
            if (entity instanceof EndCrystal && breakCrystal.getValue()) continue;

            if (entity.getBoundingBox().intersects(box)) {
                return true;
            }
        }
        return false;
    }

    private AABB predictedBox(Player player, int ticks) {
        if (player == null) return null;
        if (!prediction.getValue() || ticks <= 0) {
            return player.getBoundingBox();
        }
        int clamped = Math.max(0, Math.min(10, ticks));
        AABB box = CrystalPrediction.predict(mc.level, player, clamped, PREDICTION_SETTINGS);
        return box != null ? box : player.getBoundingBox();
    }

    private void executeWithRotation(Vec3 aim, Runnable action) {
        if (action == null) return;
        AntiCheatModule.RotateMode mode = resolveRotateMode();
        if (aim == null || mode == AntiCheatModule.RotateMode.NONE || Booger.rotationManager == null) {
            action.run();
            return;
        }

        if (mode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(aim), 750, action);
            return;
        }

        Booger.rotationManager.silent(Angles.pos(aim), action, mode);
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

    private boolean isMining(BlockPos pos) {
        return pos != null && (pos.equals(SpeedMineModule.getBreakPos()) || pos.equals(SpeedMineModule.secondPos));
    }

    private boolean hasItem(net.minecraft.world.item.Item item) {
        if (mc.player == null) return false;
        if (mc.player.getMainHandItem().is(item) || mc.player.getOffhandItem().is(item)) return true;
        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (mode == AntiCheatModule.SwitchMode.NONE) return false;
        int limit = mode == AntiCheatModule.SwitchMode.INVENTORY ? 36 : 9;
        for (int i = 0; i < limit; i++) {
            if (mc.player.getInventory().getItem(i).is(item)) return true;
        }
        return false;
    }

    private List<Player> getTargetSnapshots() {
        List<Player> list = new ArrayList<>();
        double rangeSqr = targetRange.getValue() * targetRange.getValue();
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            if (ignoreNakeds.getValue() && isNaked(p)) continue;
            if (mc.player.distanceToSqr(p) <= rangeSqr) {
                list.add(p);
            }
        }
        return list;
    }

    private boolean isNaked(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack armor = player.getItemBySlot(slot);
            if (!armor.isEmpty()) return false;
        }
        return true;
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        RotateMode c = rotateMode.getValue();
        if (c == RotateMode.DEFAULT) return AntiCheatModule.RotateMode.NONE;
        return switch (c) {
            case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
            case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
            case C06 -> AntiCheatModule.RotateMode.C06;
            case NONE, DEFAULT -> AntiCheatModule.RotateMode.NONE;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode c = switchMode.getValue();
        if (c == SwitchMode.DEFAULT) return AntiCheatModule.SwitchMode.NONE;
        return switch (c) {
            case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
            case SILENT -> AntiCheatModule.SwitchMode.SILENT;
            case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
            case NONE, DEFAULT -> AntiCheatModule.SwitchMode.NONE;
        };
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue() || currentTarget == null || currentTarget.pos() == null) return;
        BlockPos pos = currentTarget.pos();
        AABB renderBox = new AABB(pos);

        RenderUtil.drawBoxFilled(event.getMatrix(), renderBox, fill.getValue());
        RenderUtil.drawBox(event.getMatrix(), renderBox, box.getValue(), 1.0f);

        if (renderDamage.getValue() && currentTarget.targetDamage() > 0) {
            RenderUtil.drawText3D(
                    Vec3.atCenterOf(pos),
                    DF.format(currentTarget.targetDamage()),
                    1.0f,
                    7.0f,
                    0xFFFFFFFF,
                    true
            );
        }
    }

    private record TargetPos(Player target, BlockPos pos, double targetDamage, double selfDamage) {}
}
