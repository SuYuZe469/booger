package mixin.render;

import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.features.modules.render.AmbienceModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(AtmosphericFogEnvironment.class)
public class MixinAtmosphericFogEnvironment {
    @Inject(method = "setupFog", at = @At("TAIL"))
    private void booger$noFog(FogData data, Camera camera, ClientLevel level, float renderDistance,
                             DeltaTracker deltaTracker, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.fog)) {
            float far = 1.0E9f;
            data.environmentalStart = far;
            data.environmentalEnd = far;
            data.renderDistanceStart = far;
            data.renderDistanceEnd = far;
            data.skyEnd = far;
            data.cloudEnd = far;
            return;
        }
        AmbienceModule ambience = AmbienceModule.INSTANCE;
        if (ambience != null && ambience.isEnabled() && ambience.fog.getValue()) {
            data.environmentalStart = ambience.fogTerrain.getValue() ? ambience.terrainStart.getValue() : data.environmentalStart;
            data.environmentalEnd = ambience.fogTerrain.getValue()
                    ? ambience.terrainStart.getValue() + ambience.terrainEnd.getValue() : data.environmentalEnd;
            data.skyEnd = ambience.fogSky.getValue()
                    ? ambience.skyStart.getValue() + ambience.skyEnd.getValue() : data.skyEnd;
        }
    }
}
