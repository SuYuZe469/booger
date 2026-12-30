package studio.booger.features.modules.player;

import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class AutoPotModule extends Module {

    public static final int ROTATION_PRIORITY = 1_000;

    public final Setting<Double> delay = num("Delay", 0.3, 0.0, 60.0, 0.1);
    public final Setting<Boolean> speed = bool("Speed", false);
    public final Setting<Boolean> resistance = bool("Resistance", true);
    public final Setting<Boolean> strength = bool("Strength", false);
    public final Setting<Boolean> slowFalling = bool("SlowFalling", false);
    public final Setting<Double> frontTick = num("FrontTick", 30.0, 1.0, 100.0, 1.0);
    public final Setting<Boolean> usingPause = bool("UsingPause", false);
    public final Setting<Boolean> onlyGround = bool("OnlyGround", true);
    public final Setting<Double> groundRange = num("GroundRange", 2.5, 0.0, 10.0, 0.1);
    public final Setting<Boolean> inventorySwap = bool("InventorySwap", true);
    public final Setting<Boolean> fuckScreen = bool("FuckScreen", true);
    public final Setting<Boolean> delayCast = bool("DelayCast", false);
    public final Setting<Double> castDelay = num("CastDelay", 2.0, 1.0, 10.0, 1.0);
    public final Setting<Boolean> smartPitch = bool("SmartPitch", true);
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.SMOOTH);

    private final Timer delayTimer = new Timer();
    private Holder<MobEffect> pendingPotion;
    private int castTick;
    private boolean throwing;
    private boolean waitingForRotation;

    public AutoPotModule() {
        super("AutoPot", "Automatically throws splash potions.", Category.PLAYER);
        groundRange.setParent(onlyGround);
        castDelay.setParent(delayCast);
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? ROTATION_PRIORITY : 0;
    }

    @Override
    public void onDisable() {
        pendingPotion = null;
        castTick = 0;
        throwing = false;
        waitingForRotation = false;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revert();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        throwing = false;

        if (pendingPotion != null) {
            throwing = true;
            if (waitingForRotation) return;
            if (castTick > 0) {
                castTick--;
                return;
            }
            if (onlyGround.getValue() && !isWithinGroundRange()) return;
            executeThrow(pendingPotion);
            return;
        }

        if (!delayTimer.passedMs((long) (delay.getValue() * 1000.0))) return;
        if (!isInventoryContext()) return;
        if (onlyGround.getValue() && !isWithinGroundRange()) return;
        if (usingPause.getValue() && mc.player.isUsingItem()) return;

        if (resistance.getValue() && needsEffect(MobEffects.RESISTANCE, true, 2) && tryThrow(MobEffects.RESISTANCE)) return;
        if (speed.getValue() && needsEffect(MobEffects.SPEED, false, 0) && tryThrow(MobEffects.SPEED)) return;
        if (strength.getValue() && needsEffect(MobEffects.STRENGTH, false, 0) && tryThrow(MobEffects.STRENGTH)) return;
        if (slowFalling.getValue() && needsEffect(MobEffects.SLOW_FALLING, false, 0)) tryThrow(MobEffects.SLOW_FALLING);
    }

    private boolean needsEffect(Holder<MobEffect> effect, boolean checkAmplifier, int minimumAmplifier) {
        MobEffectInstance instance = mc.player.getEffect(effect);
        if (instance == null) return true;
        if (checkAmplifier && instance.getAmplifier() < minimumAmplifier) return true;
        return instance.getDuration() <= frontTick.getValue().intValue() + 2;
    }

    private boolean tryThrow(Holder<MobEffect> effect) {
        if (findPotion(effect) == -1 && (!inventorySwap.getValue() || findPotionInventorySlot(effect) == -1)) return false;
        if (delayCast.getValue()) {
            pendingPotion = effect;
            castTick = castDelay.getValue().intValue();
            throwing = true;
        } else {
            pendingPotion = effect;
            executeThrow(effect);
        }
        return true;
    }

    private void executeThrow(Holder<MobEffect> effect) {
        RotateMode mode = resolveRotateMode();
        Angles targetAngles = calculateTargetAngles();

        Runnable throwPotion = () -> {
            try {
                throwPotion(effect, targetAngles);
            } finally {
                pendingPotion = null;
                castTick = 0;
                throwing = false;
                waitingForRotation = false;
                if (Booger.rotationManager != null && (mode == RotateMode.SMOOTH || mode == RotateMode.ONTICK)) {
                    Booger.rotationManager.cancel(this);
                }
            }
        };

        if (mode == RotateMode.NONE) {
            throwPotion.run();
        } else if (mode == RotateMode.C06) {
            Booger.rotationManager.rotateC06(targetAngles, ROTATION_PRIORITY, throwPotion);
        } else {
            waitingForRotation = true;
            Booger.rotationManager.sync(targetAngles, ROTATION_PRIORITY, throwPotion, mode.toClientMode(), this,
                    () -> isEnabled() && pendingPotion == effect);
        }
    }

    private void throwPotion(Holder<MobEffect> effect, Angles angles) {
        if (onlyGround.getValue() && !isWithinGroundRange()) return;

        boolean used = false;
        if (inventorySwap.getValue() && findPotionInventorySlot(effect) != -1
                && Booger.switchManager.switchTo(stack -> isPotionWithEffect(stack, effect), AntiCheatModule.SwitchMode.INVENTORY)) {
            try {
                sendPotionUse(angles);
                used = true;
            } finally {
                Booger.switchManager.revert();
            }
        }
        if (!used && findPotion(effect) != -1
                && Booger.switchManager.switchTo(stack -> isPotionWithEffect(stack, effect), AntiCheatModule.SwitchMode.SILENT)) {
            try {
                sendPotionUse(angles);
            } finally {
                Booger.switchManager.revert();
            }
        }
        delayTimer.reset();
    }

    private boolean isWithinGroundRange() {
        if (mc.player.onGround()) return true;

        double range = groundRange.getValue();
        if (range <= 0.0 || mc.level == null) return false;

        double feetY = mc.player.getBoundingBox().minY;
        Vec3 start = new Vec3(mc.player.getX(), feetY + 1.0E-4, mc.player.getZ());
        Vec3 end = new Vec3(mc.player.getX(), feetY - range, mc.player.getZ());
        HitResult hit = mc.level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (!(hit instanceof BlockHitResult) || hit.getType() != HitResult.Type.BLOCK) return false;

        double distance = feetY - hit.getLocation().y;
        return distance >= -1.0E-4 && distance <= range + 1.0E-4;
    }

    private void sendPotionUse(Angles angles) {
        if (fuckScreen.getValue()) {
            mc.player.connection.send(new ServerboundContainerClosePacket(mc.player.containerMenu.containerId));
        }

        mc.player.connection.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 0, angles.yRot(), angles.xRot()));
    }

    private Angles calculateTargetAngles() {
        float defaultYaw = mc.player.getYRot();
        if (!smartPitch.getValue() || mc.level == null) {
            return new Angles(defaultYaw, 90.0f);
        }

        Vec3 eyePos = mc.player.getEyePosition();
        double feetY = mc.player.getY();

        AABB scanBox = mc.player.getBoundingBox().inflate(1.5, 0.0, 1.5).expandTowards(0, -2.0, 0);
        BlockPos minPos = BlockPos.containing(scanBox.minX, scanBox.minY, scanBox.minZ);
        BlockPos maxPos = BlockPos.containing(scanBox.maxX, scanBox.maxY, scanBox.maxZ);

        Vec3 bestTarget = null;
        double bestScore = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(minPos, maxPos)) {
            VoxelShape shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
            if (shape.isEmpty()) continue;

            AABB box = shape.bounds().move(pos);

            for (Direction direction : Direction.values()) {
                if (direction == Direction.DOWN) continue;

                Vec3 faceCenter = getFaceCenter(box, direction);

                HitResult clipResult = mc.level.clip(new ClipContext(
                        eyePos, faceCenter, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));

                if (clipResult.getType() == HitResult.Type.BLOCK) {
                    BlockHitResult blockHit = (BlockHitResult) clipResult;
                    if (!blockHit.getBlockPos().equals(pos)) {
                        continue;
                    }
                } else if (clipResult.getType() != HitResult.Type.MISS) {
                    continue;
                }

                double score = evaluateTargetScore(direction, faceCenter, feetY);
                if (score < bestScore) {
                    bestScore = score;
                    bestTarget = faceCenter;
                }
            }
        }

        if (bestTarget == null) {
            return new Angles(defaultYaw, 90.0f);
        }

        return Angles.pos(bestTarget);
    }

    private static Vec3 getFaceCenter(AABB box, Direction direction) {
        return switch (direction) {
            case UP -> new Vec3((box.minX + box.maxX) / 2.0, box.maxY, (box.minZ + box.maxZ) / 2.0);
            case NORTH -> new Vec3((box.minX + box.maxX) / 2.0, (box.minY + box.maxY) / 2.0, box.minZ);
            case SOUTH -> new Vec3((box.minX + box.maxX) / 2.0, (box.minY + box.maxY) / 2.0, box.maxZ);
            case WEST -> new Vec3(box.minX, (box.minY + box.maxY) / 2.0, (box.minZ + box.maxZ) / 2.0);
            case EAST -> new Vec3(box.maxX, (box.minY + box.maxY) / 2.0, (box.minZ + box.maxZ) / 2.0);
            case DOWN -> new Vec3((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
        };
    }

    private double evaluateTargetScore(Direction direction, Vec3 faceCenter, double feetY) {
        double distSq = faceCenter.distanceToSqr(mc.player.getX(), feetY, mc.player.getZ());
        double basePriority;

        if (direction == Direction.UP) {
            if (faceCenter.y <= feetY + 0.1 && faceCenter.y >= feetY - 0.6) {
                basePriority = 0.0;
            } else {
                basePriority = 100.0;
            }
        } else {
            basePriority = 500.0;
        }

        return basePriority + distSq;
    }

    private RotateMode resolveRotateMode() {
        if (rotateMode.getValue() != RotateMode.DEFAULT) return rotateMode.getValue();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        if (settings == null) return RotateMode.NONE;
        return switch (settings.rotateMode.getValue()) {
            case NONE -> RotateMode.NONE;
            case SMOOTH -> RotateMode.SMOOTH;
            case ONTICK -> RotateMode.ONTICK;
            case C06 -> RotateMode.C06;
        };
    }

    private boolean isInventoryContext() {
        return mc.screen == null || mc.screen instanceof OptionsScreen || mc.screen instanceof ChatScreen
                || mc.screen instanceof InventoryScreen || mc.screen instanceof PauseScreen;
    }

    private static boolean isPotionWithEffect(ItemStack stack, Holder<MobEffect> effect) {
        if (!stack.is(Items.SPLASH_POTION)) return false;
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        for (MobEffectInstance potionEffect : contents.getAllEffects()) {
            if (potionEffect.getEffect() == effect) return true;
        }
        return false;
    }

    public static int findPotion(Holder<MobEffect> effect) {
        for (int slot = 0; slot < 9; slot++) {
            if (isPotionWithEffect(mc.player.getInventory().getItem(slot), effect)) return slot;
        }
        return -1;
    }

    public static int findPotionInventorySlot(Holder<MobEffect> effect) {
        for (int slot = 35; slot >= 9; slot--) {
            if (isPotionWithEffect(mc.player.getInventory().getItem(slot), effect)) return slot;
        }
        return -1;
    }

    public boolean isActivelyThrowing() {
        return throwing || pendingPotion != null;
    }

    @Override
    public String getInfo() {
        if (pendingPotion != null) return "Throwing";
        return throwing ? "Active" : null;
    }

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;

        private AntiCheatModule.RotateMode toClientMode() {
            return this == SMOOTH ? AntiCheatModule.RotateMode.SMOOTH : AntiCheatModule.RotateMode.ONTICK;
        }
    }
}
