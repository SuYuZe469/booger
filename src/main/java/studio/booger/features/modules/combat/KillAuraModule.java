package studio.booger.features.modules.combat;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.EnchantmentUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

@Oa7hInclude
public class KillAuraModule extends Module {
    public static final int ROTATION_PRIORITY = 600;

    private final Setting<Float> delay = num("Delay", 1.0f, 0f, 1f);
    private final Setting<Float> range = num("Range", 4.7f, 1f, 6f);
    private final Setting<Boolean> onlyWeapon = bool("OnlyWeapon", true);
    private final Setting<Boolean> sync = bool("MovementSync", false);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.NONE);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.NONE);

    public final Setting<Boolean> targetPlayers = bool("Players", true);
    public final Setting<Boolean> targetHostiles = bool("Hostiles", true);
    public final Setting<Boolean> targetAnimals = bool("Animals", false);
    public final Setting<Boolean> targetNeutral = bool("Neutral", false);
    public final Setting<Boolean> targetInvisibles = bool("Invisibles", true);

    private final Timer attackTimer = new Timer();

    public KillAuraModule() {
        super("KillAura", "Attacks nearby players and mobs with player priority.", Category.COMBAT);
    }


    @Override
    public void onDisable() {
        if (Booger.rotationManager != null) {
            Booger.rotationManager.cancel(this);
        }
        if (Booger.switchManager != null) {
            Booger.switchManager.revert();
        }
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (onlyWeapon.getValue() && !isWeapon(mc.player.getMainHandItem())) {
            return;
        }

        ItemStack weapon = getTargetWeapon();
        if (weapon.isEmpty()) return;

        if (isOnCooldown(weapon)) return;

        LivingEntity target = findTarget();
        if (target == null) return;

        Angles angles = Angles.entity(target);

        Runnable attackAction = () -> {
            AntiCheatModule.SwitchMode mode = resolveSwitchMode();
            if (Booger.switchManager != null) {

                boolean switched = Booger.switchManager.switchTo(this::isWeapon, mode);
                if (switched) {
                    try {
                        attack(target);
                    } finally {
                        Booger.switchManager.revert();
                    }
                } else {
                    attack(target);
                }
            } else {
                attack(target);
            }
        };

        RotateMode activeRotate = resolveRotateMode();
        if (activeRotate == RotateMode.NONE) {
            attackAction.run();
        } else if (activeRotate == RotateMode.C06) {
            Booger.rotationManager.rotateC06(angles, ROTATION_PRIORITY, attackAction);
        } else {
            if (sync.getValue()) {
                Booger.rotationManager.sync(
                        angles,
                        ROTATION_PRIORITY,
                        attackAction,
                        activeRotate.toClientMode(),
                        this,
                        () -> isEnabled() && isValidTarget(target)
                );
            } else {
                Booger.rotationManager.motion(angles, ROTATION_PRIORITY, attackAction);
            }
        }
    }

    private void attack(Entity entity) {
        mc.gameMode.attack(mc.player, entity);
        swing(InteractionHand.MAIN_HAND);
        attackTimer.reset();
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

    private boolean isOnCooldown(ItemStack weapon) {
        double cooldownMs = getWeaponCooldownMs(weapon);
        return !attackTimer.passedMs((long) (cooldownMs * delay.getValue()));
    }

    private ItemStack getTargetWeapon() {
        if (onlyWeapon.getValue()) {
            ItemStack held = mc.player.getMainHandItem();
            return isWeapon(held) ? held : ItemStack.EMPTY;
        }

        SwitchMode mode = switchMode.getValue();
        int searchRange = (mode == SwitchMode.INVENTORY) ? 36 : 9;

        ItemStack bestWeapon = ItemStack.EMPTY;
        double highestDmg = -1.0;

        ItemStack held = mc.player.getMainHandItem();
        if (isWeapon(held)) {
            bestWeapon = held;
            highestDmg = getWeaponDamage(held);
        }

        for (int i = 0; i < searchRange; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (isWeapon(stack)) {
                double dmg = getWeaponDamage(stack);
                if (dmg > highestDmg) {
                    highestDmg = dmg;
                    bestWeapon = stack;
                }
            }
        }
        return bestWeapon;
    }

    private boolean isWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stack.getItem().getDescriptionId().toLowerCase();
        return name.contains("sword")
                || name.contains("axe")
                || name.contains("spear")
                || name.contains("mace")
                || name.contains("trident")
                || stack.is(ItemTags.SWORDS)
                || stack.is(ItemTags.AXES);
    }

    private double getWeaponDamage(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 1.0;
        String name = stack.getItem().getDescriptionId().toLowerCase();
        double baseDmg = 1.0;
        if (name.contains("sword")) {
            if (name.contains("netherite")) baseDmg = 8.0;
            else if (name.contains("diamond")) baseDmg = 7.0;
            else if (name.contains("iron")) baseDmg = 6.0;
            else if (name.contains("stone")) baseDmg = 5.0;
            else baseDmg = 4.0;
        } else if (name.contains("axe")) {
            if (name.contains("netherite") || name.contains("diamond")) baseDmg = 10.0;
            else baseDmg = 9.0;
        } else if (name.contains("mace")) {
            baseDmg = 6.0;
        } else if (name.contains("trident")) {
            baseDmg = 9.0;
        }

        int sharpLvl = EnchantmentUtil.getLevel(Enchantments.SHARPNESS, stack);
        if (sharpLvl > 0) {
            baseDmg += 0.5 * sharpLvl + 0.5;
        }
        return baseDmg;
    }

    private double getWeaponCooldownMs(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 250.0;
        String name = stack.getItem().getDescriptionId().toLowerCase();
        double baseSpeed = 4.0;

        if (name.contains("sword")) {
            baseSpeed = 1.6;
        } else if (name.contains("axe")) {
            if (name.contains("wooden") || name.contains("stone")) {
                baseSpeed = 0.8;
            } else {
                baseSpeed = 1.0;
            }
        } else if (name.contains("mace")) {
            baseSpeed = 0.6;
        } else if (name.contains("trident") || name.contains("spear")) {
            baseSpeed = 1.1;
        } else if (name.contains("hoe")) {
            if (name.contains("netherite") || name.contains("diamond")) baseSpeed = 4.0;
            else if (name.contains("iron")) baseSpeed = 3.0;
            else if (name.contains("stone")) baseSpeed = 2.0;
            else baseSpeed = 1.0;
        }

        if (mc.player != null) {
            if (mc.player.hasEffect(MobEffects.HASTE)) {
                int amp = mc.player.getEffect(MobEffects.HASTE).getAmplifier() + 1;
                baseSpeed *= (1.0 + 0.1 * amp);
            }
            if (mc.player.hasEffect(MobEffects.MINING_FATIGUE)) {
                int amp = mc.player.getEffect(MobEffects.MINING_FATIGUE).getAmplifier();
                baseSpeed *= Math.pow(0.3, amp + 1);
            }
        }

        return (1.0 / baseSpeed) * 1000.0;
    }

    private boolean hasWeaponInInventory() {
        for (int i = 0; i < 9; i++) {
            if (isWeapon(mc.player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }

    private LivingEntity findTarget() {
        LivingEntity bestPlayer = null;
        float minPlayerDist = range.getValue();

        LivingEntity bestMob = null;
        float minMobDist = range.getValue();

        float maxRange = range.getValue();

        for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class,
                mc.player.getBoundingBox().inflate(maxRange), Entity::isAlive)) {

            if (entity == mc.player || !isValidTarget(entity)) continue;

            float dist = entity.distanceTo(mc.player);
            if (dist > maxRange) continue;

            if (entity instanceof Player) {
                if (dist < minPlayerDist) {
                    minPlayerDist = dist;
                    bestPlayer = entity;
                }
            } else {
                if (dist < minMobDist) {
                    minMobDist = dist;
                    bestMob = entity;
                }
            }
        }

        return bestPlayer != null ? bestPlayer : bestMob;
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == null || entity == mc.player || !entity.isAlive()) return false;
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (!targetInvisibles.getValue() && entity.isInvisible()) return false;

        if (entity instanceof Player player) {
            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) return false;
            return targetPlayers.getValue();
        } else if (entity instanceof Monster) {
            return targetHostiles.getValue();
        } else if (entity instanceof Animal || entity instanceof AmbientCreature
                || entity.getType() == EntityType.SQUID || entity.getType() == EntityType.GLOW_SQUID) {
            return targetAnimals.getValue();
        } else if (entity instanceof NeutralMob) {
            return targetNeutral.getValue();
        }
        return false;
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
