package studio.booger.features.modules.combat;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

@Oa7hInclude
public class SurroundModule extends Module {

    public static final int ROTATION_PRIORITY = 700;

    public final Setting<Boolean> center = bool("Center", false);
    public final Setting<Boolean> packetPlace = bool("PacketPlace", false);
    public final Setting<Boolean> breakCrystal = bool("BreakCrystal", true);
    public final Setting<DisableMode> disable = mode("Disable", DisableMode.JUMP);
    public final Setting<Long> timeout = num("Timeout", 0L, 0L, 500L);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);

    private final Timer timer = new Timer();
    private final Set<BlockPos> positions = new java.util.LinkedHashSet<>();
    private final Set<BlockPos> pendingRotations = new LinkedHashSet<>();
    private double startY;

    public SurroundModule() {
        super("Surround", "Places blocks around the player.", Category.COMBAT);
        startY = Double.NaN;
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? ROTATION_PRIORITY : 0;
    }

    @Override
    public void onEnable() {
        timer.reset();
        positions.clear();
        pendingRotations.clear();
        if (nullCheck()) return;
        startY = mc.player.getY();
        if (center.getValue()) {
            BlockPos blockPos = mc.player.blockPosition();
            mc.player.setPos(blockPos.getX() + 0.5, mc.player.getY(), blockPos.getZ() + 0.5);
        }
    }

    @Override
    public void onDisable() {
        positions.clear();
        pendingRotations.clear();
        startY = Double.NaN;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revert();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.gameMode == null) return;
        if (disable.getValue() == DisableMode.MOVE && !Double.isNaN(startY)
                && Math.abs(mc.player.getY() - startY) > 0.01) {
            disable();
            return;
        }
        if (disable.getValue() == DisableMode.JUMP && !Double.isNaN(startY)
                && mc.player.getY() > startY + 0.01) {
            disable();
            return;
        }
        if (timeout.getValue() > 0L && timer.passedMs(timeout.getValue())) {
            disable();
            return;
        }

        int slot = findBlockSlot();
        if (slot < 0) return;
        positions.clear();
        Set<BlockPos> occupied = getOccupiedPositions();
        for (BlockPos occupiedPos : occupied) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos target = occupiedPos.relative(direction);
                if (!occupied.contains(target) && isReplaceable(target)) {
                    positions.add(target);
                }
            }
        }

        if (positions.isEmpty()) {
            pendingRotations.clear();
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
            return;
        }

        for (BlockPos target : new ArrayList<>(positions)) {
            place(target);
        }
    }

    private void place(BlockPos target) {
        if (!pendingRotations.add(target)) return;
        BlockPos placeTarget = target;
        Direction support = findSupport(placeTarget);
        if (support == null) {
            placeTarget = InteractionUtil.findHelperPosition(target);
            if (placeTarget == null) {
                pendingRotations.remove(target);
                return;
            }
            support = findSupport(placeTarget);
            if (support == null) {
                pendingRotations.remove(target);
                return;
            }
        }
        Vec3 hit = placeTarget.relative(support).getCenter()
                .add(-support.getStepX() * 0.5, -support.getStepY() * 0.5, -support.getStepZ() * 0.5);
        BlockPos finalPlaceTarget = placeTarget;
        Direction finalSupport = support;
        Runnable action = new Runnable() {
            @Override
            public void run() {
                try {
                    placeNow(finalPlaceTarget, finalSupport);
                } finally {
                    pendingRotations.remove(target);
                }
            }
        };
        switch (resolveRotateMode()) {
            case C06 -> Booger.rotationManager.rotateC06(Angles.pos(hit), ROTATION_PRIORITY, action);
            case SMOOTH, ONTICK -> Booger.rotationManager.sync(Angles.pos(hit), ROTATION_PRIORITY, action,
                    resolveRotateMode().toClientMode(), this,
                    new BooleanSupplier() {
                        @Override
                        public boolean getAsBoolean() {
                            return isReplaceable(finalPlaceTarget);
                        }
                    });
            case DEFAULT, NONE -> action.run();
        }
    }

    private void placeNow(BlockPos target, Direction support) {
        if (nullCheck() || !isReplaceable(target)) return;

        if (breakCrystal.getValue()) {
            clearCrystalAt(target);
        }

        AntiCheatModule.SwitchMode mode = resolveSwitchMode();
        if (Booger.switchManager == null || !Booger.switchManager.switchTo(new Predicate<ItemStack>() {
            @Override
            public boolean test(ItemStack stack) {
                return isAllowedBlock(stack);
            }
        }, mode)) return;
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
        return InteractionUtil.getPlaceSide(target, 6.0);
    }

    private boolean isReplaceable(BlockPos pos) {
        return mc.level.getBlockState(pos).canBeReplaced();
    }

    private int findBlockSlot() {
        for (int slot = 0; slot < 36; slot++) {
            if (isAllowedBlock(mc.player.getInventory().getItem(slot))) return slot;
        }
        return -1;
    }

    private Set<BlockPos> getOccupiedPositions() {
        Set<BlockPos> occupied = new LinkedHashSet<>();
        var box = mc.player.getBoundingBox();
        int minX = (int) Math.floor(box.minX + 1.0E-4);
        int maxX = (int) Math.floor(box.maxX - 1.0E-4);
        int minZ = (int) Math.floor(box.minZ + 1.0E-4);
        int maxZ = (int) Math.floor(box.maxZ - 1.0E-4);
        int y = mc.player.blockPosition().getY();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                occupied.add(new BlockPos(x, y, z));
            }
        }
        if (occupied.isEmpty()) occupied.add(mc.player.blockPosition());
        return occupied;
    }

    private boolean isAllowedBlock(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof BlockItem item)) return false;
        return item.getBlock() == Blocks.OBSIDIAN
                || item.getBlock() == Blocks.CRYING_OBSIDIAN
                || item.getBlock() == Blocks.ENDER_CHEST
                || item.getBlock() == Blocks.TRIAL_SPAWNER
                || item.getBlock() == Blocks.REINFORCED_DEEPSLATE
                || item.getBlock() == Blocks.BEDROCK;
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

    public enum DisableMode { NONE, MOVE, JUMP }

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

    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
