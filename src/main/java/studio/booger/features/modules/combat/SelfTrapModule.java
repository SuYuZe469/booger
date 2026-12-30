package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public class SelfTrapModule extends Module {

    public static final int ROTATION_PRIORITY = 750;
    public static SelfTrapModule INSTANCE;

    public final Setting<Boolean> head = bool("Head", true);
    public final Setting<Boolean> chest = bool("Chest", true);
    public final Setting<Boolean> feet = bool("Feet", true);

    public final Setting<Boolean> center = bool("Center", true);
    public final Setting<Boolean> helper = bool("Helper", true);
    public final Setting<Boolean> breakCrystal = bool("BreakCrystal", true);

    public final Setting<Double> range = num("Range", 5.0, 2.0, 6.0, 0.1);
    public final Setting<Double> delay = num("Delay", 50.0, 0.0, 500.0, 10.0);
    public final Setting<Integer> blocksPerTick = num("BPT", 4, 1, 10);
    public final Setting<Boolean> packetPlace = bool("PacketPlace", true);
    public final Setting<Boolean> autoDisable = bool("AutoDisable", true);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.PACKET);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> fillColor = color("FillColor", new Color(0, 150, 255, 60));
    public final Setting<Color> outlineColor = color("OutlineColor", new Color(0, 180, 255, 200));

    private final Timer placeTimer = new Timer();
    private final Set<BlockPos> renderBlocks = new LinkedHashSet<>();
    private final Set<BlockPos> pendingRotations = new LinkedHashSet<>();

    public SelfTrapModule() {
        super("SelfTrap", "Encases you in obsidian using real helper placements and auto-center.", Category.COMBAT);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        renderBlocks.clear();
        pendingRotations.clear();
        placeTimer.reset();

        if (nullCheck()) return;

        if (center.getValue()) {
            BlockPos blockPos = mc.player.blockPosition();
            mc.player.setPos(blockPos.getX() + 0.5, mc.player.getY(), blockPos.getZ() + 0.5);
        }
    }

    @Override
    public void onDisable() {
        renderBlocks.clear();
        pendingRotations.clear();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revert();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.gameMode == null) return;
        if (!placeTimer.passedMs(delay.getValue().longValue())) return;

        BlockPos playerPos = mc.player.blockPosition();
        List<BlockPos> targets = getTrapTargets(playerPos);

        if (targets.isEmpty()) {
            if (autoDisable.getValue()) {
                disable();
            }
            return;
        }

        renderBlocks.clear();
        renderBlocks.addAll(targets);

        int placed = 0;
        for (BlockPos target : targets) {
            if (placed >= blocksPerTick.getValue()) break;
            if (place(target)) {
                placed++;
            }
        }

        if (placed > 0) {
            placeTimer.reset();
        }
    }

    private List<BlockPos> getTrapTargets(BlockPos playerPos) {
        List<BlockPos> list = new ArrayList<>();

        if (feet.getValue()) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos pos = playerPos.relative(dir);
                if (isReplaceable(pos)) list.add(pos);
            }
        }

        if (chest.getValue()) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos pos = playerPos.above().relative(dir);
                if (isReplaceable(pos)) list.add(pos);
            }
        }

        if (head.getValue()) {
            BlockPos pos = playerPos.above(2);
            if (isReplaceable(pos)) list.add(pos);
        }

        return list;
    }

    private boolean place(BlockPos target) {
        if (!pendingRotations.add(target)) return false;

        BlockPos placeTarget = target;
        Direction support = findSupport(placeTarget);

        if (support == null) {
            if (!helper.getValue()) {
                pendingRotations.remove(target);
                return false;
            }
            placeTarget = InteractionUtil.findHelperPosition(target);
            if (placeTarget == null) {
                pendingRotations.remove(target);
                return false;
            }
            support = findSupport(placeTarget);
            if (support == null) {
                pendingRotations.remove(target);
                return false;
            }
        }

        Vec3 hit = placeTarget.relative(support).getCenter()
                .add(-support.getStepX() * 0.5, -support.getStepY() * 0.5, -support.getStepZ() * 0.5);

        BlockPos finalPlaceTarget = placeTarget;
        Direction finalSupport = support;

        Runnable action = () -> {
            try {
                placeNow(finalPlaceTarget, finalSupport);
            } finally {
                pendingRotations.remove(target);
            }
        };

        switch (resolveRotateMode()) {
            case C06 -> Booger.rotationManager.rotateC06(Angles.pos(hit), ROTATION_PRIORITY, action);
            case SMOOTH, ONTICK -> Booger.rotationManager.sync(Angles.pos(hit), ROTATION_PRIORITY, action,
                    resolveRotateMode().toClientMode(), this,
                    (BooleanSupplier) () -> isReplaceable(finalPlaceTarget));
            case DEFAULT, NONE -> action.run();
        }

        return true;
    }

    private void placeNow(BlockPos target, Direction support) {
        if (nullCheck() || !isReplaceable(target)) return;

        if (breakCrystal.getValue()) {
            clearCrystalAt(target);
        }

        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (Booger.switchManager == null || !Booger.switchManager.switchTo(
                (Predicate<ItemStack>) this::isAllowedBlock, mode)) return;

        try {
            if (InteractionUtil.place(target, false, InteractionHand.MAIN_HAND, packetPlace.getValue(), support)) {
                swing(InteractionHand.MAIN_HAND);
            }
        } finally {
            Booger.switchManager.revert();
        }
    }

    private void clearCrystalAt(BlockPos pos) {
        if (mc.level == null || mc.player == null) return;
        AABB box = new AABB(pos);
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, box, Entity::isAlive)) {
            mc.player.connection.send(ServerboundInteractPacket.createAttackPacket(crystal, mc.player.isShiftKeyDown()));
            swing(InteractionHand.MAIN_HAND);
        }
    }

    private Direction findSupport(BlockPos target) {
        return InteractionUtil.getPlaceSide(target, range.getValue());
    }

    private boolean isReplaceable(BlockPos pos) {
        if (mc.level == null) return false;
        return mc.level.getBlockState(pos).canBeReplaced();
    }

    private boolean isAllowedBlock(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof BlockItem item)) return false;
        return item.getBlock() == Blocks.OBSIDIAN
                || item.getBlock() == Blocks.CRYING_OBSIDIAN
                || item.getBlock() == Blocks.ENDER_CHEST
                || item.getBlock() == Blocks.REINFORCED_DEEPSLATE;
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

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue() || renderBlocks.isEmpty() || mc.level == null) return;
        for (BlockPos pos : renderBlocks) {
            AABB aabb = new AABB(pos);
            RenderUtil.drawBoxFilled(event.getMatrix(), aabb, fillColor.getValue());
            RenderUtil.drawBox(event.getMatrix(), aabb, outlineColor.getValue(), 1.5f);
        }
    }

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;
        private AntiCheatModule.RotateMode toClientMode() {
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

    public enum SwingMode { AUTO, MAIN, OFF, PACKET, NONE }
}
