package mixin.render;

import studio.booger.features.modules.render.DeadESPModule;
import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.features.modules.render.CrystalChamsModule;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import studio.booger.features.modules.combat.AutoCrystalModule;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@MixinObfuscate
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void booger$noEntityEffects(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        DeadESPModule.markAlphaState(entity, state, 255);
        CrystalChamsModule crystalChams = CrystalChamsModule.INSTANCE;
        if (crystalChams != null && entity instanceof EndCrystal crystal
                && state instanceof EndCrystalRenderState) {
            crystalChams.markState(crystal, state);
        }
        NoRenderModule module = NoRenderModule.getInstance();
        if (module == null || !module.isEnabled()) return;
        if (module.entityFire.getValue()) state.displayFireAnimation = false;
        if (module.invisible.getValue()) state.isInvisible = false;
    }

    @Inject(
            method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void booger$noEntityTypes(Entity entity, Frustum frustum, double x, double y, double z,
                                        CallbackInfoReturnable<Boolean> cir) {

        if (entity instanceof EndCrystal
                && AutoCrystalModule.isHiddenCrystal(entity.getId())) {
            cir.setReturnValue(false);
            return;
        }

        NoRenderModule module = NoRenderModule.getInstance();
        if (module == null || !module.isEnabled()) return;

        boolean hide = (module.potions.getValue() && entity instanceof AbstractThrownPotion)
                || (module.xp.getValue() && entity instanceof ThrownExperienceBottle)
                || (module.arrows.getValue() && entity instanceof AbstractArrow)
                || (module.eggs.getValue() && entity instanceof ThrownEgg)
                || (module.items.getValue() && entity instanceof ItemEntity);
        if (hide) cir.setReturnValue(false);
    }
}
