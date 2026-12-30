package studio.booger.event.impl.entity;

import studio.booger.event.Event;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

public class FireworkShooterRotationEvent extends Event {
    public final LivingEntity shooter;
    public float yaw;
    public float pitch;

    public FireworkShooterRotationEvent(LivingEntity shooter, float yaw, float pitch) {
        this.shooter = shooter;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public Vec3 getRotationVector() {
        float f = this.pitch * ((float) Math.PI / 180.0f);
        float g = -this.yaw * ((float) Math.PI / 180.0f);
        float h = Mth.cos(g);
        float i = Mth.sin(g);
        float j = Mth.cos(f);
        float k = Mth.sin(f);
        return new Vec3((double) (i * j), (double) (-k), (double) (h * j));
    }
}
