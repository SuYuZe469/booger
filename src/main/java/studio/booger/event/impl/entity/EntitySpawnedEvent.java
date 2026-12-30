package studio.booger.event.impl.entity;

import studio.booger.event.Event;
import net.minecraft.world.entity.Entity;

public final class EntitySpawnedEvent extends Event {
    private final Entity entity;

    public EntitySpawnedEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }
}
