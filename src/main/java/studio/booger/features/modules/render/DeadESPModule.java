package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.DeathEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public class DeadESPModule extends Module {
    public static DeadESPModule INSTANCE;
    public enum Mode { Sleep, Alpha, Lightning }

    public final Setting<Boolean> cancelAnimation = bool("CancelAnimation", true);
    public final Setting<Mode> mode = mode("Mode", Mode.Sleep);
    public final Setting<Double> sleepTime = num("SleepTime", 2.5, 1.0, 30.0, 0.5);
    public final Setting<Double> sleepY = num("SleepY", 0.35, 0.0, 1.0, 0.05);
    public final Setting<Double> alphaTime = num("AlphaTime", 3.0, 0.5, 10.0, 0.1);
    public final Setting<Integer> lightningCount = num("LightningCount", 2, 1, 20, 1);

    private static final Map<Object, Integer> STATE_ALPHAS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private final List<DeadFake> fakes = new ArrayList<>();
    private final Set<Entity> fakeEntities =
            Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<UUID, PoseSnapshot> lastPoses = new HashMap<>();

    public DeadESPModule() {
        super("DeadESP", "Renders a ghost where a player died.", Category.RENDER);
        INSTANCE = this;
        sleepTime.setVisibility(v -> mode.getValue() == Mode.Sleep);
        sleepY.setVisibility(v -> mode.getValue() == Mode.Sleep);
        alphaTime.setVisibility(v -> mode.getValue() == Mode.Alpha);
        lightningCount.setVisibility(v -> mode.getValue() == Mode.Lightning);
    }

    public static boolean isFakeEntity(Entity entity) {
        return INSTANCE != null && INSTANCE.fakeEntities.contains(entity);
    }

    public static boolean shouldHideDeathState(LivingEntityRenderState state) {
        return INSTANCE != null && INSTANCE.isEnabled()
                && INSTANCE.cancelAnimation.getValue()
                && state.deathTime > 0.0f;
    }

    public static boolean shouldCancelDeathAnimation(LivingEntity entity) {
        return INSTANCE != null && INSTANCE.isEnabled()
                && INSTANCE.cancelAnimation.getValue()
                && entity instanceof Player
                && entity != mc.player
                && entity.isDeadOrDying();
    }

    public static Integer getStateAlpha(Object state) {
        return STATE_ALPHAS.get(state);
    }

    public static void markAlphaState(Entity entity, Object state, int alpha) {
        if (!isFakeEntity(entity)) return;
        STATE_ALPHAS.put(state, alpha);
    }

    @Override
    public void onEnable() {
        lastPoses.clear();
        fakes.clear();
        fakeEntities.clear();
    }

    @Override
    public void onDisable() {
        fakes.clear();
        fakeEntities.clear();
        lastPoses.clear();
    }

    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (!isEnabled() || nullCheck()) return;

        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            lastPoses.put(player.getUUID(), PoseSnapshot.capture(player));
        }

        fakes.removeIf(fake -> fake.expired() || fake.entity == null);
    }

    @Subscribe
    public void onDeath(DeathEvent event) {
        if (!isEnabled() || nullCheck()) return;
        if (!(event.getEntity() instanceof Player player) || player == mc.player) return;

        PoseSnapshot snapshot = lastPoses.get(player.getUUID());
        if (snapshot == null) snapshot = PoseSnapshot.capture(player);

        if (mode.getValue() == Mode.Lightning) {
            spawnLightning(snapshot, lightningCount.getValue());
            return;
        }

        DeadFake fake = mode.getValue() == Mode.Sleep
                ? DeadFake.sleep(snapshot, sleepTime.getValue(), sleepY.getValue())
                : DeadFake.alpha(snapshot, alphaTime.getValue());
        fakes.add(fake);
        fakeEntities.add(fake.entity);
    }

    private static void spawnLightning(PoseSnapshot snapshot, int count) {
        int amount = Math.max(1, count);
        for (int i = 0; i < amount; i++) {
            double x = snapshot.x + (mc.level.random.nextDouble() - 0.5) * 1.2;
            double z = snapshot.z + (mc.level.random.nextDouble() - 0.5) * 1.2;
            LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, mc.level);
            bolt.setPos(x, snapshot.y, z);
            bolt.setVisualOnly(true);
            mc.level.addEntity(bolt);
        }
    }

    public static void onSubmitEntities(PoseStack pose, CameraRenderState cameraState,
                                        SubmitNodeCollector collector) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || nullCheck()) return;
        if (INSTANCE.fakes.isEmpty()) return;

        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        Vec3 camera = cameraState.pos != null ? cameraState.pos
                : mc.gameRenderer.getMainCamera().position();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        for (DeadFake fake : INSTANCE.fakes) {
            if (fake.expired()) continue;
            int alpha = fake.alpha();
            if (alpha <= 0) continue;

            EntityRenderState state = dispatcher.extractEntity(fake.entity, partial);
            markAlphaState(fake.entity, state, alpha);
            dispatcher.submit(state, cameraState,
                    fake.entity.getX() - camera.x,
                    fake.entity.getY() - camera.y,
                    fake.entity.getZ() - camera.z,
                    pose, collector);
        }
    }

    private record PoseSnapshot(
            GameProfile profile,
            double x, double y, double z,
            float yaw, float pitch, float headYaw, float bodyYaw,
            Pose pose, boolean sneaking, boolean sprinting, boolean onGround,
            ItemStack mainHand, ItemStack offHand) {

        private static PoseSnapshot capture(Player player) {
            return new PoseSnapshot(
                    player.getGameProfile(),
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot(), player.getYHeadRot(), player.yBodyRot,
                    player.getPose(), player.isShiftKeyDown(), player.isSprinting(), player.onGround(),
                    player.getMainHandItem().copy(), player.getOffhandItem().copy());
        }
    }

    private static final class DeadFake {
        private final RemotePlayer entity;
        private final long createdAt;
        private final long expiresAt;
        private final long alphaDurationMs;
        private final boolean alphaMode;

        private DeadFake(RemotePlayer entity, long createdAt, long expiresAt,
                         long alphaDurationMs, boolean alphaMode) {
            this.entity = entity;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.alphaDurationMs = alphaDurationMs;
            this.alphaMode = alphaMode;
        }

        private static DeadFake sleep(PoseSnapshot snapshot, double seconds, double yOffset) {
            long now = System.currentTimeMillis();
            RemotePlayer ghost = createGhost(snapshot);
            ghost.setPose(Pose.SLEEPING);
            ghost.setPos(snapshot.x, snapshot.y + yOffset, snapshot.z);
            long lifetime = (long) Math.max(1.0, seconds * 1000.0);
            return new DeadFake(ghost, now, now + lifetime, 0L, false);
        }

        private static DeadFake alpha(PoseSnapshot snapshot, double alphaSeconds) {
            long now = System.currentTimeMillis();
            RemotePlayer ghost = createGhost(snapshot);
            long duration = (long) Math.max(1.0, alphaSeconds * 1000.0);
            return new DeadFake(ghost, now, now + duration, duration, true);
        }

        private static RemotePlayer createGhost(PoseSnapshot snapshot) {
            ClientLevel level = (ClientLevel) mc.level;
            GameProfile original = snapshot.profile;

            GameProfile profile = new GameProfile(original.id(), "", original.properties());
            RemotePlayer ghost = new RemotePlayer(level, profile);
            ghost.setPos(snapshot.x, snapshot.y, snapshot.z);
            ghost.xOld = ghost.getX();
            ghost.yOld = ghost.getY();
            ghost.zOld = ghost.getZ();
            ghost.setYRot(snapshot.yaw);
            ghost.setXRot(snapshot.pitch);
            ghost.setYHeadRot(snapshot.headYaw);
            ghost.setYBodyRot(snapshot.bodyYaw);
            ghost.yRotO = ghost.getYRot();
            ghost.xRotO = ghost.getXRot();
            ghost.yHeadRotO = ghost.getYHeadRot();
            ghost.yBodyRotO = ghost.yBodyRot;
            ghost.setPose(snapshot.pose);
            ghost.setShiftKeyDown(snapshot.sneaking);
            ghost.setSprinting(snapshot.sprinting);
            ghost.setOnGround(snapshot.onGround);
            ghost.setItemInHand(InteractionHand.MAIN_HAND, snapshot.mainHand);
            ghost.setItemInHand(InteractionHand.OFF_HAND, snapshot.offHand);
            ghost.setCustomNameVisible(false);

            ghost.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            ghost.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            ghost.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            ghost.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            return ghost;
        }

        private boolean expired() {
            return System.currentTimeMillis() >= expiresAt;
        }

        private int alpha() {
            if (!alphaMode) return 255;
            long elapsed = System.currentTimeMillis() - createdAt;
            if (elapsed < 0) return 255;
            if (elapsed >= alphaDurationMs) return 0;

            double t = elapsed / (double) alphaDurationMs;
            double value;
            if (t < 1.0 / 3.0) {
                value = lerp(191.0, 64.0, t * 3.0);
            } else if (t < 2.0 / 3.0) {
                value = lerp(64.0, 191.0, (t - 1.0 / 3.0) * 3.0);
            } else {
                value = lerp(191.0, 0.0, (t - 2.0 / 3.0) * 3.0);
            }
            return Math.max(0, Math.min(255, (int) Math.round(value)));
        }

        private static double lerp(double from, double to, double t) {
            return from + (to - from) * Math.max(0.0, Math.min(1.0, t));
        }
    }
}
