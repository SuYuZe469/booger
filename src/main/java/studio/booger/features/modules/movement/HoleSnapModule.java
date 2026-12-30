package studio.booger.features.modules.movement;

import studio.booger.features.modules.Module;
import studio.booger.manager.HoleManager;
import studio.booger.manager.TimerManager;
import studio.booger.Booger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;

public class HoleSnapModule extends Module {
    public final studio.booger.features.settings.Setting<Double> range = num("Range", 5.0, 0.0, 20.0);
    public final studio.booger.features.settings.Setting<Mode> mode = mode("Mode", Mode.TIMER);

    public final studio.booger.features.settings.Setting<Double> speed = num("Speed", 0.4, 0.05, 3.0, 0.05);

    public final studio.booger.features.settings.Setting<Double> timerSpeed = num("TimerSpeed", 2.0, 1.0, 15.0, 0.1);
    public final studio.booger.features.settings.Setting<Boolean> timeout = bool("Timeout", true);
    public final studio.booger.features.settings.Setting<Long> timeoutTime = num("TimeoutTime", 500L, 250L, 2000L);
    public final studio.booger.features.settings.Setting<Boolean> step = bool("Step", true);
    public final studio.booger.features.settings.Setting<Float> stepHeight = num("Height", 2.0f, 0.6f, 2.0f);
    private long enabledAt;
    private double previousDistance = Double.MAX_VALUE;
    private int stuckTicks;
    private float previousStep = 0.6f;
    private boolean stepOverrideActive;
    public final studio.booger.features.settings.Setting<Boolean> onlyOnGround = bool("OnlyOnGround", true);

    public final studio.booger.features.settings.Setting<Boolean> checkCapped = bool("CheckCapped", true);
    public HoleSnapModule() {
        super("HoleSnap", "Drags you into the nearest hole", Category.MOVEMENT);
        speed.setVisibility(value -> mode.getValue() == Mode.TIMER);
        timerSpeed.setVisibility(value -> mode.getValue() == Mode.TIMER);
        timeoutTime.setVisibility(value -> timeout.getValue());
        stepHeight.setVisibility(value -> step.getValue());
    }
    @Override public void onEnable() {
        enabledAt = System.currentTimeMillis();
        previousDistance = Double.MAX_VALUE;
        stuckTicks = 0;
        releaseTimer();
        stepOverrideActive = false;
        if (!nullCheck()) {
            var attribute = mc.player.getAttribute(Attributes.STEP_HEIGHT);
            if (attribute != null) previousStep = (float) attribute.getBaseValue();
            StepModule stepModule = Booger.moduleManager == null ? null
                    : Booger.moduleManager.getModuleByClass(StepModule.class);
            if (stepModule != null && stepModule.isEnabled()) {
                previousStep = stepModule.getSavedStepHeight();
            }
            if (step.getValue()) {
                stepOverrideActive = true;
                if (!isStepModuleEnabled()) {
                    setStep(stepHeight.getValue());
                }
            }
        }
    }
    @Override public void onDisable() {
        if (!nullCheck() && stepOverrideActive && !isStepModuleEnabled()) {
            setStep(previousStep);
        }
        stepOverrideActive = false;
        releaseTimer();
    }
    @Override public void onTick() {
        if (nullCheck()) {
            releaseTimer();
            return;
        }
        if (timeout.getValue() && System.currentTimeMillis() - enabledAt >= timeoutTime.getValue()) {
            releaseTimer();
            disable();
            return;
        }
        if (mc.player.isInWater() || mc.player.isInLava() || mc.player.onClimbable() || mc.player.isFallFlying()) {
            releaseTimer();
            disable();
            return;
        }
        if (onlyOnGround.getValue() && !mc.player.onGround()) {
            releaseTimer();
            return;
        }
        if (Booger.holeManager.isHole(mc.player.blockPosition())) {
            releaseTimer();
            disable();
            return;
        }
        HoleManager.Hole nearest = null;
        double best = range.getValue() * range.getValue();
        for (HoleManager.Hole hole : studio.booger.Booger.holeManager.getHoles()) {

            if (checkCapped.getValue() && !Booger.holeManager.isEnterable(hole.pos())) continue;
            double distance = mc.player.distanceToSqr(Vec3.atCenterOf(hole.pos()));
            if (distance < best) { best = distance; nearest = hole; }
        }
        if (nearest == null) {
            releaseTimer();
            disable();
            return;
        }
        Vec3 center = Vec3.atCenterOf(nearest.pos());
        Vec3 delta = center.subtract(mc.player.position());
        double distance = delta.horizontalDistance();
        if (distance < 0.12 || mc.player.blockPosition().equals(nearest.pos())) {
            releaseTimer();
            disable();
            return;
        }
        if (distance >= previousDistance - 0.002) stuckTicks++; else stuckTicks = 0;
        previousDistance = distance;
        if (stuckTicks > 8) {
            releaseTimer();
            disable();
            return;
        }

        if (mode.getValue() == Mode.TIMER) {
            requestTimer();
        } else {
            releaseTimer();
        }
        if (step.getValue() && !isStepModuleEnabled()) {
            setStep(stepHeight.getValue());
            stepOverrideActive = true;
        }
        double motion = mode.getValue() == Mode.TIMER ? speed.getValue() : 0.2873;
        if (mode.getValue() == Mode.GRIM) motion *= 0.75;

        double factor = Math.min(1.0, motion / Math.max(distance, 1.0E-4));
        Vec3 current = mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(delta.x * factor, current.y, delta.z * factor);
    }

    private void requestTimer() {
        if (Booger.timerManager != null) {
            Booger.timerManager.request(this, timerSpeed.getValue().floatValue(), TimerManager.PRIORITY_HOLE_SNAP);
        }
    }

    private void releaseTimer() {
        if (Booger.timerManager != null) {
            Booger.timerManager.release(this);
        }
    }

    private void setStep(float value) {
        if (mc.player != null && mc.player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT) != null) {
            mc.player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(value);
        }
    }

    private boolean isStepModuleEnabled() {
        StepModule stepModule = Booger.moduleManager.getModuleByClass(StepModule.class);
        return stepModule != null && stepModule.isEnabled();
    }

    public boolean hasStepOverride() {
        return stepOverrideActive;
    }

    public float getSavedStepHeight() {
        return previousStep;
    }

    public enum Mode { TIMER, MOTION, GRIM }
}
