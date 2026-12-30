package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Angles;
import studio.booger.util.render.RenderUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;

public class AutoSpearModule extends Module {
    private static AutoSpearModule INSTANCE;

    public static final int SPEAR_ROTATION_PRIORITY = 900;

    public final Setting<Double> targetRange = num("Range", 100.0, 10.0, 100.0, 1.0);
    public final Setting<Double> hitRange = num("HitRange", 0.5, 0.5, 3.0, 0.1);
    public final Setting<Double> passDistance = num("PassDist", 9.0, 1.0, 40.0, 1.0);

    public final Setting<Double> aimYOffset = num("Y-Offset", -0.1, -2.0, 2.0, 0.1);
    public final Setting<Double> downSpeed = num("DownSpeed", 0.7, 0.2, 5.0, 0.1);

    public final Setting<Double> predictTicks = num("PredictTicks", 6.0, 0.0, 6.0, 0.5);

    public final Setting<Boolean> boost = bool("Boost", false);
    public final Setting<Bind> boostBind = key("BoostBind", Bind.none());
    public final Setting<Double> boostYTolerance = num("BoostYTolerance", 5.0, 0.2, 5.0, 0.1);

    public final Setting<Boolean> renderHitbox = bool("Render", true);
    public final Setting<Boolean> filled = bool("Filled", true);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Float> lineWidth = num("LineWidth", 1.5f, 0.5f, 5.0f, 0.1f);
    public final Setting<Color> targetFillColor = color("TargetFill", new Color(255, 50, 50, 45));
    public final Setting<Color> targetOutlineColor = color("TargetOutline", new Color(255, 50, 50, 220));

    private enum JoustState {
        CHARGING,
        PASSING
    }

    private JoustState currentState = JoustState.CHARGING;
    private LivingEntity target;
    private int originalSlot = -1;
    private Vec3 passDirection = Vec3.ZERO;
    private boolean isRepositioning = false;

    public AutoSpearModule() {
        super("AutoSpear", "Direct pass-through jousting with kinetic spear.", Category.COMBAT);
        INSTANCE = this;
        targetFillColor.setVisibility(v -> renderHitbox.getValue() && filled.getValue());
        targetOutlineColor.setVisibility(v -> renderHitbox.getValue() && outline.getValue());
        lineWidth.setVisibility(v -> renderHitbox.getValue() && outline.getValue());
    }

    public static AutoSpearModule getInstance() {
        return INSTANCE;
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == MoveEvent.class ? 1_000 : 0;
    }

    public boolean isBoosting() {
        if (!isEnabled() || !boost.getValue() || !boostBind.getValue().isDown()) return false;
        if (target == null || mc.player == null) return false;
        return Math.abs(mc.player.getY() - target.getY()) <= boostYTolerance.getValue();
    }

    @Override
    public void onDisable() {
        resetFlightInputs();
        stopCharging();
        currentState = JoustState.CHARGING;
        isRepositioning = false;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;

        if (target != null && (!isValidTarget(target) || mc.player.distanceTo(target) > targetRange.getValue() + passDistance.getValue())) {
            target = null;
            currentState = JoustState.CHARGING;
            isRepositioning = false;
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        }

        if (target == null) {
            target = findTarget();
            if (target == null) {
                resetFlightInputs();
                stopCharging();
                if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
                return;
            }
        }

        int spearSlot = findSpearSlot();
        boolean hasOffhand = isKineticSpear(mc.player.getOffhandItem());
        if (spearSlot == -1 && !hasOffhand) {
            resetFlightInputs();
            stopCharging();
            if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
            return;
        }

        if (spearSlot != -1 && getSelectedSlot() != spearSlot) {
            if (originalSlot == -1) originalSlot = getSelectedSlot();
            setSelectedSlot(spearSlot);
        }

        InteractionHand hand = hasOffhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        double distToTarget = mc.player.distanceTo(target);

        maintainCharging(hand);
        mc.options.keyUp.setDown(true);
        mc.options.keyShift.setDown(false);

        if (currentState == JoustState.CHARGING) {
            double realVX = target.getX() - target.xo;
            double realVY = target.getY() - target.yo;
            double realVZ = target.getZ() - target.zo;
            Vec3 realMotion = new Vec3(realVX, realVY, realVZ);

            Vec3 targetCenter = target.getBoundingBox().getCenter();
            if (predictTicks.getValue() > 0 && realMotion.lengthSqr() > 0.0001) {
                targetCenter = targetCenter.add(realMotion.scale(predictTicks.getValue()));
            }

            double targetY = targetCenter.y + aimYOffset.getValue();
            double yDiff = targetY - mc.player.getY();

            double dx = targetCenter.x - mc.player.getX();
            double dz = targetCenter.z - mc.player.getZ();
            double horizontalDist = Math.sqrt(dx * dx + dz * dz);

            if (horizontalDist < 3.5 && Math.abs(yDiff) > 2.0) {
                isRepositioning = true;
                requestSilentAim(new Vec3(targetCenter.x + (dx < 0 ? -10 : 10), mc.player.getY(), targetCenter.z + (dz < 0 ? -10 : 10)));
            } else {
                isRepositioning = false;
                requestSilentAim(new Vec3(targetCenter.x, targetY, targetCenter.z));
            }

            mc.options.keyJump.setDown(false);

            AABB playerBox = mc.player.getBoundingBox();
            AABB targetBox = target.getBoundingBox();
            boolean physicalHit = (playerBox.intersects(targetBox) || distToTarget <= hitRange.getValue()) && !isRepositioning;

            if (physicalHit) {
                Vec3 forwardDir = new Vec3(dx, 0.0, dz).normalize();
                if (forwardDir.lengthSqr() > 0.01) {
                    passDirection = forwardDir;
                } else {
                    passDirection = mc.player.getLookAngle();
                }

                currentState = JoustState.PASSING;
            }

        } else if (currentState == JoustState.PASSING) {
            Vec3 straightAhead = mc.player.getEyePosition().add(passDirection.scale(10.0));
            requestSilentAim(straightAhead);

            mc.options.keyJump.setDown(false);
            mc.options.keyShift.setDown(false);

            if (distToTarget >= passDistance.getValue()) {
                currentState = JoustState.CHARGING;
            }
        }
    }

    @Subscribe
    public void onMove(MoveEvent event) {
        if (nullCheck() || target == null || currentState != JoustState.CHARGING) return;

        Vec3 movement = event.getVec();
        if (movement == null) movement = mc.player.getDeltaMovement();

        Vec3 targetCenter = target.getBoundingBox().getCenter();
        double targetY = targetCenter.y + aimYOffset.getValue();
        double yDiff = targetY - mc.player.getY();

        double newY;
        if (yDiff < -0.2) {
            newY = -downSpeed.getValue();
        } else if (yDiff > 0.2) {
            newY = Math.min(1.2, yDiff * 0.5);
        } else {
            newY = 0.0;
        }

        double dx = targetCenter.x - mc.player.getX();
        double dz = targetCenter.z - mc.player.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        double horizontalSpeed = Math.sqrt(movement.x * movement.x + movement.z * movement.z);

        double newX = movement.x;
        double newZ = movement.z;

        if (isRepositioning) {
            double awayX = mc.player.getX() - targetCenter.x;
            double awayZ = mc.player.getZ() - targetCenter.z;
            double awayDist = Math.sqrt(awayX * awayX + awayZ * awayZ);

            if (awayDist < 0.1) {
                Vec3 look = mc.player.getLookAngle();
                awayX = look.x;
                awayZ = look.z;
                awayDist = Math.sqrt(awayX * awayX + awayZ * awayZ);
            }

            if (awayDist > 0.01) {
                newX = (awayX / awayDist) * horizontalSpeed;
                newZ = (awayZ / awayDist) * horizontalSpeed;
            }
        } else if (horizontalDist > 0.01) {
            newX = (dx / horizontalDist) * horizontalSpeed;
            newZ = (dz / horizontalDist) * horizontalSpeed;
        }

        Vec3 finalMove = new Vec3(newX, newY, newZ);
        event.setVec(finalMove);
        mc.player.setDeltaMovement(finalMove);
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck() || !renderHitbox.getValue() || target == null || !target.isAlive()) return;
        PoseStack poseStack = event.getMatrix();
        AABB entityBox = target.getBoundingBox();
        double dist = mc.player.distanceTo(target);

        boolean inReach = dist <= hitRange.getValue();
        Color fill = inReach ? new Color(50, 255, 100, 70) : targetFillColor.getValue();
        Color outlineCol = inReach ? new Color(50, 255, 100, 255) : targetOutlineColor.getValue();

        renderBox(poseStack, entityBox, fill, outlineCol);
    }

    private void renderBox(PoseStack poseStack, AABB box, Color fill, Color outlineCol) {
        if (filled.getValue() && fill.getAlpha() > 0) {
            RenderUtil.drawBoxFilled(poseStack, box, fill);
        }
        if (outline.getValue() && outlineCol.getAlpha() > 0) {
            RenderUtil.drawBox(poseStack, box, outlineCol, lineWidth.getValue());
        }
    }

    private void requestSilentAim(Vec3 targetPos) {
        if (targetPos == null || Booger.rotationManager == null) return;
        Angles targetAngles = Angles.pos(targetPos);

        Booger.rotationManager.sync(
                targetAngles,
                SPEAR_ROTATION_PRIORITY,
                () -> {},
                AntiCheatModule.RotateMode.ONTICK,
                this,
                () -> isEnabled() && target != null && target.isAlive()
        );
    }

    private void maintainCharging(InteractionHand hand) {
        mc.options.keyUse.setDown(true);
        if (!mc.player.isUsingItem()) {
            if (mc.gameMode != null) {
                mc.gameMode.useItem(mc.player, hand);
            }
        }
    }

    private void stopCharging() {
        mc.options.keyUse.setDown(false);
        if (mc.gameMode != null && mc.player != null && mc.player.isUsingItem()) {
            mc.gameMode.releaseUsingItem(mc.player);
        }
        target = null;
        if (originalSlot != -1 && mc.player != null) {
            setSelectedSlot(originalSlot);
            originalSlot = -1;
        }
    }

    private void resetFlightInputs() {
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    private int getSelectedSlot() {
        return mc.player.getInventory().getSelectedSlot();
    }

    private void setSelectedSlot(int slot) {
        if (slot < 0 || slot > 8) return;
        mc.player.getInventory().setSelectedSlot(slot);
        if (mc.player.connection != null) {
            mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        }
    }

    private boolean isKineticSpear(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.has(DataComponents.KINETIC_WEAPON);
    }

    private int findSpearSlot() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (isKineticSpear(stack)) {
                return i;
            }
        }
        return -1;
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return false;
        if (entity instanceof Player player) {
            if (player == mc.player || player.isSpectator() || player.isCreative()) return false;

            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) return false;
        }
        return true;
    }

    private LivingEntity findTarget() {
        if (mc.level == null || mc.player == null) return null;
        double maxDistSq = targetRange.getValue() * targetRange.getValue();
        LivingEntity closestTarget = null;
        double closestDistSq = Double.MAX_VALUE;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Player player)) continue;

            if (!isValidTarget(player)) continue;

            double distSq = mc.player.distanceToSqr(player);
            if (distSq <= maxDistSq && distSq < closestDistSq) {
                closestDistSq = distSq;
                closestTarget = player;
            }
        }
        return closestTarget;
    }
}
