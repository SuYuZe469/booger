package studio.booger.event.impl.entity;

import studio.booger.event.Event;
import net.minecraft.world.entity.Entity;

public class EntitySpawnEvent extends Event {
    private final Entity entity;

    public EntitySpawnEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }
}
