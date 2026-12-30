package studio.booger.features.modules.movement;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.FireworkShooterRotationEvent;
import studio.booger.features.modules.misc.FollowerModule;
import studio.booger.util.movement.FireworkFlightRotation;
import studio.booger.util.movement.FlightAscentReset;
import mixin.entity.AccessorFireworkRocketEntity;
import mixin.render.AccessorClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.combat.AutoSpearModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class ElytraFlyModule extends Module {
    private static ElytraFlyModule INSTANCE;

    public enum UpMode {
        Vanilla,
        Custom
    }

    public final Setting<Boolean> ncpControlRotation = bool("NCPControlRotation", true);
    public final Setting<Double> ncpHalfPitch = num("NCPHalfPitch", -45.0, -90.0, 90.0, 1.0);

    public final Setting<Boolean> fireworkRotation = bool("FireworkRotation", true);
    public final Setting<Boolean> fireworkRotationOnlyUp = bool("FireworkRotationOnlyUp", true);
    public final Setting<Boolean> firework = bool("Firework", true);
    public final Setting<Boolean> fireworkOnlyUp = bool("FireworkOnlyUp", true);
    public final Setting<Double> fireworkDelay = num("FireworkDelay", 200.0, 200.0, 10000.0, 50.0);

    public final Setting<UpMode> upMode = mode("UpMode", UpMode.Vanilla);
    public final Setting<Double> liftRate = num("LiftRate", 0.04, 0.005, 0.2, 0.005);
    public final Setting<Double> upMultiplier = num("UpMultiplier", 1.1, 0.5, 10.0, 0.1);
    public final Setting<Double> horizLoss = num("HorizLoss", 0.5, 0.0, 2.0, 0.05);

    public final Setting<Double> downFactor = num("FallSpeed", 10.0, 0.0, 10.0, 0.1);
    public final Setting<Double> speed = num("Speed", 1.8000000000000003, 0.1, 10.0, 0.1);

    public final Setting<Bind> boostBind = key("BoostBind", Bind.none());

    public final Setting<Boolean> normalBoost = bool("NormalBoost", true);
    public final Setting<Double> normalStartSpeed = num("NormalStartSpeed", 1.8000000000000003, 0.1, 5.0, 0.1);
    public final Setting<Double> normalBoostRate = num("NormalBypassRate", 0.02, 0.01, 0.2, 0.01);
    public final Setting<Double> normalRateTime = num("NormalRateTime", 10.0, 10.0, 1000.0, 10.0);

    public final Setting<Boolean> resetBoostOnAscent = bool("ResetBoostOnAscent", true);
    public final Setting<Long> ascentDelay = num("AscentDelay", 100L, 0L, 500L, 10L);

    public final Setting<Boolean> slownessBypass = bool("SlownessBypass", true);
    public final Setting<Double> bypassStartSpeed = num("StartSpeed", 0.4, 0.1, 5.0, 0.1);
    public final Setting<Double> bypassRate = num("BypassRate", 0.02, 0.01, 0.2, 0.01);
    public final Setting<Double> rateTime = num("RateTime", 10.0, 10.0, 1000.0, 10.0);

    public final Setting<Boolean> speedLimit = bool("SpeedLimit", true);
    public final Setting<Double> maxSpeed = num("MaxSpeed", 7.3, 0.1, 10.0, 0.1);
    public final Setting<Double> maxSlowSpeed = num("MaxSlowSpeed", 4.0, 0.1, 10.0, 0.1);
    public final Setting<Boolean> noDrag = bool("NoDrag", true);
    public final Setting<Double> sneakDownSpeed = num("DownSpeed", 1.9000000000000001, 0.1, 10.0, 0.1);

    private final Timer speedIncrementTimer = new Timer();
    private final Timer fireworkTimer = new Timer();
    private final FlightAscentReset ascentReset = new FlightAscentReset();
    private double pendingAscentSpeed = -1;
    private static final int FLIGHT_ROTATION_PRIORITY = 100;
    private float fireworkYaw, fireworkPitch;

    private final Timer ascentDelayTimer = new Timer();
    private boolean isAscending = false;

    private BlockPos gotoTarget;
    private float autoPilotYaw;
    private float autoPilotPitch;

    private double currentBoostSpeed;
    private boolean isBoostHeld;
    private boolean climbActive = false;

    public ElytraFlyModule() {
        super("ElytraFly", "ForeverHack Elytra flight.", Category.MOVEMENT);
        INSTANCE = this;
        configureVisibility();
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        if (eventType == FireworkShooterRotationEvent.class) return 1_000;
        return eventType == MoveEvent.class ? 1_200 : 0;
    }

    private void configureVisibility() {
        ncpHalfPitch.setParent(ncpControlRotation);
        fireworkRotationOnlyUp.setParent(fireworkRotation);
        fireworkOnlyUp.setParent(firework);
        fireworkDelay.setParent(firework);

        liftRate.setVisibility(v -> upMode.getValue() == UpMode.Custom);
        upMultiplier.setVisibility(v -> upMode.getValue() == UpMode.Custom);
        horizLoss.setVisibility(v -> upMode.getValue() == UpMode.Custom);

        normalStartSpeed.setParent(normalBoost);
        normalBoostRate.setParent(normalBoost);
        normalRateTime.setParent(normalBoost);

        ascentDelay.setParent(resetBoostOnAscent);

        bypassStartSpeed.setParent(slownessBypass);
        bypassRate.setParent(slownessBypass);
        rateTime.setParent(slownessBypass);

        maxSpeed.setParent(speedLimit);
        maxSlowSpeed.setParent(speedLimit);
    }

    public static ElytraFlyModule getInstance() {
        return INSTANCE;
    }

    public void startGoto(BlockPos target) {
        if (target == null) return;
        gotoTarget = target.immutable();
        enable();
    }

    public void stopGoto() {
        gotoTarget = null;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Override
    public void onEnable() {
        climbActive = false;
        resetBypassState();
        fireworkTimer.reset();
        if (!nullCheck()) {
            fireworkYaw = mc.player.getYRot();
            fireworkPitch = mc.player.getXRot();
        }
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Override
    public void onDisable() {
        gotoTarget = null;
        climbActive = false;
        resetBypassState();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Override
    public String getInfo() {
        return gotoTarget != null ? "AutoPilot" : upMode.getValue().name();
    }

    @Override
    public String getDisplayInfo() {
        return getInfo();
    }

    private boolean isAscentSuppressed() {
        return resetBoostOnAscent.getValue() && isAscending && !hasSlownessEffect()
                && !ascentDelayTimer.passedMs(ascentDelay.getValue());
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        handleAscentSpeedReset(mc.options.keyJump.isDown() && !mc.options.keyShift.isDown());
        handleAutoPilot();
        handleNcpMode();

        double motionDistance = Math.hypot(mc.player.getDeltaMovement().x, mc.player.getDeltaMovement().z);
        boolean suppressed = isAscentSuppressed();
        boolean jumping = mc.options.keyJump.isDown() && !suppressed;
        boolean forward = mc.options.keyUp.isDown();

        float pitch = mc.player.getXRot();
        boolean isClimbing = isFallFlying() && jumping && forward && (pitch < 0.0f) && (motionDistance > 0.05);

        if (isClimbing) {
            climbActive = true;
        }

        if (climbActive && !jumping) {
            if (isBoostHeld()) {
                isBoostHeld = false;
            }
            climbActive = false;
        }

        updateBoostLogic(jumping && forward);
        handleAutomaticFirework();
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (nullCheck() || !isElytraEquipped() || !mc.player.isFallFlying()) return;

        boolean suppressed = isAscentSuppressed();
        boolean jumping = mc.options.keyJump.isDown() && !suppressed;
        boolean sneaking = mc.options.keyShift.isDown();
        boolean forward = mc.options.keyUp.isDown();
        boolean autoPilot = gotoTarget != null;
        Vec3 velocity = mc.player.getDeltaMovement();
        double x = velocity.x;
        double y = velocity.y;
        double z = velocity.z;

        double ascentSpeed = pendingAscentSpeed;
        pendingAscentSpeed = -1;
        if (ascentSpeed >= 0) {
            double[] limited = FlightAscentReset.limitHorizontal(x, z, ascentSpeed);
            x = limited[0];
            z = limited[1];
        }
        double movementSpeed = getEffectiveNcpSpeed();

        boolean rocketRotation = canApplyFireworkRotation();
        float effectivePitch;
        if (rocketRotation) {
            effectivePitch = fireworkPitch;
        } else if (autoPilot) {
            effectivePitch = autoPilotPitch;
        } else if (jumping && forward) {
            effectivePitch = ncpHalfPitch.getValue().floatValue();
        } else {
            effectivePitch = mc.player.getXRot();
        }

        float effectiveYaw = rocketRotation ? fireworkYaw : autoPilot ? autoPilotYaw : (
                (Booger.rotationManager != null && Booger.rotationManager.isRotating())
                        ? Booger.rotationManager.getServerYaw()
                        : mc.player.getYRot()
        );
        Vec3 look = rotationVector(effectivePitch, effectiveYaw);

        double lookDistance = Math.sqrt(look.x * look.x + look.z * look.z);
        double motionDistance = Math.sqrt(x * x + z * z);

        if (!autoPilot) {
            if (sneaking) y = -sneakDownSpeed.getValue();
            else if (!jumping) y = -3.0E-11 * downFactor.getValue();
        }

        if (jumping && !autoPilot) {
            float f = effectivePitch * ((float) Math.PI / 180.0F);

            if (f < 0.0F && lookDistance > 0.0) {
                boolean isCustom = (upMode.getValue() == UpMode.Custom);
                double rate = isCustom ? liftRate.getValue() : 0.04;
                double upMult = isCustom ? upMultiplier.getValue() : 3.2;
                double loss = isCustom ? horizLoss.getValue() : 1.0;

                double i = motionDistance * (double) (-Mth.sin(f)) * rate;

                x -= (look.x * i / lookDistance) * loss;
                y += i * upMult;
                z -= (look.z * i / lookDistance) * loss;
            }
        }

        if (lookDistance > 0.0) {
            x += (look.x / lookDistance * motionDistance - x) * 0.1;
            z += (look.z / lookDistance * motionDistance - z) * 0.1;
        }

        if (!jumping) {
            if (autoPilot) {
                x = -Math.sin(Math.toRadians(autoPilotYaw)) * movementSpeed;
                z = Math.cos(Math.toRadians(autoPilotYaw)) * movementSpeed;
            } else {
                double[] direction = flightDirectionSpeed(movementSpeed, effectiveYaw, rocketRotation);
                x = direction[0];
                z = direction[1];
            }
        }

        if (!noDrag.getValue()) {
            y *= 0.99;
            x *= 0.98;
            z *= 0.99;
        }

        double horizontal = Math.sqrt(x * x + z * z);
        if (speedLimit.getValue()) {
            double limitValue = hasSlownessEffect() ? maxSlowSpeed.getValue() : maxSpeed.getValue();
            if (horizontal > limitValue) {
                x *= limitValue / horizontal;
                z *= limitValue / horizontal;
            }
        }

        if (ascentSpeed >= 0) {
            double[] limited = FlightAscentReset.limitHorizontal(x, z, ascentSpeed);
            x = limited[0];
            z = limited[1];
        }
        Vec3 movement = new Vec3(x, y, z);
        mc.player.setDeltaMovement(movement);
        event.setVec(movement);
    }

    private void handleNcpMode() {
        if (!isElytraEquipped()) return;

        if (!mc.player.isFallFlying()
                && !mc.player.onGround()
                && mc.player.getDeltaMovement().y < -0.1
                && mc.player.fallDistance > 0.2f
                && gotoTarget == null
                && !mc.options.keyShift.isDown()) {
            startFallFlying(true);
        }

        if (gotoTarget == null && fireworkRotation.getValue()) {
            if (shouldApplyFireworkRotation()) {
                updateFireworkRotation();
                if (Booger.rotationManager != null) {
                    Booger.rotationManager.sync(new Angles(fireworkYaw, fireworkPitch), FLIGHT_ROTATION_PRIORITY,
                            () -> {}, studio.booger.features.modules.client.AntiCheatModule.RotateMode.ONTICK,
                            this, () -> isEnabled() && !nullCheck() && shouldApplyFireworkRotation());
                }
            } else if (Booger.rotationManager != null) {
                Booger.rotationManager.cancel(this);
            }
            return;
        }

        if (ncpControlRotation.getValue() && mc.player.isFallFlying() && gotoTarget == null) {
            if (mc.options.keyJump.isDown() && mc.options.keyUp.isDown() && !isAscentSuppressed()) {
                requestRotation(mc.player.getYRot(), ncpHalfPitch.getValue().floatValue(), 100);
            } else if (Booger.rotationManager != null) {
                Booger.rotationManager.cancel(this);
            }
        } else if (gotoTarget == null && Booger.rotationManager != null) {
            Booger.rotationManager.cancel(this);
        }
    }

    private void handleAutoPilot() {
        if (gotoTarget == null) return;

        Vec3 target = Vec3.atCenterOf(gotoTarget);
        Vec3 position = mc.player.position();
        if (position.distanceTo(target) < 2.0) {
            gotoTarget = null;
            mc.player.displayClientMessage(Component.literal("[AutoPilot] Destination reached."), false);
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
            return;
        }

        double x = target.x - position.x;
        double y = target.y - position.y;
        double z = target.z - position.z;
        double horizontal = Math.sqrt(x * x + z * z);
        autoPilotYaw = (float) Math.toDegrees(Math.atan2(z, x)) - 90.0f;
        autoPilotPitch = (float) -Math.toDegrees(Math.atan2(y, horizontal));

        if (!isElytraEquipped()) return;
        if (!mc.player.isFallFlying()) {
            if (mc.player.onGround()) {
                mc.player.jumpFromGround();
            } else {
                startFallFlying(true);
            }
        }

        if (mc.player.isFallFlying()) {
            requestRotation(autoPilotYaw, autoPilotPitch, 100);
        }
    }

    private void startFallFlying(boolean setClientFlag) {
        mc.player.connection.send(new ServerboundPlayerCommandPacket(
                mc.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
        if (setClientFlag) mc.player.startFallFlying();
    }

    private boolean shouldApplyFireworkRotation() {
        if (nullCheck() || gotoTarget != null || !isElytraEquipped()) return false;
        FollowerModule follower = Booger.moduleManager == null ? null
                : Booger.moduleManager.getModuleByClass(FollowerModule.class);
        boolean jumpEffective = mc.options.keyJump.isDown() && !isAscentSuppressed();
        return FireworkFlightRotation.shouldRotate(fireworkRotation.getValue(), isFallFlying(),
                fireworkRotationOnlyUp.getValue(), follower != null && follower.isEnabled(),
                jumpEffective, mc.options.keyShift.isDown());
    }

    private boolean canApplyFireworkRotation() {
        return shouldApplyFireworkRotation() && (Booger.rotationManager == null
                || !Booger.rotationManager.hasHigherPriorityActive(FLIGHT_ROTATION_PRIORITY));
    }

    private void updateFireworkRotation() {
        FireworkFlightRotation.Heading heading = FireworkFlightRotation.heading(mc.player.getYRot(),
                fireworkYaw, fireworkPitch, mc.options.keyUp.isDown(), mc.options.keyDown.isDown(),
                mc.options.keyLeft.isDown(), mc.options.keyRight.isDown(),
                mc.options.keyJump.isDown() && !isAscentSuppressed(), mc.options.keyShift.isDown());
        fireworkYaw = heading.yaw();
        fireworkPitch = heading.pitch();
    }

    @Subscribe
    public void onFireworkRotation(FireworkShooterRotationEvent event) {
        if (nullCheck() || event.shooter != mc.player || !canApplyFireworkRotation()) return;
        updateFireworkRotation();
        event.yaw = fireworkYaw;
        event.pitch = fireworkPitch;
        event.cancel();
    }

    private double[] flightDirectionSpeed(double movementSpeed, float yaw, boolean rocketRotation) {
        return rocketRotation ? FireworkFlightRotation.horizontal(movementSpeed, yaw, isMoving())
                : directionSpeed(movementSpeed, yaw);
    }

    private void handleAutomaticFirework() {
        if (!firework.getValue() || nullCheck() || !isFallFlying() || !isElytraEquipped()
                || mc.screen != null || mc.player.isUsingItem()) return;
        if (fireworkOnlyUp.getValue() && ((!mc.options.keyJump.isDown() || isAscentSuppressed()) || mc.options.keyShift.isDown())) return;
        if (!fireworkTimer.passedMs(fireworkDelay.getValue().longValue())) return;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof FireworkRocketEntity rocket && !rocket.isRemoved()
                    && ((AccessorFireworkRocketEntity) rocket).booger$getAttachedEntity() == mc.player) return;
        }
        if (useFirework()) fireworkTimer.reset();
    }

    private boolean useFirework() {
        if (mc.player.getMainHandItem().is(Items.FIREWORK_ROCKET)) {
            sendFireworkPacket();
            return true;
        }
        if (Booger.switchManager == null) return false;
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                stack -> stack.is(Items.FIREWORK_ROCKET),
                studio.booger.features.modules.client.AntiCheatModule.SwitchMode.INVENTORY, this);
        if (!lease.isUsable()) return false;
        try {
            sendFireworkPacket();
            return true;
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private void sendFireworkPacket() {
        boolean rotate = canApplyFireworkRotation();
        if (rotate) updateFireworkRotation();
        float yaw = rotate ? fireworkYaw : serverYaw();
        float pitch = rotate ? fireworkPitch : serverPitch();
        BlockStatePredictionHandler prediction = ((AccessorClientLevel) mc.level).booger$getBlockStatePredictionHandler();
        try (BlockStatePredictionHandler ignored = prediction.startPredicting()) {
            mc.player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND,
                    prediction.currentSequence(), yaw, pitch));
        }
    }

    private void resetBypassState() {
        currentBoostSpeed = speed.getValue();
        isBoostHeld = false;
        speedIncrementTimer.reset();
        ascentReset.reset();
        pendingAscentSpeed = -1;
        isAscending = false;
        ascentDelayTimer.reset();
    }

    private void handleAscentSpeedReset(boolean upwardCommand) {

        if (hasSlownessEffect()) {
            pendingAscentSpeed = -1;
            isAscending = false;
            return;
        }

        boolean ascending = resetBoostOnAscent.getValue() && gotoTarget == null
                && isElytraEquipped() && isFallFlying() && upwardCommand;

        if (!ascending) {
            pendingAscentSpeed = -1;
            isAscending = false;
            return;
        }

        if (!isAscending) {
            isAscending = true;
            ascentDelayTimer.reset();

            AutoSpearModule spear = AutoSpearModule.getInstance();
            boolean spearBoostActive = spear != null && spear.isBoosting();
            if (spearBoostActive) {
                currentBoostSpeed = Math.min(bypassStartSpeed.getValue(), speed.getValue());
            } else if (normalBoost.getValue()) {
                currentBoostSpeed = normalStartSpeed.getValue();
            } else {
                currentBoostSpeed = speed.getValue();
            }
            pendingAscentSpeed = currentBoostSpeed;
            speedIncrementTimer.reset();
        }
    }

    private boolean hasSlownessEffect() {
        return mc.player != null && mc.player.getEffect(MobEffects.SLOWNESS) != null;
    }

    private void requestRotation(float yaw, float pitch, int priority) {
        if (Booger.rotationManager == null) return;
        Booger.rotationManager.sync(new Angles(yaw, pitch), priority, () -> {
                },
                studio.booger.features.modules.client.AntiCheatModule.RotateMode.ONTICK,
                this,
                () -> isEnabled() && !nullCheck());
    }

    private boolean isElytraEquipped() {
        return mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
    }

    public boolean isFallFlying() {
        if (nullCheck()) return false;
        return mc.player.isFallFlying();
    }

    private boolean isMoving() {
        Vec2 input = mc.player.input.getMoveVector();
        return Math.abs(input.x) > 1.0E-5f || Math.abs(input.y) > 1.0E-5f;
    }

    private boolean isBoostHeld() {
        Bind bind = boostBind.getValue();
        return bind != null && !bind.isEmpty() && bind.isDown();
    }

    private void updateBoostLogic(boolean pauseIncrement) {
        AutoSpearModule spear = AutoSpearModule.getInstance();
        boolean spearBoostActive = spear != null && spear.isBoosting();
        boolean hasSlowness = hasSlownessEffect();
        boolean bindHeld = isBoostHeld();

        boolean useSlownessBoost = hasSlowness && slownessBypass.getValue();
        boolean useNormalBoost = !hasSlowness && normalBoost.getValue();

        if (!spearBoostActive && (!bindHeld || (!useSlownessBoost && !useNormalBoost))) {
            isBoostHeld = false;
            speedIncrementTimer.reset();
            return;
        }

        double startSpeedParam = (useSlownessBoost || spearBoostActive) ? bypassStartSpeed.getValue() : normalStartSpeed.getValue();
        double rateParam = (useSlownessBoost || spearBoostActive) ? bypassRate.getValue() : normalBoostRate.getValue();
        long intervalParam = (useSlownessBoost || spearBoostActive) ? rateTime.getValue().longValue() : normalRateTime.getValue().longValue();

        if (!isBoostHeld) {
            isBoostHeld = true;
            if (useSlownessBoost || spearBoostActive) {
                currentBoostSpeed = Math.min(startSpeedParam, speed.getValue());
            } else {
                currentBoostSpeed = startSpeedParam;
            }
            speedIncrementTimer.reset();
            return;
        }

        if (pauseIncrement) {
            speedIncrementTimer.reset();
            return;
        }

        double maxTargetSpeed;
        if (spearBoostActive || useSlownessBoost) {
            maxTargetSpeed = speedLimit.getValue() ? maxSlowSpeed.getValue() : 10.0;
        } else if (useNormalBoost) {
            maxTargetSpeed = speedLimit.getValue() ? maxSpeed.getValue() : 10.0;
        } else {
            maxTargetSpeed = speed.getValue();
        }

        if (currentBoostSpeed >= maxTargetSpeed) {
            currentBoostSpeed = maxTargetSpeed;
            speedIncrementTimer.reset();
            return;
        }

        long intervalMs = Math.max(1L, intervalParam);
        long elapsedMs = speedIncrementTimer.getPassedTimeMs();
        if (elapsedMs < intervalMs) return;

        long increments = elapsedMs / intervalMs;
        currentBoostSpeed = Math.min(maxTargetSpeed, currentBoostSpeed + rateParam * increments);
        speedIncrementTimer.setMs(elapsedMs % intervalMs);
    }

    private double getEffectiveNcpSpeed() {
        AutoSpearModule spear = AutoSpearModule.getInstance();
        boolean spearBoostActive = spear != null && spear.isBoosting();
        boolean hasSlowness = hasSlownessEffect();
        boolean bindHeld = isBoostHeld();
        boolean useSlownessBoost = hasSlowness && slownessBypass.getValue();
        boolean useNormalBoost = !hasSlowness && normalBoost.getValue();

        if (spearBoostActive || (bindHeld && (useSlownessBoost || useNormalBoost))) {
            return currentBoostSpeed;
        }

        if (useSlownessBoost) {
            return Math.min(bypassStartSpeed.getValue(), speed.getValue());
        }

        return speed.getValue();
    }

    private static Vec3 rotationVector(float pitch, float yaw) {
        float pitchRadians = pitch * ((float) Math.PI / 180.0f);
        float yawRadians = -yaw * ((float) Math.PI / 180.0f);
        float cosYaw = Mth.cos(yawRadians);
        float sinYaw = Mth.sin(yawRadians);
        float cosPitch = Mth.cos(pitchRadians);
        float sinPitch = Mth.sin(pitchRadians);
        return new Vec3(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }

    private double[] directionSpeed(double movementSpeed, float yaw) {
        Vec2 input = mc.player.input.getMoveVector();
        float forward = input.y;
        float side = input.x;

        if (forward != 0.0f) {
            if (side > 0.0f) yaw += forward > 0.0f ? -45.0f : 45.0f;
            else if (side < 0.0f) yaw += forward > 0.0f ? 45.0f : -45.0f;
            side = 0.0f;
            forward = forward > 0.0f ? 1.0f : -1.0f;
        }

        double sin = Math.sin(Math.toRadians(yaw + 90.0f));
        double cos = Math.cos(Math.toRadians(yaw + 90.0f));
        return new double[]{
                forward * movementSpeed * cos + side * movementSpeed * sin,
                forward * movementSpeed * sin - side * movementSpeed * cos
        };
    }

    private float serverYaw() {
        return Booger.rotationManager == null ? mc.player.getYRot() : Booger.rotationManager.getServerYaw();
    }

    private float serverPitch() {
        return Booger.rotationManager == null ? mc.player.getXRot() : Booger.rotationManager.getServerPitch();
    }
}
