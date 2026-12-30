package mixin.render;

import studio.booger.Booger;
import studio.booger.features.modules.misc.TooltipsModule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@MixinObfuscate
@Mixin(ItemStack.class)
public abstract class MixinItemStackTooltip {
    @Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
    private void booger$filterTooltipImage(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
        TooltipsModule module = Booger.moduleManager.getModuleByClass(TooltipsModule.class);
        if (module == null || !module.isEnabled() || cir.getReturnValue().isEmpty()) return;
        ItemStack stack = (ItemStack) (Object) this;
        if (stack.is(Items.FILLED_MAP) && !module.maps.getValue()) {
            cir.setReturnValue(Optional.empty());
        } else if (stack.is(ItemTags.SHULKER_BOXES) && !module.shulkers.getValue()) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
