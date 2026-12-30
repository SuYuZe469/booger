package studio.booger.features.modules.movement;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.MoveEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class FlightModule extends Module {
    public final Setting<Double> speed = num("Speed", 0.6, 0.0, 5.0, 0.05);
    public final Setting<Double> verticalSpeed = num("VerticalSpeed", 0.5, 0.0, 5.0, 0.05);

    private boolean previousNoGravity;

    public FlightModule() {
        super("Flight", "Moves freely in the air while the module is enabled.", Category.MOVEMENT);
    }

    @Override
    public void onEnable() {
        previousNoGravity = mc.player != null && mc.player.isNoGravity();
        if (mc.player != null) mc.player.setNoGravity(true);
    }

    @Override
    public void onDisable() {
        if (mc.player != null) {
            mc.player.setNoGravity(previousNoGravity);
            Vec3 velocity = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(velocity.x, 0.0, velocity.z);
        }
    }

    @Subscribe
    private void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        mc.player.setNoGravity(true);
    }

    @Subscribe
    private void onMove(MoveEvent event) {
        if (nullCheck()) return;

        Vec2 input = mc.player.input.getMoveVector();
        double forward = input.y;
        double strafe = input.x;
        double length = Math.sqrt(forward * forward + strafe * strafe);
        if (length > 1.0) {
            forward /= length;
            strafe /= length;
        }

        double radians = Math.toRadians(mc.player.getYRot());
        double horizontalSpeed = speed.getValue();
        double x = forward * horizontalSpeed * -Math.sin(radians)
                + strafe * horizontalSpeed * Math.cos(radians);
        double z = forward * horizontalSpeed * Math.cos(radians)
                - strafe * horizontalSpeed * -Math.sin(radians);
        double y = 0.0;
        if (mc.options.keyJump.isDown()) y += verticalSpeed.getValue();
        if (mc.options.keyShift.isDown()) y -= verticalSpeed.getValue();
        event.setVec(new Vec3(x, y, z));
    }
}
