package studio.booger.features.modules.combat.AutoCrystal.prediction;

import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class RemotePredictionState {
    public static final int SNAPSHOT_COUNT = 7;

    private static final long INVALID_DELTA_RESET_MS = 100L;
    private static final long STALE_RESET_MS = 150L;
    private static final double MAX_DELTA_SQR = 9.0;
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;

    private final Tracker[] trackers = new Tracker[SNAPSHOT_COUNT];
    private long lastLerp;
    private Vec3 lastNetworkTarget;

    public void acceptTarget(RemotePlayer player, Vec3 previousTarget, Vec3 target, double factor, long now) {
        if (player == null || !finite(previousTarget) || !finite(target)) return;

        Vec3 delta = target.subtract(previousTarget).scale(sanitizeFactor(factor));
        boolean invalidDelta = delta.lengthSqr() == 0.0 || delta.lengthSqr() > MAX_DELTA_SQR;
        boolean oldLerp = now - lastLerp >= INVALID_DELTA_RESET_MS;
        lastLerp = now;
        lastNetworkTarget = target;

        if (invalidDelta) {

            if (oldLerp) rebaseWithoutPrediction(player, target);
            return;
        }

        Tracker previous = null;
        for (int index = 0; index < trackers.length; index++) {
            Tracker tracker = trackerAt(player, index);
            if (tracker == null) return;

            tracker.lastPrediction = now;
            if (previous == null) {
                tracker.player.syncPose(player);
                tracker.player.moveTo(target);
                tracker.player.setDeltaMovement(delta);
                tracker.player.setOnGround(true);
            } else {
                tracker.player.copyStateFrom(previous.player);
            }

            Vec3 velocity = tracker.player.getDeltaMovement();
            double y = tracker.player.onGround()
                    ? -GRAVITY * DRAG
                    : (velocity.y - GRAVITY) * DRAG;

            tracker.player.setDeltaMovement(delta.x, y, delta.z);
            tracker.player.moveOneTick(tracker.player.getDeltaMovement());
            previous = tracker;
        }
    }

    public void reset(RemotePlayer player, Vec3 target, long now) {
        if (player == null || !finite(target)) return;
        lastNetworkTarget = target;
        lastLerp = now;
        rebaseWithoutPrediction(player, target);
    }

    public void resetIfStale(RemotePlayer player, long now) {
        if (player == null) return;

        Vec3 target = player.getInterpolation() == null ? null : player.getInterpolation().position();
        if (!finite(target)) target = lastNetworkTarget;
        if (!finite(target)) return;

        for (Tracker tracker : trackers) {
            if (tracker == null || now - tracker.lastPrediction < STALE_RESET_MS) break;

            tracker.player.syncPose(player);
            tracker.player.setDeltaMovement(Vec3.ZERO);
            tracker.player.moveTo(target);
        }
    }

    public Snapshot snapshot(int ticks) {
        if (ticks <= 0) return null;
        return snapshotAtIndex(Math.min(ticks - 1, trackers.length - 1));
    }

    public Snapshot snapshotAtIndex(int index) {
        if (index < 0 || index >= trackers.length || trackers[index] == null) return null;
        Tracker tracker = trackers[index];
        return new Snapshot(tracker.player.getBoundingBox(), tracker.player.getDeltaMovement(),
                tracker.player.onGround(), tracker.lastPrediction);
    }

    public static AABB simulateLocalLatency(Player source) {
        return simulateLocal(source, RemotePredictionTracker.latencyTicks());
    }

    public static AABB simulateLocal(Player source, int ticks) {
        PredictionPlayer prediction = PredictionPlayer.create(source);
        if (prediction == null || ticks <= 0) {
            return source == null ? new AABB(Vec3.ZERO, Vec3.ZERO) : source.getBoundingBox();
        }

        Vec3 input = new Vec3(source.xxa, source.yya, source.zza);
        for (int tick = 0; tick < Math.max(0, Math.min(ticks, 16)); tick++) {
            prediction.travelWithInput(input);
        }
        return prediction.getBoundingBox();
    }

    public static List<Vec3> simulateLocalPath(Player source, int ticks) {
        PredictionPlayer prediction = PredictionPlayer.create(source);
        if (prediction == null || ticks <= 0) return List.of();

        Vec3 input = new Vec3(source.xxa, source.yya, source.zza);
        List<Vec3> positions = new ArrayList<>(Math.min(ticks, 16) + 1);
        positions.add(prediction.position());
        for (int tick = 0; tick < Math.max(0, Math.min(ticks, 16)); tick++) {
            prediction.travelWithInput(input);
            positions.add(prediction.position());
        }
        return List.copyOf(positions);
    }

    private Tracker trackerAt(RemotePlayer source, int index) {
        Tracker tracker = trackers[index];
        if (tracker != null) return tracker;

        PredictionPlayer prediction = PredictionPlayer.create(source);
        if (prediction == null) return null;
        tracker = new Tracker(prediction);
        trackers[index] = tracker;
        return tracker;
    }

    private void rebaseWithoutPrediction(RemotePlayer source, Vec3 target) {
        for (int index = 0; index < trackers.length; index++) {
            Tracker tracker = trackerAt(source, index);
            if (tracker != null) {
                tracker.player.syncPose(source);
                tracker.player.moveTo(target);
            }
        }
    }

    private static boolean finite(Vec3 value) {
        return value != null
                && Double.isFinite(value.x)
                && Double.isFinite(value.y)
                && Double.isFinite(value.z);
    }

    private static double sanitizeFactor(double factor) {
        return Double.isFinite(factor) ? Math.max(0.1, Math.min(factor, 3.0)) : 1.0;
    }

    public record Snapshot(AABB box, Vec3 velocity, boolean onGround, long lastPrediction) {
        public Vec3 position() {
            return new Vec3((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
        }
    }

    private static final class Tracker {
        private final PredictionPlayer player;
        private long lastPrediction;

        private Tracker(PredictionPlayer player) {
            this.player = player;
        }
    }
}
