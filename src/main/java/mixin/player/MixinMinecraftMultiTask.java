package mixin.player;

import studio.booger.features.modules.player.MultiTaskModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(Minecraft.class)
public class MixinMinecraftMultiTask {
    @Shadow public LocalPlayer player;
    @Shadow public ClientLevel level;
    @Shadow public MultiPlayerGameMode gameMode;
    @Shadow public HitResult hitResult;
    @Shadow public int missTime;

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void booger$multiTaskContinueAttack(boolean breaking, CallbackInfo ci) {
        if (!MultiTaskModule.isActive() || player == null || level == null || gameMode == null || !player.isUsingItem()) {
            return;
        }

        if (!breaking) {
            missTime = 0;
        }

        if (missTime > 0 || player.getItemInHand(InteractionHand.MAIN_HAND).has(DataComponents.PIERCING_WEAPON)) {
            ci.cancel();
            return;
        }

        if (breaking && hitResult instanceof BlockHitResult hit) {
            BlockPos pos = hit.getBlockPos();
            if (!level.getBlockState(pos).isAir()) {
                Direction side = hit.getDirection();
                if (gameMode.continueDestroyBlock(pos, side)) {
                    level.addBreakingBlockEffect(pos, side);
                    player.swing(InteractionHand.MAIN_HAND);
                }
                ci.cancel();
                return;
            }
        }

        gameMode.stopDestroyBlock();
        ci.cancel();
    }
}
