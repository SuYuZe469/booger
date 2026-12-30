package studio.booger.features.modules.combat.AutoCrystal;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Set;

public final class AutoCrystalDamage {
    public static final float BLAST_PROOF_RESISTANCE = 600.0f;
    public static final float POWER = 6.0f;
    public static final double RADIUS = POWER * 2.0;

    private AutoCrystalDamage() {}

    public static BlockPos getFirstCollision(Level level, Vec3 start, Vec3 end, BlockPos assumedObsidian) {
        if (level == null || start == null || end == null) return null;

        BlockHitResult result = BlockGetter.traverseBlocks(start, end, level, (getter, pos) -> {
            BlockPos immutablePos = pos.immutable();
            BlockState state = assumedObsidian != null && assumedObsidian.equals(immutablePos)
                    ? Blocks.OBSIDIAN.defaultBlockState() : getter.getBlockState(immutablePos);
            VoxelShape shape = state.getCollisionShape(getter, immutablePos);
            if (shape.isEmpty()) return null;
            return shape.clip(start, end, immutablePos);
        }, ignored -> null);

        return (result != null && result.getType() != HitResult.Type.MISS) ? result.getBlockPos().immutable() : null;
    }

    public static float calculateNoResistance(Level level, LivingEntity target, AABB predictedBox,
                                              Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable) {
        return calculateInternal(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable,
                false, null, false,
                assumedObsidian == null ? Set.of() : Set.of(assumedObsidian), true);
    }

    public static float calculate(Level level, LivingEntity target, AABB predictedBox,
                                  Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable) {
        return calculate(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable, true,
                assumedObsidian == null ? Set.of() : Set.of(assumedObsidian));
    }

    public static float calculate(Level level, LivingEntity target, AABB predictedBox,
                                  Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable,
                                  boolean truncate) {
        return calculate(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable,
                truncate, null, false,
                assumedObsidian == null ? Set.of() : Set.of(assumedObsidian));
    }

    public static float calculate(Level level, LivingEntity target, AABB predictedBox,
                                  Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable,
                                  boolean truncate, Set<BlockPos> minedPositions) {
        return calculate(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable,
                truncate, minedPositions, false,
                assumedObsidian == null ? Set.of() : Set.of(assumedObsidian));
    }

    public static float calculate(Level level, LivingEntity target, AABB predictedBox,
                                  Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable,
                                  boolean truncate, Set<BlockPos> minedPositions, boolean terrain) {
        return calculate(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable,
                truncate, minedPositions, terrain,
                assumedObsidian == null ? Set.of() : Set.of(assumedObsidian));
    }

    public static float calculate(Level level, LivingEntity target, AABB predictedBox,
                                  Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable,
                                  boolean truncate, Set<BlockPos> minedPositions, boolean terrain,
                                  Set<BlockPos> virtualBlocks) {
        return calculateInternal(level, target, predictedBox, explosion, assumedObsidian, ignoreBreakable,
                truncate, minedPositions, terrain, virtualBlocks, false);
    }

    private static float calculateInternal(Level level, LivingEntity target, AABB predictedBox,
                                           Vec3 explosion, BlockPos assumedObsidian, boolean ignoreBreakable,
                                           boolean truncate, Set<BlockPos> minedPositions, boolean terrain,
                                           Set<BlockPos> virtualBlocks, boolean ignoreResistance) {
        if (level == null || target == null || predictedBox == null || explosion == null) return 0.0f;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return 0.0f;
        Vec3 entityFeet = new Vec3(
                (predictedBox.minX + predictedBox.maxX) * 0.5,
                predictedBox.minY,
                (predictedBox.minZ + predictedBox.maxZ) * 0.5
        );

        double distanceSqr = explosion.distanceToSqr(entityFeet);
        if (distanceSqr > RADIUS * RADIUS) return 0.0f;
        double distance = Math.sqrt(distanceSqr);
        float exposure = exposure(level, explosion, predictedBox, assumedObsidian, ignoreBreakable,
                minedPositions, terrain, virtualBlocks);
        if (exposure <= 0.0f) return 0.0f;

        double impact = (1.0 - distance / RADIUS) * exposure;
        double raw = (impact * impact + impact) * 0.5 * 7.0 * RADIUS + 1.0;
        float damage = truncate ? (int) raw : (float) raw;

        return applyReductions(level.getDifficulty(), damage, target, ignoreResistance);
    }

    public static float calculateEntity(Level level, Entity target, Vec3 explosion,
                                        Set<BlockPos> minedPositions, boolean terrain) {
        if (level == null || target == null || explosion == null) return 0.0f;
        if (level.getDifficulty() == Difficulty.PEACEFUL) return 0.0f;

        Vec3 entityFeet = target.position();
        double distanceSqr = explosion.distanceToSqr(entityFeet);
        if (distanceSqr > RADIUS * RADIUS) return 0.0f;
        double distance = Math.sqrt(distanceSqr);

        float exposure = exposure(level, explosion, target.getBoundingBox(), null, false, minedPositions, terrain, Set.of());
        if (exposure <= 0.0f) return 0.0f;

        double impact = (1.0 - distance / RADIUS) * exposure;
        double raw = (impact * impact + impact) * 0.5 * 7.0 * RADIUS + 1.0;
        return Math.max(0.0f, (int) raw);
    }
    private static float exposure(Level level, Vec3 explosion, AABB box, BlockPos assumedObsidian,
                                  boolean ignoreBreakable, Set<BlockPos> minedPositions, boolean terrain,
                                  Set<BlockPos> virtualBlocks) {
        double d = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double e = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double f = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        double g = (1.0 - Math.floor(1.0 / d) * d) / 2.0;
        double h = (1.0 - Math.floor(1.0 / f) * f) / 2.0;

        if (d < 0.0 || e < 0.0 || f < 0.0) return 0.0f;

        int visible = 0;
        int total = 0;

        for (double k = 0.0; k <= 1.0; k += d) {
            for (double l = 0.0; l <= 1.0; l += e) {
                for (double m = 0.0; m <= 1.0; m += f) {
                    double x = Mth.lerp(k, box.minX, box.maxX) + g;

                    double y = Mth.lerp(l, box.minY + 0.01, box.maxY);
                    double z = Mth.lerp(m, box.minZ, box.maxZ) + h;

                    Vec3 rayPoint = new Vec3(x, y, z);
                    if (raycastVisible(level, rayPoint, explosion, assumedObsidian, ignoreBreakable, minedPositions, terrain, virtualBlocks)) {
                        visible++;
                    }
                    total++;
                }
            }
        }

        return total == 0 ? 0.0f : (float) visible / (float) total;
    }
    private static boolean raycastVisible(Level level, Vec3 start, Vec3 end, BlockPos assumedObsidian,
                                          boolean ignoreBreakable, Set<BlockPos> minedPositions, boolean terrain,
                                          Set<BlockPos> virtualBlocks) {
        BlockHitResult result = BlockGetter.traverseBlocks(start, end, level, (getter, pos) -> {
            BlockPos immutablePos = pos.immutable();

            BlockState state = (virtualBlocks != null && virtualBlocks.contains(immutablePos))
                    || (assumedObsidian != null && assumedObsidian.equals(immutablePos))
                    ? Blocks.OBSIDIAN.defaultBlockState() : getter.getBlockState(immutablePos);
            VoxelShape shape = state.getCollisionShape(getter, immutablePos);
            if (shape.isEmpty()) return null;
            return shape.clip(start, end, immutablePos);
        }, ignored -> null);

        if (result == null || result.getType() == HitResult.Type.MISS) return true;
        BlockPos hit = result.getBlockPos();
        if (minedPositions != null && minedPositions.contains(hit)) return true;
        BlockState state = level.getBlockState(hit);
        if (terrain && state.getBlock().getExplosionResistance() < 35.0f) return true;
        return ignoreBreakable && state.getBlock().getExplosionResistance() < BLAST_PROOF_RESISTANCE;
    }
    private static float applyReductions(Difficulty difficulty, float damage, LivingEntity target, boolean ignoreResistance) {
        if (difficulty == Difficulty.PEACEFUL) return 0.0f;
        if (target instanceof Player) {
            if (difficulty == Difficulty.EASY) {
                damage = Math.min(damage * 0.5f + 1.0f, damage);
            } else if (difficulty == Difficulty.HARD) {
                damage = damage * 1.5f;
            }
        }
        float armor = target.getArmorValue();
        float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float i = 2.0f + toughness / 4.0f;
        float j = Mth.clamp(armor - damage / i, armor * 0.2f, 20.0f);
        damage *= (1.0f - j / 25.0f);
        if (!ignoreResistance) {
            MobEffectInstance resistance = target.getEffect(MobEffects.RESISTANCE);
            if (resistance != null) {
                int reduction = (resistance.getAmplifier() + 1) * 5;
                damage = Math.max(damage * (25 - reduction) / 25.0f, 0.0f);
                if (damage <= 0.0f) return 0.0f;
            }
        }
        int protection = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = target.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            for (var entry : stack.getEnchantments().entrySet()) {
                if (entry.getKey().is(Enchantments.BLAST_PROTECTION)) {
                    protection += entry.getIntValue() * 2;
                } else if (entry.getKey().is(Enchantments.PROTECTION)) {
                    protection += entry.getIntValue();
                }
            }
        }
        float clampedProtection = Mth.clamp((float) protection, 0.0f, 20.0f);
        damage *= (1.0f - clampedProtection / 25.0f);

        return Math.max(damage, 0.0f);
    }
}
