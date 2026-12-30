package mixin.render;

import studio.booger.Booger;
import studio.booger.features.modules.render.NoRenderModule;
import studio.booger.features.modules.render.WeatherModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@MixinObfuscate
@Mixin(WeatherEffectRenderer.class)
public class MixinWeatherEffectRenderer {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/level/Level;IFLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/WeatherRenderState;)V",
            at = @At("RETURN")
    )
    private void booger$extractEarthhackWeather(Level level, int ticks, float partialTicks, Vec3 cameraPos,
                                               WeatherRenderState state, CallbackInfo ci) {
        WeatherModule weather = Booger.moduleManager.getModuleByClass(WeatherModule.class);
        if (weather == null || !weather.isEnabled()) return;

        int radius = Minecraft.getInstance().options.graphicsPreset().get() == net.minecraft.client.GraphicsPreset.FAST ? 5 : 10;

        state.radius = radius;
        state.intensity = weather.strength.getValue();
        state.rainColumns.clear();
        state.snowColumns.clear();

        int centerX = Mth.floor(cameraPos.x);
        int centerY = Mth.floor(cameraPos.y);
        int centerZ = Mth.floor(cameraPos.z);
        int configuredHeight = weather.height.getValue();

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        RandomSource random = RandomSource.create();

        for (int z = centerZ - radius; z <= centerZ + radius; z++) {
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                if (!level.getChunkSource().hasChunk(x >> 4, z >> 4)) continue;
                int top = centerY + radius;
                int bottom = Math.max(level.getMinY(), Math.min(centerY - radius, configuredHeight));

                if (top <= bottom) {
                    top = bottom + 16;
                }

                int seed = x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761;
                random.setSeed(seed);

                int light = LevelRenderer.getLightColor(level, mutable.set(x, Math.max(centerY, configuredHeight), z));

                if (weather.snow.getValue()) {
                    float time = (ticks & 511) + partialTicks;
                    float u = (float) (random.nextDouble() * (centerY + time) * 0.01 * random.nextGaussian());
                    float v = (float) (-((ticks & 511) + partialTicks) / 512.0
                            + random.nextDouble() * (centerY + time) * random.nextGaussian() * 0.001);

                    int snowLight = LightTexture.pack(
                            (LightTexture.block(light) * 3 + 15) / 4,
                            (LightTexture.sky(light) * 3 + 15) / 4);

                    state.snowColumns.add(new ColumnInstance(x, z, bottom, top, u, v, snowLight));
                } else {
                    int offset = (ticks + seed) & 31;
                    float scroll = -((offset + partialTicks) / 32.0f) * (3.0f + random.nextFloat());

                    state.rainColumns.add(new ColumnInstance(x, z, bottom, top, 0.0f, scroll % 32.0f, light));
                }
            }
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/WeatherRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void booger$noWeather(MultiBufferSource buffer, Vec3 cameraPos, WeatherRenderState state, CallbackInfo ci) {
        NoRenderModule module = NoRenderModule.getInstance();
        if (module != null && NoRenderModule.option(module.weather)) ci.cancel();
    }
}
