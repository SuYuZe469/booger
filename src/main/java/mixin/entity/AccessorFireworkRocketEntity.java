package mixin.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

@MixinObfuscate
@Mixin(FireworkRocketEntity.class)
public interface AccessorFireworkRocketEntity {
    @Accessor("attachedToEntity")
    LivingEntity booger$getAttachedEntity();
}
