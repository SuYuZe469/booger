package studio.booger.util;

import studio.booger.Booger;
import studio.booger.util.traits.Util;
import studio.booger.features.modules.render.PlaceRenderModule;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import mixin.render.AccessorClientLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BeaconBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SmithingTableBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

public class InteractionUtil implements Util {
    private static final double HELPER_PLACE_REACH = 6.0;

    public static boolean canBreak(BlockPos blockPos, BlockState state) {
        if (!mc.player.isCreative() && state.getDestroySpeed(mc.level, blockPos) < 0) return false;
        return state.getShape(mc.level, blockPos) != Shapes.empty();
    }

    public static boolean isPlaceable(BlockPos pos, boolean entityCheck) {
        if (!mc.level.getBlockState(pos).canBeReplaced()) return false;
        for (Entity e : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), e -> !(e instanceof ThrownExperienceBottle || e instanceof ItemEntity || e instanceof ExperienceOrb))) {
            if (e instanceof Player) return false;
            return !entityCheck;
        }
        return true;
    }

    public static boolean breakBlock(BlockPos pos) {
        if (!canBreak(pos, mc.level.getBlockState(pos))) return false;
        BlockPos bp = pos instanceof BlockPos.MutableBlockPos ? new BlockPos(pos) : pos;

        mc.getConnection().send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, bp, Direction.UP));
        mc.getConnection().send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, bp, Direction.UP));

        swing(InteractionHand.MAIN_HAND);

        return true;
    }

    public static void useItem(BlockPos pos) {
        useItem(pos, InteractionHand.MAIN_HAND);
    }

    public static void useItem(BlockPos pos, InteractionHand hand) {
        if (mc.level == null || mc.player == null || mc.gameMode == null) return;
        Direction direction = mc.hitResult != null ? ((BlockHitResult) mc.hitResult).getDirection() : Direction.DOWN;
        InteractionResult result = mc.gameMode.useItemOn(mc.player, hand, new BlockHitResult(
                Vec3.atCenterOf(pos), direction, pos, false
        ));
        if (result instanceof InteractionResult.Success success && success.swingSource() != InteractionResult.SwingSource.NONE) {
            swing(hand);
        }
    }

    public static boolean place(BlockPos pos, boolean airPlace) {
        return place(pos, airPlace, InteractionHand.MAIN_HAND);
    }

    public static boolean place(BlockPos pos, boolean airPlace, InteractionHand hand) {
        return place(pos, airPlace, hand, false);
    }

    public static boolean place(BlockPos pos, boolean airPlace, InteractionHand hand, boolean packet) {
        return place(pos, airPlace, hand, packet, null);
    }

    public static boolean place(BlockPos pos, boolean airPlace, InteractionHand hand,
                                boolean packet, Direction forcedSide) {
        if (mc.level == null || mc.player == null || mc.gameMode == null) return false;
        if (!isPlaceable(pos, false)) return false;
        return placeSingle(pos, airPlace, hand, packet, forcedSide, false, false);
    }

    public static boolean placeInSelf(BlockPos pos, InteractionHand hand, boolean packet, Direction forcedSide) {
        if (mc.level == null || mc.player == null || mc.gameMode == null) return false;
        if (!isPlaceableInSelf(pos)) return false;
        return placeSingle(pos, false, hand, packet, forcedSide, true, false);
    }

    public static boolean placeIgnoringEntities(BlockPos pos, InteractionHand hand, boolean packet,
                                                Direction forcedSide) {
        return placeIgnoringEntities(pos, hand, packet, forcedSide, false);
    }

    public static boolean placeIgnoringEntities(BlockPos pos, InteractionHand hand, boolean packet,
                                                Direction forcedSide, boolean allowOccupiedTarget) {
        if (mc.level == null || mc.player == null || mc.gameMode == null) return false;
        BlockState targetState = mc.level.getBlockState(pos);
        if (!targetState.canBeReplaced() && (!allowOccupiedTarget || !targetState.is(Blocks.COBWEB))) return false;
        return placeSingle(pos, false, hand, packet, forcedSide, false, true, allowOccupiedTarget);
    }

    private static boolean placeSingle(BlockPos pos, boolean airPlace, InteractionHand hand,
                                       boolean packet, Direction forcedSide, boolean allowLocalPlayer,
                                       boolean ignoreEntities) {
        return placeSingle(pos, airPlace, hand, packet, forcedSide, allowLocalPlayer, ignoreEntities, false);
    }

    private static boolean placeSingle(BlockPos pos, boolean airPlace, InteractionHand hand,
                                       boolean packet, Direction forcedSide, boolean allowLocalPlayer,
                                       boolean ignoreEntities, boolean allowOccupiedTarget) {
        if (mc.level == null || mc.player == null || mc.gameMode == null) return false;
        if (!allowOccupiedTarget) {
            boolean placeable = ignoreEntities
                    ? mc.level.getBlockState(pos).canBeReplaced()
                    : allowLocalPlayer ? isPlaceableInSelf(pos) : isPlaceable(pos, false);
            if (!placeable) return false;
        }
        Direction direction = forcedSide == null
                ? calcSide(pos)
                : getPlaceSide(pos, forcedSide, HELPER_PLACE_REACH);

        if (forcedSide != null && direction == null) return false;
        if (direction == null) {
            if (airPlace)
                direction = mc.hitResult != null ? ((BlockHitResult) mc.hitResult).getDirection() : Direction.DOWN;
            else return false;
        }
        BlockPos bp = airPlace ? pos : pos.relative(direction);
        BlockHitResult hitResult = new BlockHitResult(
                airPlace ? Vec3.atCenterOf(pos) : Vec3.atCenterOf(bp).relative(direction.getOpposite(), 0.5),
                airPlace ? direction : direction.getOpposite(), bp, false
        );

        boolean spoofSneak = !airPlace
                && isInteractive(mc.level.getBlockState(bp))
                && !mc.player.isShiftKeyDown();
        Input originalInput = spoofSneak ? mc.player.input.keyPresses : null;
        if (spoofSneak) setSpoofedSneak(originalInput);

        try {
            if (packet && mc.level instanceof ClientLevel clientLevel) {
                BlockStatePredictionHandler prediction = ((AccessorClientLevel) clientLevel).booger$getBlockStatePredictionHandler();
                try (BlockStatePredictionHandler ignored = prediction.startPredicting()) {
                    mc.player.connection.send(new ServerboundUseItemOnPacket(hand, hitResult, prediction.currentSequence()));
                }
                swing(hand);
                PlaceRenderModule.notifyPlaced(pos);
                return true;
            }

            InteractionResult result = mc.gameMode.useItemOn(mc.player, hand, hitResult);
            if (result instanceof InteractionResult.Success success && success.swingSource() != InteractionResult.SwingSource.NONE) {
                swing(hand);
            }
            PlaceRenderModule.notifyPlaced(pos);
            return true;
        } finally {
            if (spoofSneak) restoreInput(originalInput);
        }
    }

    private static boolean isPlaceableInSelf(BlockPos pos) {
        if (!mc.level.getBlockState(pos).canBeReplaced()) return false;
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos),
                entity -> !(entity instanceof ThrownExperienceBottle || entity instanceof ItemEntity || entity instanceof ExperienceOrb))) {
            if (entity instanceof Player && entity != mc.player) return false;
        }
        return true;
    }

    public static BlockPos findHelperPosition(BlockPos target) {
        java.util.List<BlockPos> path = findHelperPath(target);
        return path.size() < 2 ? null : path.get(0);
    }

    public static java.util.List<BlockPos> findHelperPath(BlockPos target) {
        if (target == null) return java.util.List.of();
        int limit = 4;
        java.util.List<PlacementStep> steps = new java.util.ArrayList<>();
        if (!findHelperChain(target.immutable(), limit, new java.util.HashSet<>(), steps)
                || steps.isEmpty()) {
            return java.util.List.of();
        }
        return steps.stream().map(PlacementStep::pos).toList();
    }

    private static boolean findHelperChain(BlockPos pos, int remaining, java.util.Set<BlockPos> visited,
                                           java.util.List<PlacementStep> result) {
        if (!isPlaceable(pos, true) || !visited.add(pos)) return false;

        Direction direct = getPlaceSide(pos, HELPER_PLACE_REACH);
        if (direct != null) {
            result.add(new PlacementStep(pos, direct));
            return true;
        }
        if (remaining <= 0) {
            visited.remove(pos);
            return false;
        }

        Direction[] order = {Direction.DOWN, Direction.NORTH, Direction.SOUTH,
                Direction.WEST, Direction.EAST, Direction.UP};
        for (Direction direction : order) {
            BlockPos helper = pos.relative(direction);
            if (!isPlaceable(helper, true) || visited.contains(helper)) continue;
            java.util.List<PlacementStep> helperPath = new java.util.ArrayList<>();
            if (!findHelperChain(helper, remaining - 1, new java.util.HashSet<>(visited), helperPath)) continue;
            result.addAll(helperPath);
            result.add(new PlacementStep(pos, direction));
            return true;
        }
        visited.remove(pos);
        return false;
    }

    private static boolean isSolidSupport(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return !state.isAir() && !state.canBeReplaced()
                && state.getFluidState().isEmpty()
                && !state.getCollisionShape(mc.level, pos).isEmpty();
    }

    private record PlacementStep(BlockPos pos, Direction supportSide) {
    }

    public static Direction getPlaceSide(BlockPos pos, double reach) {
        if (mc.level == null || mc.player == null) return null;
        Direction normal = findClosestPlaceSide(pos, reach, false);
        return normal != null ? normal : findClosestPlaceSide(pos, reach, true);
    }

    public static Direction getPlaceSide(BlockPos pos, Direction preferredSide, double reach) {
        if (preferredSide == null) return getPlaceSide(pos, reach);
        if (!isValidPlaceSide(pos, preferredSide, reach)) return null;
        if (!isInteractive(mc.level.getBlockState(pos.relative(preferredSide)))) return preferredSide;

        Direction alternative = findClosestPlaceSide(pos, reach, false);
        return alternative != null ? alternative : preferredSide;
    }

    private static Direction findClosestPlaceSide(BlockPos pos, double reach, boolean interactive) {
        Direction best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            if (!isValidPlaceSide(pos, side, reach)) continue;
            if (isInteractive(mc.level.getBlockState(pos.relative(side))) != interactive) continue;
            Vec3 face = getPlaceHitVec(pos, side);
            double distance = mc.player.getEyePosition().distanceToSqr(face);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = side;
            }
        }
        return best;
    }

    private static boolean isValidPlaceSide(BlockPos pos, Direction side, double reach) {
        if (mc.level == null || mc.player == null || !isSolidSupport(pos.relative(side))) return false;
        Vec3 face = getPlaceHitVec(pos, side);
        return mc.player.getEyePosition().distanceToSqr(face) <= reach * reach;
    }

    public static Direction calcSide(BlockPos pos) {
        return getPlaceSide(pos, HELPER_PLACE_REACH);
    }

    public static Vec3 getPlaceHitVec(BlockPos pos, Direction side) {
        return Vec3.atCenterOf(pos.relative(side)).add(
                -side.getStepX() * 0.5,
                -side.getStepY() * 0.5,
                -side.getStepZ() * 0.5
        );
    }

    public static boolean isInteractive(BlockState state) {
        var block = state.getBlock();
        return block instanceof AbstractChestBlock
                || block instanceof ShulkerBoxBlock
                || block instanceof BarrelBlock
                || block instanceof CraftingTableBlock
                || block instanceof AbstractFurnaceBlock
                || block instanceof AnvilBlock
                || block instanceof EnchantingTableBlock
                || block instanceof BrewingStandBlock
                || block instanceof BeaconBlock
                || block instanceof HopperBlock
                || block instanceof DispenserBlock
                || block instanceof CrafterBlock
                || block instanceof GrindstoneBlock
                || block instanceof CartographyTableBlock
                || block instanceof LoomBlock
                || block instanceof SmithingTableBlock
                || block instanceof StonecutterBlock
                || block instanceof LecternBlock
                || block instanceof NoteBlock
                || block instanceof BedBlock
                || block instanceof ButtonBlock
                || block instanceof LeverBlock
                || block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock
                || block instanceof ChiseledBookShelfBlock
                || block instanceof BaseEntityBlock;
    }

    private static void setSpoofedSneak(Input original) {
        Input spoofed = new Input(original.forward(), original.backward(), original.left(), original.right(),
                original.jump(), true, original.sprint());
        mc.player.connection.send(new ServerboundPlayerInputPacket(spoofed));
        mc.player.input.keyPresses = spoofed;
    }

    private static void restoreInput(Input original) {
        mc.player.connection.send(new ServerboundPlayerInputPacket(original));
        mc.player.input.keyPresses = original;
    }

    public static double getBlockBreakingSpeed(int slot, BlockPos pos) {
        return getBlockBreakingSpeed(slot, mc.level.getBlockState(pos));
    }

    public static double getBlockBreakingSpeed(int slot, BlockState block) {
        double speed = mc.player.getInventory().getNonEquipmentItems().get(slot).getDestroySpeed(block);

        if (speed > 1) {
            ItemStack tool = mc.player.getInventory().getItem(slot);

            int efficiency = EnchantmentUtil.getLevel(Enchantments.EFFICIENCY, tool);

            if (efficiency > 0 && !tool.isEmpty()) speed += efficiency * efficiency + 1;
        }

        if (MobEffectUtil.hasDigSpeed(mc.player)) {
            speed *= 1 + (MobEffectUtil.getDigSpeedAmplification(mc.player) + 1) * 0.2F;
        }

        if (mc.player.hasEffect(MobEffects.MINING_FATIGUE)) {
            float k = switch (mc.player.getEffect(MobEffects.MINING_FATIGUE).getAmplifier()) {
                case 0 -> 0.3F;
                case 1 -> 0.09F;
                case 2 -> 0.0027F;
                default -> 8.1E-4F;
            };

            speed *= k;
        }

        if (mc.player.isEyeInFluid(FluidTags.WATER) && EnchantmentUtil.has(Enchantments.AQUA_AFFINITY, EquipmentSlot.HEAD)) {
            speed /= 5.0F;
        }

        if (!mc.player.onGround()) {
            speed /= 5.0F;
        }

        float hardness = block.getDestroySpeed(null, null);
        if (hardness == -1) return 0;

        speed /= hardness / (!block.requiresCorrectToolForDrops() || mc.player.getInventory().getNonEquipmentItems().get(slot).isCorrectToolForDrops(block) ? 30 : 100);

        float ticks = (float) (Math.floor(1.0f / speed) + 1.0f);

        return (long) ((ticks / 20.0f) * 1000);
    }

    public static Direction right(Direction direction) {
        return switch (direction) {
            case EAST -> Direction.SOUTH;
            case SOUTH -> Direction.WEST;
            case WEST -> Direction.NORTH;
            case NORTH -> Direction.EAST;
            default -> throw new IllegalStateException("Unexpected value: " + direction);
        };
    }

    public static Direction left(Direction direction) {
        return switch (direction) {
            case EAST -> Direction.NORTH;
            case NORTH -> Direction.WEST;
            case WEST -> Direction.SOUTH;
            case SOUTH -> Direction.EAST;
            default -> throw new IllegalStateException("Unexpected value: " + direction);
        };
    }

    private static void swing(InteractionHand hand) {
        if (mc.player == null) return;
        AntiCheatModule.SwingMode mode = getActiveSwingMode();
        switch (mode) {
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

    private static AntiCheatModule.SwingMode getActiveSwingMode() {
        if (mc.player == null) return AntiCheatModule.SwingMode.AUTO;
        try {
            StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
            for (StackTraceElement element : stackTrace) {
                String className = element.getClassName();
                if (className.indexOf('.') < 0) continue;

                Class<?> clazz;
                try {
                    clazz = Class.forName(className, false, InteractionUtil.class.getClassLoader());
                } catch (Throwable ignored) {
                    continue;
                }

                if (studio.booger.features.modules.Module.class.isAssignableFrom(clazz)) {
                    studio.booger.features.modules.Module module = Booger.moduleManager.getModuleByClass(
                            (Class<? extends studio.booger.features.modules.Module>) clazz);

                    if (module != null && module.isEnabled()) {
                        for (java.lang.reflect.Field field : clazz.getDeclaredFields()) {
                            field.setAccessible(true);
                            Object obj = field.get(module);
                            if (obj instanceof Setting) {
                                Setting<?> setting = (Setting<?>) obj;
                                if (setting.getValue() instanceof Enum<?>) {
                                    String enumName = ((Enum<?>) setting.getValue()).name();
                                    for (AntiCheatModule.SwingMode sm : AntiCheatModule.SwingMode.values()) {
                                        if (sm.name().equalsIgnoreCase(enumName)) {
                                            return sm;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return AntiCheatModule.globalSwingMode();
    }
}
