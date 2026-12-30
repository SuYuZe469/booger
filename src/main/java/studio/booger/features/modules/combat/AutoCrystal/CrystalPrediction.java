package studio.booger.features.modules.combat.AutoCrystal;

import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionState;
import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class CrystalPrediction {
    public static final int MAX_TICKS = RemotePredictionState.SNAPSHOT_COUNT;
    private static final int LOCAL_MAX_TICKS = 50;
    private static final double EPSILON_SQR = 1.0E-8;

    private CrystalPrediction() {
    }

    public static AABB predict(Level level, Player player, int ticks, Settings settings) {
        if (player == null) return new AABB(Vec3.ZERO, Vec3.ZERO);
        if (ticks <= 0) return player.getBoundingBox();

        if (RemotePredictionTracker.isTrackableRemote(player)) {
            AABB tracked = RemotePredictionTracker.box(player, normalizeRemoteTicks(ticks));
            return tracked == null ? player.getBoundingBox() : tracked;
        }

        return predictLocal(level, player, ticks, settings);
    }

    public static boolean hasTrackedSnapshot(Player player, int ticks) {
        return RemotePredictionTracker.isTrackableRemote(player)
                && RemotePredictionTracker.snapshot(player, normalizeRemoteTicks(ticks)) != null;
    }

    public static List<PredictionPath> paths(Level level, Player localPlayer, boolean includeSelf,
                                             int ticks, Settings settings, double range) {
        return collectPaths(level, localPlayer, includeSelf, ticks, settings, range, true, false, false);
    }

    public static List<PredictionPath> facingPaths(Level level, Player localPlayer, boolean includeSelf,
                                                    int ticks, Settings settings, double range,
                                                    boolean targetVelocity) {
        return collectPaths(level, localPlayer, includeSelf, ticks, settings, range,
                !targetVelocity, true, targetVelocity);
    }

    private static List<PredictionPath> collectPaths(Level level, Player localPlayer, boolean includeSelf,
                                                      int ticks, Settings settings, double range,
                                                      boolean useTrackedRemote, boolean facingDirection,
                                                      boolean targetVelocity) {
        if (level == null || localPlayer == null || ticks <= 0 || range <= 0.0) return List.of();

        List<PredictionPath> paths = new ArrayList<>();
        for (Player player : level.getEntitiesOfClass(Player.class,
                localPlayer.getBoundingBox().inflate(range), Entity::isAlive)) {
            if (player.isSpectator() || (player == localPlayer && !includeSelf)) continue;

            List<Vec3> positions = useTrackedRemote && RemotePredictionTracker.isTrackableRemote(player)
                    ? RemotePredictionTracker.path(player, normalizeRemoteTicks(ticks))
                    : velocityPath(player, ticks, settings, facingDirection,
                    targetVelocity && player != localPlayer);
            if (positions.size() > 1) {
                paths.add(new PredictionPath(player.getUUID(), player.getId(), List.copyOf(positions)));
            }
        }
        return List.copyOf(paths);
    }

    private static AABB predictLocal(Level level, Player player, int ticks, Settings settings) {
        if (level == null) return player.getBoundingBox();

        return ticks >= RemotePredictionTracker.LATENCY_TICKS
                ? RemotePredictionState.simulateLocalLatency(player)
                : RemotePredictionState.simulateLocal(player, ticks);
    }

    private static List<Vec3> velocityPath(Player player, int ticks, Settings settings,
                                           boolean facingDirection, boolean targetVelocity) {
        List<Vec3> positions = new ArrayList<>(Math.min(ticks, LOCAL_MAX_TICKS) + 1);
        AABB box = player.getBoundingBox();
        positions.add(player.position());
        int limit = Math.min(Math.max(ticks, 0), LOCAL_MAX_TICKS);
        for (int tick = 0; tick < limit; tick++) {
            Vec3 requested = localMove(player, tick, settings);
            if (facingDirection) requested = facingMove(player, requested, targetVelocity);
            if (requested == null || !finite(requested)) break;
            Vec3 resolved = collide(player.level(), player, box, requested);
            if (!finite(resolved)) break;
            box = box.move(resolved);
            Vec3 position = boxPosition(box);
            if (positions.get(positions.size() - 1).distanceToSqr(position) > EPSILON_SQR) {
                positions.add(position);
            }
        }
        return positions;
    }

    private static int normalizeRemoteTicks(int ticks) {
        return ticks >= RemotePredictionTracker.LATENCY_TICKS
                ? RemotePredictionTracker.LATENCY_TICKS
                : Math.max(0, Math.min(ticks, RemotePredictionState.SNAPSHOT_COUNT));
    }

    private static Vec3 facingMove(Player player, Vec3 velocity, boolean targetVelocity) {
        if (velocity == null || targetVelocity) return Vec3.ZERO;

        double horizontalSpeed = Math.hypot(velocity.x, velocity.z);
        if (horizontalSpeed <= EPSILON_SQR) return new Vec3(0.0, velocity.y, 0.0);

        double yaw = Math.toRadians(player.getYRot() + 90.0f);
        return new Vec3(Math.cos(yaw) * horizontalSpeed, velocity.y,
                Math.sin(yaw) * horizontalSpeed);
    }

    private static Vec3 localMove(Player player, int tick, Settings settings) {
        Vec3 velocity = player.getDeltaMovement();
        if (!finite(velocity)) return null;

        double y = velocity.y > 0.0
                ? velocity.y * settings.yPlusFactor()
                : velocity.y * settings.yMinusFactor();
        if (settings.gravity()) {
            y = velocity.y - 0.04 * settings.gravityFactor() * tick;
        }
        return new Vec3(velocity.x, y, velocity.z);
    }

    private static Vec3 collide(Level level, Player player, AABB box, Vec3 requested) {
        if (level == null || requested.lengthSqr() <= EPSILON_SQR) return requested;
        return Entity.collideBoundingBox(player, requested, box, level,
                new ArrayList<>(level.getEntityCollisions(player, box.expandTowards(requested))));
    }

    private static Vec3 boxPosition(AABB box) {
        return new Vec3((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
    }

    private static boolean finite(Vec3 vector) {
        return vector != null
                && Double.isFinite(vector.x)
                && Double.isFinite(vector.y)
                && Double.isFinite(vector.z);
    }

    public record Settings(boolean gravity, double gravityFactor, double yPlusFactor, double yMinusFactor) {
        public Settings {
            gravityFactor = sanitize(gravityFactor);
            yPlusFactor = sanitize(yPlusFactor);
            yMinusFactor = sanitize(yMinusFactor);
        }

        private static double sanitize(double value) {
            return Double.isFinite(value) ? Math.max(0.0, Math.min(value, 5.0)) : 1.0;
        }
    }

    public record PredictionPath(UUID playerId, int entityId, List<Vec3> positions) {
    }
}
