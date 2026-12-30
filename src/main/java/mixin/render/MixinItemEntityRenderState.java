package mixin.render;

import studio.booger.ducks.render.IItemEntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(ItemEntityRenderState.class)
public class MixinItemEntityRenderState implements IItemEntityRenderState {
    @Unique private boolean booger$onGround;
    @Unique private float booger$yRot;

    @Override
    public boolean booger$isOnGround() {
        return this.booger$onGround;
    }

    @Override
    public void booger$setOnGround(boolean onGround) {
        this.booger$onGround = onGround;
    }

    @Override
    public float booger$getYRot() {
        return this.booger$yRot;
    }

    @Override
    public void booger$setYRot(float yRot) {
        this.booger$yRot = yRot;
    }
}
