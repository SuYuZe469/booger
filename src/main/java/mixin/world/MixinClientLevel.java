package mixin.world;

import studio.booger.event.impl.entity.EntitySpawnEvent;
import studio.booger.event.impl.entity.EntitySpawnedEvent;
import studio.booger.event.impl.entity.RemoveEntityEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static studio.booger.util.traits.Util.EVENT_BUS;

@MixinObfuscate
@Mixin(ClientLevel.class)
public class MixinClientLevel {
    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void booger$onAddEntity(Entity entity, CallbackInfo ci) {
        if (EVENT_BUS.post(new EntitySpawnEvent(entity))) {
            ci.cancel();
        }
    }

    @Inject(method = "addEntity", at = @At("TAIL"))
    private void booger$onEntityAdded(Entity entity, CallbackInfo ci) {
        EVENT_BUS.post(new EntitySpawnedEvent(entity));
    }

    @Inject(method = "removeEntity", at = @At("HEAD"))
    private void booger$onRemoveEntity(int entityId, Entity.RemovalReason reason, CallbackInfo ci) {
        Entity entity = ((ClientLevel) (Object) this).getEntity(entityId);
        if (entity != null) {
            EVENT_BUS.post(new RemoveEntityEvent(entity, reason));
        }
    }
}
