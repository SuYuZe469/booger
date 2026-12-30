package mixin.render;

import studio.booger.features.modules.render.NoRenderModule;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.ElderGuardianParticle;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SpellParticle;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(ParticleEngine.class)
public class MixinParticleEngine {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void booger$noParticle(Particle particle, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module == null || !module.isEnabled() || particle == null) return;

        boolean hide = (module.effect.getValue() && particle instanceof SpellParticle)
                || (module.guardian.getValue() && particle instanceof ElderGuardianParticle)
                || (module.explosions.getValue() && particle instanceof HugeExplosionParticle)
                || (module.campFire.getValue() && particle instanceof CampfireSmokeParticle)
                || (module.fireworks.getValue() && particle.getClass().getEnclosingClass() == FireworkParticles.class);
        if (hide) ci.cancel();
    }
}
