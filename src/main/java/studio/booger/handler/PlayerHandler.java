package studio.booger.handler;

import studio.booger.Booger;
import studio.booger.event.Stage;
import studio.booger.event.impl.entity.JumpDelayEvent;
import studio.booger.event.impl.entity.SlowDownEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.entity.player.UpdateWalkingPlayerEvent;
import studio.booger.features.modules.movement.ElytraFlyModule;
import studio.booger.features.modules.movement.NoPushModule;
import studio.booger.features.modules.movement.NoSlowModule;
import studio.booger.features.modules.movement.ScaffoldModule;
import studio.booger.features.modules.player.GhostHandModule;
import studio.booger.features.modules.player.NoEffectModule;
import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.HitResult;

import static studio.booger.util.traits.Util.EVENT_BUS;

public class PlayerHandler {

    public static HitResult handleGhostHandRaycast(LocalPlayer player, Entity cameraEntity, float partialTick) {
        if (GhostHandModule.ignoresEntities()) {
            return cameraEntity.pick(player.blockInteractionRange(), partialTick, false);
        }
        return null;
    }

    public static boolean handleBlockPush() {
        return NoPushModule.isActive();
    }

    public static float handleNoSlowMultiplier(LocalPlayer player, float original) {
        SlowDownEvent slowdown = new SlowDownEvent(original);
        EVENT_BUS.post(slowdown);
        float result = slowdown.getFactor();

        NoSlowModule module = Booger.moduleManager == null ? null : Booger.moduleManager.getModuleByClass(NoSlowModule.class);
        if (module != null && module.isEnabled() && player.isUsingItem()) {
            var stack = player.getUseItem();
            if ((stack.has(net.minecraft.core.component.DataComponents.FOOD) && module.food.getValue())
                    || (stack.has(net.minecraft.core.component.DataComponents.WEAPON) && module.sword.getValue())) {
                return 1.0f;
            }
        }
        return result;
    }

    public static boolean handleNoSlowFlag(LocalPlayer player, boolean original) {
        NoSlowModule module = Booger.moduleManager == null ? null : Booger.moduleManager.getModuleByClass(NoSlowModule.class);
        if (module != null && module.isEnabled() && player.isUsingItem()) {
            var stack = player.getUseItem();
            if ((stack.has(net.minecraft.core.component.DataComponents.FOOD) && module.food.getValue())
                    || (stack.has(net.minecraft.core.component.DataComponents.WEAPON) && module.sword.getValue())) {
                return false;
            }
        }
        return original;
    }

    public static void handleTickPre(LocalPlayer player) {
        RemotePredictionTracker.tick(player);
        EVENT_BUS.post(new TickEvent.Pre());
    }

    public static void handleTickPost() {
        EVENT_BUS.post(new TickEvent.Post());
    }

    public static void handleSendPositionPre(LocalPlayer player) {
        EVENT_BUS.post(new UpdateWalkingPlayerEvent(Stage.PRE));
        if (Booger.rotationManager != null) {
            Booger.rotationManager.pushPacketRotation(player);
        }
    }

    public static void handleSendPositionPost(LocalPlayer player) {
        EVENT_BUS.post(new UpdateWalkingPlayerEvent(Stage.POST));
        if (Booger.rotationManager != null) {
            Booger.rotationManager.popPacketRotation(player);
        }
    }

    public static Boolean handleHasEffect(Object entity, Holder<MobEffect> effect) {
        if (!(entity instanceof LocalPlayer)) return null;

        if (effect.value() == MobEffects.SLOW_FALLING.value() && NoEffectModule.disablesSlowFalling()) {
            return false;
        } else if (effect.value() == MobEffects.LEVITATION.value() && NoEffectModule.disablesLevitation()) {
            return false;
        } else if (effect.value() == MobEffects.SLOWNESS.value() && NoEffectModule.disablesSlowness()) {
            return false;
        }
        return null;
    }

    public static Integer handleElytraFlyNoAnimationTicks(Object entity) {
        return null;
    }

    public static EntityDimensions handleElytraFlyNoAnimationDimensions(Object entity) {
        return null;
    }

    public static int handleJumpDelayTick(Object entity, int currentDelay) {
        if (!(entity instanceof LocalPlayer)) return currentDelay;
        JumpDelayEvent event = new JumpDelayEvent(currentDelay);
        EVENT_BUS.post(event);
        return event.getDelay();
    }

    public static boolean handleSyncJumpPre(Object entity) {
        if (entity instanceof LocalPlayer && ScaffoldModule.shouldDelayTowerJump()) {
            return true;
        }

        if (entity instanceof LocalPlayer player && Booger.rotationManager != null) {
            Booger.rotationManager.pushMoveFixRotation(player);
        }
        return false;
    }

    public static void handleSyncJumpPost(Object entity) {
        if (entity instanceof LocalPlayer player && Booger.rotationManager != null) {
            Booger.rotationManager.popMoveFixRotation(player);
        }
    }
}
