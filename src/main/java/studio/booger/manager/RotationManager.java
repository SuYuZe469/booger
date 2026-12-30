package studio.booger.manager;

import studio.booger.event.Stage;
import studio.booger.event.impl.entity.FireworkShooterRotationEvent;
import studio.booger.event.impl.entity.player.UpdateWalkingPlayerEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.util.models.Angles;
import studio.booger.util.traits.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import java.util.*;
import java.util.function.BooleanSupplier;

public class RotationManager implements Util {
    private final List<Callback> callbacks = new ArrayList<>();

    private boolean updateRender;
    private Angles renderSnapshot, renderSnapshot0;

    private Angles rotationSnapshot;
    private Angles serverRotation;
    private Callback activeCallback;
    private int renderTicks;
    private int rotationSyncDepth;

    public RotationManager() {
        EVENT_BUS.register(this);
    }

    @Subscribe
    public void onUpdateWalking(UpdateWalkingPlayerEvent event) {
        if (mc.player == null) return;

        if (event.getStage() == Stage.PRE) {
            callbacks.removeIf(callback -> !callback.isValid());
            if (callbacks.isEmpty()) {
                if (serverRotation != null && renderTicks-- > 0) {
                    updateRenderSnapshot(serverRotation, true);
                } else {
                    renderTicks = 0;
                    updateRenderSnapshot(new Angles(mc.player.getYRot(), mc.player.getXRot()), false);
                }
                return;
            }

            Callback highest = callbacks.stream().max(Comparator.comparing(Callback::priority)).orElse(null);
            if (highest == null) return;
            callbacks.remove(highest);

            if (!highest.isValid()) return;

            Angles rotation = resolveRotation(highest.angles(), highest.mode());
            Angles target = highest.angles();
            boolean reachedTarget = Math.abs(Mth.wrapDegrees(rotation.yRot() - target.yRot())) < 0.001f
                    && Math.abs(rotation.xRot() - target.xRot()) < 0.001f;
            if (!reachedTarget) {
                callbacks.add(highest);
            } else {
                activeCallback = highest;
            }
            updateServerRotation(rotation);
        } else {
            if (activeCallback != null) {
                if (activeCallback.isValid()) activeCallback.execute();
                activeCallback = null;
            }
        }
    }

    @Subscribe
    public void onFireworkRotation(FireworkShooterRotationEvent event) {
        if (mc.player == null) return;
        if (event.shooter != mc.player) return;
        if (!isRotating()) return;

        Angles serverRot = getServerRotation();
        event.yaw = serverRot.yRot();
        event.pitch = serverRot.xRot();
        event.cancel();
    }

    public void sync(Angles angles, Runnable runnable) {
        sync(angles, 0, runnable);
    }

    public void sync(Angles angles, int priority, Runnable runnable) {
        request(Type.SYNC, angles, priority, runnable, null, null);
    }

    public void sync(Angles angles, int priority, Runnable runnable, AntiCheatModule.RotateMode mode) {
        request(Type.SYNC, angles, priority, runnable, mode, null);
    }

    public void sync(Angles angles, int priority, Runnable runnable, AntiCheatModule.RotateMode mode, Object owner) {
        request(Type.SYNC, angles, priority, runnable, mode, owner);
    }

    public void sync(Angles angles, int priority, Runnable runnable, AntiCheatModule.RotateMode mode,
                     Object owner, BooleanSupplier validity) {
        request(Type.SYNC, angles, priority, runnable, mode, owner, validity);
    }

    public void cancel(Object owner) {
        if (owner == null) return;
        callbacks.removeIf(callback -> callback.owner() == owner);
        if (activeCallback != null && activeCallback.owner() == owner) {
            activeCallback = null;
        }
        if (callbacks.isEmpty() && activeCallback == null && mc.player != null) {
            Angles local = new Angles(mc.player.getYRot(), mc.player.getXRot());
            serverRotation = local;
            renderTicks = 0;
            updateRenderSnapshot(local, false);
        }
    }

    public void rotateC06(Angles angles, int priority, Runnable runnable) {
        if (mc.player == null) return;
        silent(angles, runnable, AntiCheatModule.RotateMode.ONTICK);
    }

    public void motion(Angles angles, Runnable runnable) {
        motion(angles, 0, runnable);
    }

    public void motion(Angles angles, int priority, Runnable runnable) {
        request(Type.MOTION, angles, priority, runnable, null, null);
    }

    public void silent(Angles angles, Runnable runnable) {
        request(Type.SILENT, angles, 0, runnable, null, null);
    }

    public void silent(Angles angles, Runnable runnable, AntiCheatModule.RotateMode mode) {
        request(Type.SILENT, angles, 0, runnable, mode, null);
    }

    public boolean isRotating() {
        return activeCallback != null || !callbacks.isEmpty() || renderTicks > 0;
    }

    public boolean shouldMoveFix() {
        return AntiCheatModule.globalMoveFix() && isRotating();
    }

    public void pushPacketRotation(LocalPlayer player) {
        if (player != null && isRotating()) {
            pushRotation(player);
        }
    }

    public void popPacketRotation(LocalPlayer player) {
        popRotation(player);
    }

    public void pushMoveFixRotation(LocalPlayer player) {
        if (player != null && shouldMoveFix()) {
            pushRotation(player);
        }
    }

    public void popMoveFixRotation(LocalPlayer player) {
        popRotation(player);
    }

    public float getServerYaw() {
        return getServerRotation().yRot();
    }

    public float getServerPitch() {
        return getServerRotation().xRot();
    }

    public boolean inFov(Angles target, float fov) {
        if (mc.player == null || target == null || !Float.isFinite(fov)) return false;
        Angles current = getServerRotation();
        float yawDelta = Mth.wrapDegrees(target.yRot() - current.yRot());
        float pitchDelta = target.xRot() - current.xRot();
        return yawDelta * yawDelta + pitchDelta * pitchDelta <= fov * fov;
    }

    public Angles getLerpRenderSnapshot(float lerp) {
        if (!updateRender) return null;
        if (renderSnapshot0 == null || renderSnapshot == null) return renderSnapshot;
        return new Angles(
                Mth.lerp(lerp, renderSnapshot0.yRot(), renderSnapshot.yRot()),
                Mth.lerp(lerp, renderSnapshot0.xRot(), renderSnapshot.xRot())
        );
    }

    public void sendDuplicate(float yaw, float pitch) {
    }

    public boolean hasHigherPriorityActive(int priority) {
        if (activeCallback != null && activeCallback.isValid() && activeCallback.priority() > priority) {
            return true;
        }
        callbacks.removeIf(callback -> !callback.isValid());
        for (Callback c : callbacks) {
            if (c.priority() > priority) {
                return true;
            }
        }
        return false;
    }

    private void request(Type type, Angles angles, int priority, Runnable runnable,
                         AntiCheatModule.RotateMode requestedMode, Object owner) {
        request(type, angles, priority, runnable, requestedMode, owner, null);
    }

    private void request(Type type, Angles angles, int priority, Runnable runnable,
                         AntiCheatModule.RotateMode requestedMode, Object owner,
                         BooleanSupplier validity) {
        AntiCheatModule.RotateMode mode = requestedMode;
        if (mode == null) {
            mode = AntiCheatModule.globalRotateMode();
        }

        if (mode == AntiCheatModule.RotateMode.C06) {
            mode = AntiCheatModule.RotateMode.ONTICK;
        }

        Callback callback = new Callback(type, angles, priority, runnable, mode, owner, validity);

        if (type == Type.SILENT) {
            if (hasHigherPriorityActive(priority)) {
                return;
            }

            callbacks.removeIf(existing -> existing.priority() < priority);
            if (activeCallback != null && activeCallback.priority() < priority) {
                activeCallback = null;
            }

            Angles rotation = resolveRotation(angles, mode);
            updateServerRotation(rotation);
            if (mc.player != null) {
                float oldYaw = mc.player.getYRot();
                float oldPitch = mc.player.getXRot();
                mc.player.setYRot(rotation.yRot());
                mc.player.setXRot(rotation.xRot());
                try {
                    callback.execute();
                } finally {
                    mc.player.setYRot(oldYaw);
                    mc.player.setXRot(oldPitch);
                }
            } else {
                callback.execute();
            }
        } else {
            callbacks.removeIf(existing -> existing.sameRequest(callback));
            callbacks.add(callback);
        }
    }

    private Angles getServerRotation() {
        if (serverRotation != null) return serverRotation;
        if (mc.player == null) return new Angles(0.0f, 0.0f);
        return new Angles(mc.player.getYRot(), mc.player.getXRot());
    }

    private Angles resolveRotation(Angles target, AntiCheatModule.RotateMode mode) {
        if (mode != AntiCheatModule.RotateMode.SMOOTH) {
            return target;
        }

        Angles current = getServerRotation();
        float speed = AntiCheatModule.globalRotateSpeed();
        float yawDelta = Mth.wrapDegrees(target.yRot() - current.yRot());
        float pitchDelta = target.xRot() - current.xRot();
        float yaw = current.yRot() + Mth.clamp(yawDelta, -speed, speed);
        float pitch = Mth.clamp(current.xRot() + Mth.clamp(pitchDelta, -speed, speed), -90.0f, 90.0f);
        return new Angles(yaw, pitch);
    }

    private void updateServerRotation(Angles rotation) {
        serverRotation = rotation;
        renderTicks = 10;
        updateRenderSnapshot(rotation, true);
    }

    private void pushRotation(LocalPlayer player) {
        if (rotationSyncDepth++ != 0) return;

        rotationSnapshot = new Angles(player.getYRot(), player.getXRot());
        Angles rotation = getServerRotation();
        player.setYRot(rotation.yRot());
        player.setXRot(rotation.xRot());
    }

    private void popRotation(LocalPlayer player) {
        if (player == null || rotationSyncDepth == 0) return;
        if (--rotationSyncDepth != 0 || rotationSnapshot == null) return;

        player.setYRot(rotationSnapshot.yRot());
        player.setXRot(rotationSnapshot.xRot());
        rotationSnapshot = null;
    }

    private void updateRenderSnapshot(Angles angles, boolean update) {
        if (renderSnapshot == null || !update) {
            this.renderSnapshot0 = angles;
            this.renderSnapshot = angles;
            this.updateRender = update;
            return;
        }

        this.renderSnapshot0 = this.renderSnapshot;
        this.renderSnapshot = angles;
        this.updateRender = true;

        if (Mth.abs(renderSnapshot.yRot() - renderSnapshot0.yRot()) > 320) {
            this.renderSnapshot0 = this.renderSnapshot;
        }
    }

    record Callback(Type type, Angles angles, int priority, Runnable action,
                    AntiCheatModule.RotateMode mode, Object owner, BooleanSupplier validity) {
        boolean isValid() {
            return validity == null || validity.getAsBoolean();
        }

        boolean sameRequest(Callback other) {
            if (owner == null || owner != other.owner || type != other.type || mode != other.mode) return false;
            return Math.abs(Mth.wrapDegrees(angles.yRot() - other.angles.yRot())) < 0.01f
                    && Math.abs(angles.xRot() - other.angles.xRot()) < 0.01f;
        }

        public void execute() {
            if (action != null) action.run();
        }
    }

    public enum Type {
        MOTION,
        SYNC,
        SILENT
    }
}
