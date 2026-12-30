package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.movement.AccelerationModule;
import studio.booger.features.settings.Setting;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

public class FollowerModule extends Module {

    public enum StepMode {
        SNAP,
        SMOOTH
    }

    public final Setting<Double> targetRange = num("TargetRange", 6.0, 1.0, 15.0, 0.5);
    public final Setting<StepMode> mode = mode("Mode", StepMode.SMOOTH);

    public final Setting<Boolean> useAccBoost = bool("UseAccBoost", true);

    public final Setting<Boolean> step = bool("Step", true);
    public final Setting<Float> stepHeight = num("StepHeight", 2.0f, 0.6f, 3.0f);

    public final Setting<Boolean> jumpSync = bool("JumpSync", true);
    public final Setting<Boolean> fallFlyingPause = bool("PauseElytra", true);
    public final Setting<Boolean> friends = bool("FollowFriends", false);

    private Player targetPlayer;
    private float prevStepHeight = 0.6f;
    private boolean stepModified = false;

    public FollowerModule() {
        super("Follower", "Tightly follows and overlaps with target when idle.", Category.MISC);
        stepHeight.setVisibility(v -> step.getValue());
        useAccBoost.setVisibility(v -> mode.getValue() == StepMode.SMOOTH);
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == MoveEvent.class ? 1_000 : 0;
    }

    @Override
    public void onEnable() {
        targetPlayer = null;
        if (nullCheck()) {
            prevStepHeight = 0.6f;
            return;
        }
        prevStepHeight = mc.player.maxUpStep();
        stepModified = false;
    }

    @Override
    public void onDisable() {
        targetPlayer = null;
        restoreStep();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.player.isSpectator()) {
            targetPlayer = null;
            restoreStep();
            return;
        }

        if (fallFlyingPause.getValue() && mc.player.isFallFlying()) {
            targetPlayer = null;
            restoreStep();
            return;
        }

        targetPlayer = findClosestEnemy();

        if (targetPlayer == null || isMovementInputActive()) {
            restoreStep();
            return;
        }

        double dy = targetPlayer.getY() - mc.player.getY();

        if (step.getValue()) {
            if (dy > 0.1 && mc.player.onGround()) {
                mc.player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(stepHeight.getValue());
                stepModified = true;
            } else if (stepModified) {
                restoreStep();
            }
        }

        if (jumpSync.getValue() && mc.player.onGround()) {
            boolean enemyJumping = !targetPlayer.onGround() && dy > 0.15;
            boolean enemyAbove = dy > 0.5;

            if (enemyJumping || enemyAbove) {
                mc.player.jumpFromGround();
            }
        }
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (nullCheck() || targetPlayer == null || event.isStop()) return;

        if (isMovementInputActive()) {
            return;
        }

        double dx = targetPlayer.getX() - mc.player.getX();
        double dz = targetPlayer.getZ() - mc.player.getZ();
        double horizontalDist = Math.hypot(dx, dz);

        if (horizontalDist <= 1.0E-4) {
            event.setX(0.0);
            event.setZ(0.0);
            mc.player.setDeltaMovement(0.0, mc.player.getDeltaMovement().y, 0.0);
            return;
        }

        double moveX = dx;
        double moveZ = dz;

        if (mode.getValue() == StepMode.SMOOTH) {
            double effectiveSpeed = resolveDynamicSpeed();
            if (horizontalDist > effectiveSpeed) {
                moveX = (dx / horizontalDist) * effectiveSpeed;
                moveZ = (dz / horizontalDist) * effectiveSpeed;
            }
        }

        event.setX(moveX);
        event.setZ(moveZ);

        Vec3 currentDelta = mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(moveX, currentDelta.y, moveZ);
    }

    private double resolveDynamicSpeed() {
        AccelerationModule acc = AccelerationModule.getInstance();
        if (acc != null && acc.isEnabled() && useAccBoost.getValue()) {
            return acc.getCurrentSpeed();
        }

        double base = 0.287;
        if (mc.player != null) {
            MobEffectInstance speedEffect = mc.player.getEffect(MobEffects.SPEED);
            if (speedEffect != null) {
                base *= 1.0 + 0.2 * (speedEffect.getAmplifier() + 1.0);
            }
            MobEffectInstance slownessEffect = mc.player.getEffect(MobEffects.SLOWNESS);
            if (slownessEffect != null) {
                base /= 1.0 + 0.2 * (slownessEffect.getAmplifier() + 1.0);
            }
        }
        return base;
    }

    private void restoreStep() {
        if (!stepModified || mc.player == null) return;
        var attr = mc.player.getAttribute(Attributes.STEP_HEIGHT);
        if (attr != null) {
            attr.setBaseValue(prevStepHeight);
        }
        stepModified = false;
    }

    private boolean isMovementInputActive() {
        if (mc.player == null || mc.player.input == null) return false;
        var keys = mc.player.input.keyPresses;
        return keys.forward() || keys.backward() || keys.left() || keys.right();
    }

    private Player findClosestEnemy() {
        if (mc.level == null) return null;
        double maxDistSq = targetRange.getValue() * targetRange.getValue();

        return mc.level.players().stream()
                .filter(p -> p != mc.player && p.isAlive() && !p.isSpectator())
                .filter(p -> friends.getValue() || Booger.friendManager == null || !Booger.friendManager.isFriend(p))
                .filter(p -> mc.player.distanceToSqr(p) <= maxDistSq)
                .min(Comparator.comparingDouble(p -> mc.player.distanceToSqr(p)))
                .orElse(null);
    }
}
