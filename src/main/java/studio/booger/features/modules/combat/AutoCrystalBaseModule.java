package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.AutoCrystal.AutoCrystalDamage;
import studio.booger.features.modules.player.SwitchEatModule;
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
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AutoCrystalBaseModule extends Module {

    public static final int ROTATION_PRIORITY = 600;

    public final Setting<Long> placeDelay = num("PlaceDelay", 100L, 0L, 1000L, 10L);
    public final Setting<Double> placeRange = num("PlaceRange", 5.0, 1.0, 6.0, 0.1);
    public final Setting<Double> targetRange = num("TargetRange", 12.0, 5.0, 15.0, 0.5);
    public final Setting<Double> minDamage = num("MinDamage", 8.0, 1.0, 36.0, 0.5);
    public final Setting<Double> maxSelfDamage = num("MaxSelfDamage", 36.0, 1.0, 36.0, 0.5);
    public final Setting<Boolean> eatPause = bool("EatPause", true);
    public final Setting<Boolean> support = bool("Support", true);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> boxColor = color("BoxColor", 99, 201, 219, 45);
    public final Setting<Color> outlineColor = color("OutlineColor", 98, 207, 216, 21);

    private final Timer placeTimer = new Timer();
    private final Timer calcTimer = new Timer();
    private BlockPos renderPos = null;
    private boolean rotationPending;
    private final Map<BlockPos, Long> placedBases = new ConcurrentHashMap<>();

    public AutoCrystalBaseModule() {
        super("AutoCrystalBase", "智能黑曜石底座铺设模块（防乱铺版）", Category.COMBAT);
    }

    @Override
    public void onDisable() {
        renderPos = null;
        rotationPending = false;
        placedBases.clear();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Subscribe
    public void onTick(TickEvent.Pre event) {
        if (nullCheck() || rotationPending) return;
        if (eatPause.getValue() && (mc.player.isUsingItem() || SwitchEatModule.isEating())) {
            renderPos = null;
            return;
        }
        long delayVal = Math.max(50L, placeDelay.getValue());
        if (!calcTimer.passedMs(delayVal)) return;
        calcTimer.reset();

        long now = System.currentTimeMillis();
        placedBases.entrySet().removeIf(entry -> now - entry.getValue() > 1000L);

        Player target = getNearestTarget();
        if (target == null) {
            renderPos = null;
            return;
        }
        if (hasExistingUsableBaseOrCrystal(target)) {
            renderPos = null;
            return;
        }

        BlockPos bestPos = null;
        float bestDamage = 0.0f;
        BlockPos center = BlockPos.containing(mc.player.getEyePosition());
        int radius = (int) Math.ceil(placeRange.getValue());
        double rangeSqr = placeRange.getValue() * placeRange.getValue();
        double targetDistLimitSqr = 6.0 * 6.0;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    double distToPlayerSqr = mc.player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distToPlayerSqr > rangeSqr) continue;
                    double distToTargetSqr = target.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                    if (distToTargetSqr > targetDistLimitSqr) continue;

                    if (isBaseBlock(pos) || placedBases.containsKey(pos)) continue;

                    if (!isReplaceable(pos) || !isReplaceable(pos.above()) || !isReplaceable(pos.above(2))) continue;

                    if (!noEntityBlocking(pos) || !noEntityBlocking(pos.above())) continue;

                    Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());
                    if (side == null) continue;

                    Vec3 crystalPos = new Vec3(pos.getX() + 0.5, pos.getY() + 1.01, pos.getZ() + 0.5);

                    float selfDamage = AutoCrystalDamage.calculate(mc.level, mc.player, mc.player.getBoundingBox(), crystalPos, pos, false);
                    if (selfDamage > maxSelfDamage.getValue()) continue;

                    float targetDamage = AutoCrystalDamage.calculateNoResistance(mc.level, target, target.getBoundingBox(), crystalPos, pos, false);
                    if (targetDamage < minDamage.getValue()) continue;

                    if (targetDamage > bestDamage) {
                        bestDamage = targetDamage;
                        bestPos = pos.immutable();
                    }
                }
            }
        }

        if (bestPos != null) {
            placeBase(bestPos);
        } else {
            renderPos = null;
        }
    }

    private boolean hasExistingUsableBaseOrCrystal(Player target) {

        AABB targetBox = target.getBoundingBox().inflate(6.0);
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, targetBox, Entity::isAlive)) {
            float crystalDamage = AutoCrystalDamage.calculateNoResistance(mc.level, target, target.getBoundingBox(), crystal.position(), null, false);
            if (crystalDamage >= minDamage.getValue()) {
                return true;
            }
        }

        BlockPos center = BlockPos.containing(mc.player.getEyePosition());
        int radius = (int) Math.ceil(placeRange.getValue());
        double rangeSqr = placeRange.getValue() * placeRange.getValue();
        double targetDistLimitSqr = 6.0 * 6.0;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);

                    if (mc.player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSqr) continue;

                    double distToTargetSqr = target.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                    if (distToTargetSqr > targetDistLimitSqr) continue;

                    if (!isBaseBlock(pos) && !placedBases.containsKey(pos)) continue;

                    BlockPos space1 = pos.above();
                    BlockPos space2 = pos.above(2);
                    if (!isReplaceable(space1) || !isReplaceable(space2)) continue;
                    if (!noEntityBlocking(space1) || !noEntityBlocking(space2)) continue;

                    Vec3 crystalPos = new Vec3(pos.getX() + 0.5, pos.getY() + 1.01, pos.getZ() + 0.5);
                    float targetDamage = AutoCrystalDamage.calculateNoResistance(mc.level, target, target.getBoundingBox(), crystalPos, null, false);

                    if (targetDamage >= minDamage.getValue()) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void placeBase(BlockPos pos) {
        Direction side = InteractionUtil.getPlaceSide(pos, placeRange.getValue());
        BlockPos supportPos = pos.below();
        Direction supportSide = InteractionUtil.getPlaceSide(supportPos, placeRange.getValue());

        if (side == null && support.getValue() && supportSide != null
                && !isBaseBlock(supportPos) && !placedBases.containsKey(supportPos)
                && isReplaceable(supportPos)
                && noEntityBlocking(supportPos)) {
            executePlace(supportPos, supportSide);
            return;
        }

        if (side != null) {
            executePlace(pos, side);
            renderPos = pos;
        } else {
            renderPos = null;
        }
    }

    private void executePlace(BlockPos pos, Direction side) {
        if (Booger.switchManager == null) return;

        AntiCheatModule.SwitchMode actualSwitchMode = resolveSwitchMode();
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(stack -> stack.is(Items.OBSIDIAN), actualSwitchMode, this);
        if (!lease.isUsable()) return;

        Runnable action = () -> {
            if (InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side)) {
                swing(InteractionHand.MAIN_HAND);
                placedBases.put(pos.immutable(), System.currentTimeMillis());
                placeTimer.reset();
            }
        };

        Vec3 hitVec = InteractionUtil.getPlaceHitVec(pos, side);
        executeWithRotation(hitVec, action);

        Booger.switchManager.revert(lease);
    }

    private void executeWithRotation(Vec3 aim, Runnable action) {
        if (action == null) return;
        AntiCheatModule.RotateMode mode = resolveRotateMode();

        if (aim == null || mode == AntiCheatModule.RotateMode.NONE || Booger.rotationManager == null) {
            action.run();
            return;
        }

        if (mode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(aim), ROTATION_PRIORITY, action);
            return;
        }

        rotationPending = true;
        Booger.rotationManager.sync(Angles.pos(aim), ROTATION_PRIORITY, () -> {
            try {
                action.run();
            } finally {
                rotationPending = false;
            }
        }, mode, this, this::isEnabled);
    }

    private boolean isBaseBlock(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        RotateMode configured = rotateMode.getValue();
        if (configured != RotateMode.DEFAULT) return configured.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.RotateMode.NONE : settings.rotateMode.getValue();
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode configured = switchMode.getValue();
        if (configured != SwitchMode.DEFAULT) return configured.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    private Player getNearestTarget() {
        Player closest = null;
        double closestDist = Double.MAX_VALUE;
        double targetRangeSqr = targetRange.getValue() * targetRange.getValue();

        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;

            double dist = mc.player.distanceToSqr(p);
            if (dist <= targetRangeSqr && dist < closestDist) {
                closestDist = dist;
                closest = p;
            }
        }
        return closest;
    }

    private boolean isReplaceable(BlockPos pos) {
        return mc.level.getBlockState(pos).canBeReplaced();
    }

    private boolean noEntityBlocking(BlockPos pos) {
        AABB box = new AABB(pos).deflate(0.01);
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, box, Entity::isAlive)) {
            if (entity instanceof ItemEntity || entity instanceof net.minecraft.world.entity.ExperienceOrb) continue;
            return false;
        }
        return true;
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue() || renderPos == null) return;
        AABB box = new AABB(renderPos);
        if (boxColor.getValue().getAlpha() > 0) {
            RenderUtil.drawBoxFilled(event.getMatrix(), box, boxColor.getValue());
        }
        if (outlineColor.getValue().getAlpha() > 0) {
            RenderUtil.drawBox(event.getMatrix(), box, outlineColor.getValue(), 1.5f);
        }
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

    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
