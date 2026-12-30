package studio.booger.features.modules.movement;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.player.NoEffectModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.chat.ChatUtil;
import studio.booger.util.chat.SimpleSignature;
import studio.booger.util.models.Timer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.text.DecimalFormat;
import java.util.ArrayDeque;
import java.util.Deque;

public class AccelerationModule extends Module {
    private static final double CRYSTAL_EFFECT_RADIUS_SQR = 12.0 * 12.0;
    private static final double KNOCKBACK_EPSILON_SQR = 1.0E-6;
    private static final double SPEED_EPSILON = 1.0E-6;
    private static final DecimalFormat DF = new DecimalFormat("0.00");
    private static final int DEBUG_SIG = 0xACCE1;

    private static AccelerationModule INSTANCE;

    public final Setting<Boolean> stop = bool("Stop", true);
    public final Setting<Boolean> move = bool("Move", true);
    public final Setting<Boolean> air = bool("Air", true);
    public final Setting<Boolean> damageBoost = bool("DamageBoost", true);
    public final Setting<Double> boostSpeed = num("BoostSpeed", 0.53, 0.0, 2.0, 0.01);
    public final Setting<Double> boostFactor = num("BoostFactor", 0.04, 0.01, 1.0, 0.01);

    public final Setting<Long> boostDelay = num("BoostDelay", 200L, 0L, 2000L, 25L);

    public final Setting<Boolean> distanceFix = bool("DistanceFix", true);
    public final Setting<Boolean> paperKbFix = bool("PaperKBFix", true);

    public final Setting<Boolean> lagCoolDown = bool("LagCoolDown", true);
    public final Setting<Double> coolDownTime = num("CoolDownTime", 3000.0, 0.0, 5000.0, 50.0);
    public final Setting<Integer> lagbackThreshold = num("LagbackCount", 3, 1, 10);
    public final Setting<Long> lagbackWindow = num("LagbackWindow", 1000L, 200L, 5000L, 100L);

    public final Setting<Boolean> debug = bool("Debug", true);

    private BoostPhase boostPhase = BoostPhase.IDLE;
    private double currentBoost;
    private volatile ClientboundExplodePacket lastBoostPacket;

    private final Timer lagTimer = new Timer();
    private final Timer lagBackCooldownTimer = new Timer();
    private final Timer boostCooldownTimer = new Timer();
    private final Deque<Long> lagbackHistory = new ArrayDeque<>();

    public AccelerationModule() {
        super("Acceleration", "Makes you strafe", Category.MOVEMENT);
        INSTANCE = this;

        boostSpeed.setParent(damageBoost);
        boostFactor.setParent(damageBoost);
        boostDelay.setParent(damageBoost);
        distanceFix.setParent(damageBoost);
        paperKbFix.setParent(damageBoost);
        lagCoolDown.setParent(damageBoost);

        coolDownTime.setParent(lagCoolDown);
        lagbackThreshold.setParent(lagCoolDown);
        lagbackWindow.setParent(lagCoolDown);

        boostSpeed.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());
        boostFactor.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());
        boostDelay.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());
        distanceFix.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());
        paperKbFix.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());
        lagCoolDown.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded());

        coolDownTime.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded() && lagCoolDown.getValue() && lagCoolDown.isExpanded());
        lagbackThreshold.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded() && lagCoolDown.getValue() && lagCoolDown.isExpanded());
        lagbackWindow.setVisibility(v -> damageBoost.getValue() && damageBoost.isExpanded() && lagCoolDown.getValue() && lagCoolDown.isExpanded());

        lagTimer.reset();
        lagBackCooldownTimer.setMs(System.currentTimeMillis() - 100000L);
        boostCooldownTimer.setMs(System.currentTimeMillis() - 100000L);
    }

    public static AccelerationModule getInstance() {
        return INSTANCE;
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        if (eventType == PacketEvent.Receive.class) return 100;
        return eventType == MoveEvent.class ? 1_000 : 0;
    }

    @Override
    public void onEnable() {
        resetDamageBoost();
        lagTimer.reset();
        lagbackHistory.clear();
        lagBackCooldownTimer.setMs(System.currentTimeMillis() - 100000L);
        boostCooldownTimer.setMs(System.currentTimeMillis() - 100000L);
    }

    @Override
    public void onDisable() {
        resetDamageBoost();
        lastBoostPacket = null;
        lagbackHistory.clear();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || !damageBoost.getValue()) {
            resetDamageBoost();
            return;
        }
        if (isLagCoolingDown()) {
            resetDamageBoost();
            return;
        }

        if (boostPhase == BoostPhase.IDLE) return;

        double baseSpeed = getBaseSpeed(mc.player);

        switch (boostPhase) {
            case RAMPING -> {
                currentBoost += boostFactor.getValue();
                if (currentBoost >= boostSpeed.getValue()) {
                    currentBoost = boostSpeed.getValue();
                    boostPhase = BoostPhase.DECAYING;
                }
            }
            case DECAYING -> {
                currentBoost -= boostFactor.getValue();
                if (currentBoost <= baseSpeed + SPEED_EPSILON) {
                    resetDamageBoost();
                }
            }
            case IDLE -> {}
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        lagTimer.reset();

        if (event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            long now = System.currentTimeMillis();
            long window = lagbackWindow.getValue();

            while (!lagbackHistory.isEmpty() && now - lagbackHistory.peekFirst() > window) {
                lagbackHistory.pollFirst();
            }

            lagbackHistory.addLast(now);
            int currentCount = lagbackHistory.size();

            if (debug.getValue()) {
                sendDebug("Lagback packet received. Window count: " + currentCount + "/" + lagbackThreshold.getValue());
            }

            if (currentCount >= lagbackThreshold.getValue()) {
                lagBackCooldownTimer.reset();
                lagbackHistory.clear();
                if (damageBoost.getValue() && lagCoolDown.getValue()) {
                    resetDamageBoost();
                    if (debug.getValue()) {
                        sendDebug(ChatFormatting.RED + "Lagback threshold exceeded! Cooldown triggered for " + coolDownTime.getValue() + "ms");
                    }
                }
            }
            return;
        }

        if (event.getPacket() instanceof ClientboundExplodePacket explosion) {
            processExplosion(explosion, "PacketReceive");
        }
    }

    public static void onDistanceFixExplosion(ClientboundExplodePacket explosion) {
        AccelerationModule module = INSTANCE;
        if (module == null || !module.isEnabled() || module.nullCheck()) return;
        module.processExplosion(explosion, "DistanceFix");
    }

    public void processExplosion(ClientboundExplodePacket explosion, String source) {
        if (!damageBoost.getValue() || nullCheck()) return;

        boolean coolingDown = isLagCoolingDown();
        double distSqr = mc.player.position().distanceToSqr(explosion.center());
        double dist = Math.sqrt(distSqr);

        long delay = boostDelay.getValue();
        boolean isDelayBlocked = delay > 0L && !boostCooldownTimer.passedMs(delay);

        if (distanceFix.getValue() && distSqr > CRYSTAL_EFFECT_RADIUS_SQR) {
            if (debug.getValue()) {
                sendDebug("[" + source + "] Dist: " + DF.format(dist) + "m => BLOCKED (DistanceFix: > 12m)");
            }
            return;
        }

        var knockbackOpt = explosion.playerKnockback();
        boolean hasKnockbackOpt = knockbackOpt.isPresent();
        Vec3 kbVec = knockbackOpt.orElse(Vec3.ZERO);
        double kbLenSqr = kbVec.lengthSqr();

        boolean isPaperKbBypass = paperKbFix.getValue() && dist <= 6.0;
        boolean hasValidKnockback = (hasKnockbackOpt && kbLenSqr > KNOCKBACK_EPSILON_SQR) || isPaperKbBypass;

        if (debug.getValue()) {
            String kbInfo = hasKnockbackOpt
                    ? "present (len=" + DF.format(Math.sqrt(kbLenSqr)) + ")"
                    : "EMPTY";

            String status = "OK";
            if (coolingDown) status = "BLOCKED (LagCooldown active)";
            else if (isDelayBlocked) status = "BLOCKED (Delay: " + (delay - boostCooldownTimer.getPassedTimeMs()) + "ms left)";
            else if (!hasValidKnockback) status = "BLOCKED (No Knockback)";
            else if (isPaperKbBypass && kbLenSqr <= KNOCKBACK_EPSILON_SQR) status = "OK (PaperKBFix Bypass)";

            sendDebug("[" + source + "] Dist: " + DF.format(dist) + "m | KB: " + kbInfo + " => " + status);
        }

        if (coolingDown || isDelayBlocked || !hasValidKnockback) {
            return;
        }

        boostCooldownTimer.reset();
        queueDamageBoost(explosion);
    }

    private void sendDebug(String message) {
        ChatUtil.sendClientSideMessage(
                Component.literal("[Acc-Debug] " + message).withStyle(ChatFormatting.GRAY),
                SimpleSignature.fromInt(DEBUG_SIG)
        );
    }

    public double getCurrentSpeed() {
        if (!isEnabled()) return getBaseSpeed(mc.player);
        return isBoosting() ? currentBoost : getBaseSpeed(mc.player);
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (nullCheck()) return;

        LocalPlayer player = mc.player;
        if (player.isShiftKeyDown() || player.getAbilities().flying || event.isStop()) return;
        if (!air.getValue() && !player.onGround()) return;

        Vec2 input = player.input.getMoveVector();
        boolean moving = Math.abs(input.x) > 1.0E-5f || Math.abs(input.y) > 1.0E-5f;
        boolean boosting = isBoosting() && !isLagCoolingDown();

        if ((move.getValue() || boosting) && moving && !shouldSkipMovement(player)) {

            float lenSqr = input.x * input.x + input.y * input.y;
            float factor = lenSqr > 1.0f ? (float) (1.0 / Math.sqrt(lenSqr)) : 1.0f;
            float normX = input.x * factor;
            float normY = input.y * factor;

            double speed = boosting ? currentBoost : getBaseSpeed(player);
            double yaw = Math.toRadians(player.getYRot());
            double x = normY * -Math.sin(yaw) + normX * Math.cos(yaw);
            double z = normY * Math.cos(yaw) + normX * Math.sin(yaw);

            Vec3 accelerated = new Vec3(x * speed, player.getDeltaMovement().y, z * speed);
            player.setDeltaMovement(accelerated);
            event.setVec(accelerated);
        }

        if (hasMovementKeys(player) || !stop.getValue()) return;
        player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
    }

    private boolean isLagCoolingDown() {
        if (!damageBoost.getValue() || !lagCoolDown.getValue()) {
            return false;
        }
        long cd = coolDownTime.getValue().longValue();
        boolean isLagBacked = !lagBackCooldownTimer.passedMs(cd);
        boolean isServerLagging = lagTimer.passedMs(1000L);

        return isLagBacked || isServerLagging;
    }

    private void queueDamageBoost(ClientboundExplodePacket packet) {
        if (lastBoostPacket == packet) return;
        lastBoostPacket = packet;
        mc.execute(this::beginDamageBoost);
    }

    private void beginDamageBoost() {
        if (!isEnabled() || !damageBoost.getValue() || nullCheck() || isLagCoolingDown()) {
            return;
        }

        double baseSpeed = getBaseSpeed(mc.player);
        if (boostSpeed.getValue() <= baseSpeed + SPEED_EPSILON) {
            return;
        }

        currentBoost = baseSpeed;
        boostPhase = BoostPhase.RAMPING;
    }

    private boolean isBoosting() {
        return boostPhase != BoostPhase.IDLE;
    }

    private void resetDamageBoost() {
        boostPhase = BoostPhase.IDLE;
        currentBoost = 0.0;
    }

    private boolean hasMovementKeys(LocalPlayer player) {
        return player.input.keyPresses.forward()
                || player.input.keyPresses.backward()
                || player.input.keyPresses.left()
                || player.input.keyPresses.right();
    }

    private boolean shouldSkipMovement(LocalPlayer player) {
        return player.fallDistance > 5.0f
                || player.isUnderWater()
                || player.isInLava()
                || player.onClimbable()
                || player.isFallFlying()
                || player.isInPowderSnow;
    }

    private double getBaseSpeed(LocalPlayer player) {
        if (player == null) return 0.287;
        double speed = 0.287;
        MobEffectInstance speedEffect = player.getEffect(MobEffects.SPEED);
        if (speedEffect != null) {
            speed *= 1.0 + 0.2 * (speedEffect.getAmplifier() + 1.0);
        }
        MobEffectInstance slownessEffect = player.getEffect(MobEffects.SLOWNESS);
        if (slownessEffect != null && !NoEffectModule.disablesSlowness()) {
            speed /= 1.0 + 0.2 * (slownessEffect.getAmplifier() + 1.0);
        }
        return speed;
    }

    private enum BoostPhase {
        IDLE,
        RAMPING,
        DECAYING
    }
}
