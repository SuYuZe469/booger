package mixin.player;

import studio.booger.features.modules.player.MineTweakModule;
import studio.booger.features.modules.player.SpeedMineModule;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(MultiPlayerGameMode.class)
public class MixinMultiPlayerGameMode {
    @Shadow private ItemStack destroyingItem;

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void booger$speedMineStartDestroyBlock(BlockPos pos, Direction direction,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (SpeedMineModule.handleManualAttack(pos, direction)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void booger$noMineAbort(CallbackInfo ci) {
        if (MineTweakModule.preventsAbort()) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "sameDestroyTarget", at = @At(value = "STORE"), ordinal = 0)
    private ItemStack booger$noMineReset(ItemStack currentStack) {
        return MineTweakModule.preventsReset() ? this.destroyingItem : currentStack;
    }

    @ModifyConstant(method = "continueDestroyBlock", constant = @Constant(intValue = 5))
    private int booger$noMineDelay(int vanillaDelay) {
        return MineTweakModule.preventsDelay() ? 0 : vanillaDelay;
    }
}
