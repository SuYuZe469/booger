package mixin.inventory;

import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinObfuscate
@Mixin(AbstractContainerMenu.class)
public interface AccessorAbstractContainerMenu {
    @Mutable
    @Accessor("stateId")
    void booger$setStateId(int stateId);
}
