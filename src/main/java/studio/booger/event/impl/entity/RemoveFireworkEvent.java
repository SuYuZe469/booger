package studio.booger.event.impl.entity;

import studio.booger.event.Event;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;

public class RemoveFireworkEvent extends Event {
    public final FireworkRocketEntity rocket;

    public RemoveFireworkEvent(FireworkRocketEntity rocket) {
        this.rocket = rocket;
    }
}
