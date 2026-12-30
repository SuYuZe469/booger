package mixin.world;

import studio.booger.features.modules.movement.NoWebModule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(WebBlock.class)
public class MixinWebBlock {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void booger$applyNoWeb(BlockState state, Level level, BlockPos pos, Entity entity,
                                  InsideBlockEffectApplier effectApplier, boolean ignored,
                                  CallbackInfo ci) {
        NoWebModule module = NoWebModule.INSTANCE;
        if (module == null || !module.affects(entity)) return;

        var mode = module.mode.getValue();
        if (mode == NoWebModule.Mode.IGNORE) {
            ci.cancel();
            entity.resetFallDistance();
        } else if (mode == NoWebModule.Mode.CUSTOM) {
            ci.cancel();
            entity.makeStuckInBlock(state, new Vec3(module.xzScale(), module.yScale(), module.xzScale()));
        }
    }
}
