package mixin.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinObfuscate
@Mixin(LevelRenderer.class)
public interface AccessorLevelRenderer {
    @Accessor("entityOutlineTarget")
    RenderTarget booger$getPersistentEntityOutlineTarget();
}
