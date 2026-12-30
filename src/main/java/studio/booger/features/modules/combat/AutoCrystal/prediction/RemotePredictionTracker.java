package studio.booger.features.modules.combat.AutoCrystal.prediction;

import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.misc.FakePlayerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class RemotePredictionTracker {
    public static final double TRACK_RANGE_SQR = 400.0;

    public static final int LATENCY_TICKS = RemotePredictionState.SNAPSHOT_COUNT;

    private RemotePredictionTracker() {
    }

    public static boolean isTrackableRemote(Player player) {
        return stateFor(player) != null;
    }

    public static void capture(RemotePlayer player, Vec3 previousTarget, Vec3 target) {
        Minecraft minecraft = Minecraft.getInstance();
        RemotePredictionState state = stateFor(player);
        if (player == null || minecraft.player == null || minecraft.level == null
                || !AntiCheatModule.predictionEnabled()
                || player.level() != minecraft.level
                || player.distanceToSqr(minecraft.player) > TRACK_RANGE_SQR
                || state == null) {
            return;
        }
        state.acceptTarget(player, previousTarget, target,
                AntiCheatModule.predictionFactor(), millis());
    }

    public static void reset(RemotePlayer player, Vec3 target) {
        Minecraft minecraft = Minecraft.getInstance();
        RemotePredictionState state = stateFor(player);
        if (player == null || minecraft.player == null || minecraft.level == null
                || !AntiCheatModule.predictionEnabled()
                || player.level() != minecraft.level
                || player.distanceToSqr(minecraft.player) > TRACK_RANGE_SQR
                || state == null) {
            return;
        }

        state.reset(player, target, millis());
    }

    public static void tick(LocalPlayer localPlayer) {
        if (localPlayer == null || localPlayer.level() == null) return;
        long now = millis();
        for (Player player : localPlayer.level().players()) {
            if (player instanceof RemotePlayer remote) {
                RemotePredictionState state = stateFor(remote);
                if (state != null) state.resetIfStale(remote, now);
            }
        }
    }

    public static RemotePredictionState.Snapshot snapshot(Player player, int ticks) {
        if (!AntiCheatModule.predictionEnabled()) return null;
        RemotePredictionState state = stateFor(player);
        if (state == null) return null;
        if (ticks == LATENCY_TICKS) return latencySnapshot(state);
        return state.snapshot(ticks);
    }

    public static AABB box(Player player, int ticks) {
        RemotePredictionState.Snapshot snapshot = snapshot(player, ticks);
        return snapshot == null ? null : snapshot.box();
    }

    public static List<Vec3> path(Player player, int ticks) {
        if (!AntiCheatModule.predictionEnabled()) {
            return List.of();
        }

        RemotePredictionState state = stateFor(player);
        if (state == null) return List.of();
        int limit = ticks == LATENCY_TICKS ? RemotePredictionState.SNAPSHOT_COUNT
                : Math.max(0, Math.min(ticks, RemotePredictionState.SNAPSHOT_COUNT));
        List<Vec3> points = new ArrayList<>(limit + 1);
        points.add(player.position());
        for (int index = 0; index < limit; index++) {
            RemotePredictionState.Snapshot snapshot = state.snapshotAtIndex(index);
            if (snapshot != null) points.add(snapshot.position());
        }
        return List.copyOf(points);
    }

    public static RemotePredictionState.Snapshot latencySnapshot(Player player) {
        if (!AntiCheatModule.predictionEnabled()) return null;
        RemotePredictionState state = stateFor(player);
        return state == null ? null : latencySnapshot(state);
    }

    private static RemotePredictionState stateFor(Player player) {
        if (!(player instanceof RemotePlayer)
                || FakePlayerModule.isFakePlayer(player)
                || !(player instanceof RemotePredictionAccess access)) {
            return null;
        }
        return access.booger$getRemotePredictionState();
    }

    private static RemotePredictionState.Snapshot latencySnapshot(RemotePredictionState state) {
        int index = Math.max(0, Math.min(latencyTicks() - 1, RemotePredictionState.SNAPSHOT_COUNT - 1));
        return state.snapshotAtIndex(index);
    }

    public static int latencyTicks() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) return 0;
        PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
        int latency = info == null ? 0 : info.getLatency();
        return Math.max(0, Math.min(latency / 50, 4));
    }

    private static long millis() {
        return System.nanoTime() / 1_000_000L;
    }
}
