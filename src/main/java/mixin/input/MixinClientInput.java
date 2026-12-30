package mixin.input;

import studio.booger.Booger;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static studio.booger.util.traits.Util.mc;

@MixinObfuscate
@Mixin(ClientInput.class)
public class MixinClientInput {
    @Inject(method = "getMoveVector", at = @At("RETURN"), cancellable = true)
    private void booger$moveFix(CallbackInfoReturnable<Vec2> cir) {
        if (mc.player == null || Booger.rotationManager == null || !Booger.rotationManager.shouldMoveFix()) return;

        Vec2 original = cir.getReturnValue();
        float yawDelta = (float) Math.toRadians(mc.player.getYRot() - Booger.rotationManager.getServerYaw());
        float cosine = (float) Math.cos(yawDelta);
        float sine = (float) Math.sin(yawDelta);
        float strafe = original.x;
        float forward = original.y;

        cir.setReturnValue(new Vec2(
                Math.round(strafe * cosine - forward * sine),
                Math.round(forward * cosine + strafe * sine)
        ));
    }
}
