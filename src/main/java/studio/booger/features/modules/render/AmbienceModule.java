package studio.booger.features.modules.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.util.render.Layers;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class AmbienceModule extends Module {
    public static AmbienceModule INSTANCE;

    public final Setting<Boolean> customTime = bool("CustomTime", true);
    public final Setting<Integer> time = num("Time", 18058, 0, 24000, 1);
    public final Setting<Boolean> fog = bool("Fog", false);
    public final Setting<Boolean> fogTerrain = bool("FogTerrain", false);
    public final Setting<Float> terrainStart = num("TerrainStart", 1.0f, 0.0f, 100.0f, 1.0f);
    public final Setting<Float> terrainEnd = num("TerrainEnd", 1.45f, 0.0f, 100.0f, 1.0f);
    public final Setting<Boolean> fogSky = bool("FogSky", false);
    public final Setting<Float> skyStart = num("SkyStart", 1.0f, 0.0f, 100.0f, 1.0f);
    public final Setting<Float> skyEnd = num("SkyEnd", 1.45f, 0.0f, 100.0f, 1.0f);
    public final Setting<Color> fogColor = color("FogColor", Color.WHITE);
    public final Setting<Boolean> sky = bool("Sky", true);
    public final Setting<SkyMode> skyMode = mode("SkyMode", SkyMode.TEXTURE);
    public final Setting<NewSkyStyle> newSkyStyle = mode("NewSkyStyle", NewSkyStyle.Cine);
    public final Setting<Float> newSkySpeed = num("NewSkySpeed", 4.0f, 0.0f, 20.0f, 0.1f);
    public final Setting<Color> newSkyColor = color("NewSkyColor", new Color(255, 255, 255, 200));
    public final Setting<Color> newSkyBackground = color("NewSkyBackground", new Color(16, 24, 48, 255));
    public final Setting<LocalSkyMode> localSkyMode = mode("LocalSkyMode", LocalSkyMode.MouseFollow);
    public final Setting<Float> nebulaBrightness = num("NebulaBrightness", 1.0f, 0.25f, 2.0f, 0.05f);
    public final Setting<Float> nebulaRotation = num("NebulaRotation", 0.0f, 0.0f, 360.0f, 1.0f);
    public final Setting<ShaderStyle> shaderStyle = mode("ShaderStyle", ShaderStyle.BLACKHOLE);

    public final Setting<Float> shaderSpeed = num("ShaderSpeed", 5.0f, 0.0f, 5.0f, 0.1f);

    public final Setting<Float> blackHole2Budget = num("BlackHole2Budget", 2.1000001f, 0.25f, 8.0f, 0.05f);
    public final Setting<Color> skyColor = color("SkyColor", Color.BLACK);
    public final Setting<Boolean> bloom = bool("Bloom", true);
    public final Setting<Float> blur = num("Blur", 510.0f, 1.0f, 1000.0f, 1.0f);
    public final Setting<Float> intensity = num("BloomIntensity", 0.14999999f, 0.0f, 1.0f, 0.01f);
    public final Setting<Boolean> lightning = bool("Lightning", false);
    public final Setting<Color> lightningColor = color("LightningColor", Color.WHITE);

    public final Setting<Boolean> particles = bool("Particles", false);
    public final Setting<Boolean> fireflies = bool("Fireflies", true);
    public final Setting<Color> fireflyColor = color("FF-Color", Color.WHITE);
    public final Setting<Integer> fireflyCount = num("FF-Count", 91, 10, 200, 1);
    public final Setting<Float> fireflySize = num("FF-Size", 10.25f, 0.1f, 15.0f, 0.05f);
    public final Setting<Boolean> fireflyTrails = bool("FF-Trails", true);
    public final Setting<Integer> trailLength = num("TrailLen", 10, 3, 20, 1);
    public final Setting<ParticleMode> particleMode = mode("Mode", ParticleMode.SNOWFLAKE);
    public final Setting<Integer> particleCount = num("Count", 43, 20, 400, 1);
    public final Setting<Float> particleSize = num("Size", 15.0f, 0.1f, 15.0f, 0.05f);
    public final Setting<Color> particleColor = color("Color", Color.WHITE);
    public final Setting<ParticlePhysics> particlePhysics = mode("Physics", ParticlePhysics.DROP);
    public final Setting<Boolean> particlePerformance = bool("Performance", true);
    public final Setting<Float> particleCullDistance = num("CullDist", 34.0f, 10.0f, 100.0f, 1.0f);

    private long oldTime;
    private static final Random PARTICLE_RANDOM = new Random();
    private static final Identifier STAR = Identifier.fromNamespaceAndPath("booger", "textures/particles/star.png");
    private static final Identifier HEART = Identifier.fromNamespaceAndPath("booger", "textures/particles/heart.png");
    private static final Identifier DOLLAR = Identifier.fromNamespaceAndPath("booger", "textures/particles/dollar.png");
    private static final Identifier SNOWFLAKE = Identifier.fromNamespaceAndPath("booger", "textures/particles/snowflake.png");
    private static final Identifier FIREFLY = Identifier.fromNamespaceAndPath("booger", "textures/particles/firefly.png");
    private final List<Particle> fireflyParticles = new ArrayList<>();
    private final List<Particle> particlesList = new ArrayList<>();

    public AmbienceModule() {
        super("Ambience", "Custom time, weather, fog and sky colors.", Category.RENDER);
        INSTANCE = this;
        fogTerrain.setVisibility(v -> fog.getValue());
        terrainStart.setVisibility(v -> fog.getValue() && fogTerrain.getValue());
        terrainEnd.setVisibility(v -> fog.getValue() && fogTerrain.getValue());
        fogSky.setVisibility(v -> fog.getValue());
        skyStart.setVisibility(v -> fog.getValue() && fogSky.getValue());
        skyEnd.setVisibility(v -> fog.getValue() && fogSky.getValue());
        fogColor.setVisibility(v -> fog.getValue());
        skyMode.setVisibility(v -> sky.getValue());
        newSkyStyle.setVisibility(v -> isNewSkySelected());
        newSkySpeed.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() != NewSkyStyle.Nebula);
        newSkyColor.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() != NewSkyStyle.Nebula);
        newSkyBackground.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() == NewSkyStyle.Local);
        localSkyMode.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() == NewSkyStyle.Local);
        nebulaBrightness.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() == NewSkyStyle.Nebula);
        nebulaRotation.setVisibility(v -> isNewSkySelected() && newSkyStyle.getValue() == NewSkyStyle.Nebula);
        shaderStyle.setVisibility(v -> sky.getValue() && skyMode.getValue() == SkyMode.SHADER);
        shaderSpeed.setVisibility(v -> sky.getValue() && skyMode.getValue() == SkyMode.SHADER);
        blackHole2Budget.setVisibility(v -> sky.getValue() && skyMode.getValue() == SkyMode.SHADER
                && shaderStyle.getValue() == ShaderStyle.BLACKHOLE2);
        skyColor.setVisibility(v -> sky.getValue() && skyMode.getValue() != SkyMode.New);
        blur.setVisibility(v -> bloom.getValue());
        intensity.setVisibility(v -> bloom.getValue());
        lightningColor.setVisibility(v -> lightning.getValue());

        fireflies.setParent(particles);
        fireflyColor.setParent(fireflies);
        fireflyCount.setParent(fireflies);
        fireflySize.setParent(fireflies);
        fireflyTrails.setParent(fireflies);
        trailLength.setParent(fireflyTrails);
        particleMode.setParent(particles);
        particleCount.setParent(particles);
        particleSize.setParent(particles);
        particleColor.setParent(particles);
        particlePhysics.setParent(particles);
        particlePerformance.setParent(particles);
        particleCullDistance.setParent(particles);

        fireflyCount.setVisibility(v -> particles.getValue() && fireflies.getValue() && fireflies.isExpanded());
        fireflyColor.setVisibility(v -> particles.getValue() && fireflies.getValue() && fireflies.isExpanded());
        fireflySize.setVisibility(v -> particles.getValue() && fireflies.getValue() && fireflies.isExpanded());
        fireflyTrails.setVisibility(v -> particles.getValue() && fireflies.getValue() && fireflies.isExpanded());
        trailLength.setVisibility(v -> particles.getValue() && fireflies.getValue()
                && fireflies.isExpanded() && fireflyTrails.getValue());
        particleCount.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particleSize.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particleColor.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particleMode.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particlePhysics.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particlePerformance.setVisibility(v -> particles.getValue() && particles.isExpanded());
        particleCullDistance.setVisibility(v -> particles.getValue() && particles.isExpanded()
                && particlePerformance.getValue());
    }

    @Override
    public void onEnable() {
        if (nullCheck()) return;
        oldTime = mc.level.getDayTime();
        fireflyParticles.clear();
        particlesList.clear();
        apply();
    }

    @Override
    public void onDisable() {
        studio.booger.util.render.ShaderSkyRenderer.cleanup();
        if (nullCheck()) return;
        mc.level.getLevelData().setDayTime(oldTime);
        mc.levelRenderer.allChanged();
        fireflyParticles.clear();
        particlesList.clear();
    }

    @Override
    public void onTick() {
        if (nullCheck()) return;
        apply();
        tickParticles();
    }

    @Override
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;
        renderParticles(event);
    }

    public void handleTimePacket(ClientboundSetTimePacket packet) {
        if (customTime.getValue()) oldTime = packet.dayTime();
    }

    public boolean shouldCancelTimePacket() {
        return isEnabled() && customTime.getValue();
    }

    private void apply() {
        if (customTime.getValue()) mc.level.getLevelData().setDayTime(time.getValue());
    }

    private void tickParticles() {
        if (!particles.getValue()) {
            fireflyParticles.clear();
            particlesList.clear();
            return;
        }

        fireflyParticles.removeIf(Particle::tick);
        particlesList.removeIf(Particle::tick);

        if (fireflies.getValue()) {
            while (fireflyParticles.size() < fireflyCount.getValue()) {
                fireflyParticles.add(new Firefly(
                        (float) (mc.player.getX() + random(-30.0f, 30.0f)),
                        (float) (mc.player.getY() + random(2.0f, 18.0f)),
                        (float) (mc.player.getZ() + random(-30.0f, 30.0f)),
                        random(-0.25f, 0.25f), random(-0.15f, 0.15f), random(-0.25f, 0.25f)));
            }
        } else {
            fireflyParticles.clear();
        }

        if (particleMode.getValue() != ParticleMode.OFF) {
            boolean drop = particlePhysics.getValue() == ParticlePhysics.DROP;
            while (particlesList.size() < particleCount.getValue()) {
                particlesList.add(new Particle(
                        (float) (mc.player.getX() + random(-40.0f, 40.0f)),
                        (float) (mc.player.getY() + random(2.0f, 40.0f)),
                        (float) (mc.player.getZ() + random(-40.0f, 40.0f)),
                        drop ? 0.0f : random(-0.4f, 0.4f),
                        drop ? random(-0.2f, -0.05f) : random(-0.1f, 0.1f),
                        drop ? 0.0f : random(-0.4f, 0.4f)));
            }
        }
    }

    private void renderParticles(Render3DEvent event) {
        if (!particles.getValue() || (fireflyParticles.isEmpty() && particlesList.isEmpty())) return;
        Vec3 camera = mc.getEntityRenderDispatcher().camera.position();
        if (fireflies.getValue() && !fireflyParticles.isEmpty()) {
            renderParticleBatch(event, FIREFLY, fireflyParticles, fireflySize.getValue(),
                    fireflyColor.getValue(), camera, true);
        }
        if (particleMode.getValue() != ParticleMode.OFF && !particlesList.isEmpty()) {
            renderParticleBatch(event, textureForMode(), particlesList, particleSize.getValue(),
                    particleColor.getValue(), camera, false);
        }
    }

    private void renderParticleBatch(Render3DEvent event,
                                     Identifier texture, List<Particle> list, float size,
                                     Color tint, Vec3 camera, boolean trails) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        int vertices = 0;
        float partial = event.getDelta();
        for (Particle particle : list) {
            if (!particle.shouldRender(camera, particleCullDistance.getValue())) continue;
            drawParticleQuad(buffer, event.getMatrix(), partial, particle, size, tint, camera);
            vertices += 4;
            if (trails && fireflyTrails.getValue() && particle instanceof Firefly firefly) {
                firefly.renderTrails(buffer, event.getMatrix(), partial, size * 0.6f, tint, camera);
            }
        }
        if (vertices > 0) Layers.particle(texture).draw(buffer.buildOrThrow());
    }

    private void drawParticleQuad(BufferBuilder buffer, PoseStack matrices, float partial,
                                  Particle particle, float quadSize, Color tint, Vec3 camera) {
        Vec3 interp = particle.interpolate(partial);
        float time = (System.currentTimeMillis() % 2000L) / 2000.0f;
        float pulse = 0.9f + 0.2f * Mth.sin(time * Mth.TWO_PI);
        float s = quadSize * pulse * 0.1f;
        int alpha = (int) (200.0f * Math.max(0.0f, Math.min(1.0f,
                (float) particle.age / (float) particle.maxAge)));
        Matrix4f matrix = matrices.last().pose();
        float spin = (particle.x * 73.0f + particle.z * 137.0f) % 360.0f;
        Vector3f right = cameraBasis(1.0f, 0.0f, spin);
        Vector3f up = cameraBasis(0.0f, 1.0f, spin);
        particleVertex(buffer, matrix, interp, right, up, -s, s, 0.0f, 1.0f, alpha, tint, camera);
        particleVertex(buffer, matrix, interp, right, up, s, s, 1.0f, 1.0f, alpha, tint, camera);
        particleVertex(buffer, matrix, interp, right, up, s, -s, 1.0f, 0.0f, alpha, tint, camera);
        particleVertex(buffer, matrix, interp, right, up, -s, -s, 0.0f, 0.0f, alpha, tint, camera);
    }

    private static void particleVertex(BufferBuilder buffer, Matrix4f matrix, Vec3 center,
                                       Vector3f right, Vector3f up, float x, float y,
                                       float u, float v, int alpha, Color tint, Vec3 camera) {
        float px = (float) (center.x - camera.x) + right.x() * x + up.x() * y;
        float py = (float) (center.y - camera.y) + right.y() * x + up.y() * y;
        float pz = (float) (center.z - camera.z) + right.z() * x + up.z() * y;
        int tintAlpha = Math.round(alpha * (tint.getAlpha() / 255.0f));
        buffer.addVertex(matrix, px, py, pz).setUv(u, v)
                .setColor(tint.getRed(), tint.getGreen(), tint.getBlue(), tintAlpha);
    }

    private Vector3f cameraBasis(float x, float y, float spinDegrees) {
        Vector3f basis = new Vector3f(x, y, 0.0f).rotateZ((float) Math.toRadians(spinDegrees));
        return basis.rotate(new org.joml.Quaternionf(mc.gameRenderer.getMainCamera().rotation()));
    }

    private Identifier textureForMode() {
        return switch (particleMode.getValue()) {
            case STARS -> STAR;
            case HEARTS -> HEART;
            case DOLLARS -> DOLLAR;
            case BLOOM -> FIREFLY;
            default -> SNOWFLAKE;
        };
    }

    private static float random(float min, float max) {
        return min + PARTICLE_RANDOM.nextFloat() * (max - min);
    }

    private class Particle {
        float prevX, prevY, prevZ;
        float x, y, z;
        float motionX, motionY, motionZ;
        int age = randomInt(120, 280);
        final int maxAge = age;

        Particle(float x, float y, float z, float motionX, float motionY, float motionZ) {
            this.x = this.prevX = x;
            this.y = this.prevY = y;
            this.z = this.prevZ = z;
            this.motionX = motionX;
            this.motionY = motionY;
            this.motionZ = motionZ;
        }

        boolean tick() {
            if (mc.player.distanceToSqr(x, y, z) > 4096.0) age -= 8;
            if (--age <= 0) return true;
            prevX = x;
            prevY = y;
            prevZ = z;
            x += motionX;
            y += motionY;
            z += motionZ;
            motionX *= 0.88f;
            motionZ *= 0.88f;
            if (particlePhysics.getValue() == ParticlePhysics.FLY) motionY *= 0.88f;
            motionY -= 0.002f;
            return false;
        }

        boolean shouldRender(Vec3 camera, float maxDistance) {
            return !particlePerformance.getValue() || camera.distanceToSqr(x, y, z) <= maxDistance * maxDistance;
        }

        Vec3 interpolate(float partial) {
            return new Vec3(Mth.lerp(partial, prevX, x), Mth.lerp(partial, prevY, y), Mth.lerp(partial, prevZ, z));
        }
    }

    private final class Firefly extends Particle {
        private final List<Trail> trails = new ArrayList<>();

        Firefly(float x, float y, float z, float motionX, float motionY, float motionZ) {
            super(x, y, z, motionX, motionY, motionZ);
        }

        @Override
        boolean tick() {
            if (mc.player.distanceToSqr(x, y, z) > 2500.0) age -= 5;
            else if (!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y, z)).isAir()) age -= 10;
            else age--;
            if (age <= 0) return true;
            trails.removeIf(Trail::update);
            prevX = x;
            prevY = y;
            prevZ = z;
            x += motionX;
            y += motionY;
            z += motionZ;
            if (trails.size() < trailLength.getValue()) {
                trails.add(new Trail(new Vec3(prevX, prevY, prevZ), new Vec3(x, y, z)));
            }
            motionX *= 0.96f;
            motionY *= 0.96f;
            motionZ *= 0.96f;
            return false;
        }

        void renderTrails(BufferBuilder buffer, PoseStack matrices, float partial, float size,
                          Color tint, Vec3 camera) {
            for (Trail trail : trails) trail.render(buffer, matrices, partial, size, tint, camera);
        }
    }

    private final class Trail {
        private final Vec3 from, to;
        private int life = 15, prevLife = 15;

        Trail(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
        }

        boolean update() {
            prevLife = life--;
            return life <= 0;
        }

        void render(BufferBuilder buffer, PoseStack matrices, float partial, float size,
                    Color tint, Vec3 camera) {
            float progress = (prevLife + (life - prevLife) * partial) / 15.0f;
            float alphaFactor = progress * progress;
            if (alphaFactor <= 0.01f) return;
            Vec3 point = new Vec3(Mth.lerp(partial, from.x, to.x), Mth.lerp(partial, from.y, to.y), Mth.lerp(partial, from.z, to.z));
            float alpha = 200.0f * alphaFactor;
            float s = size * 0.1f * (0.5f + alphaFactor * 0.5f);
            Matrix4f matrix = matrices.last().pose();
            Vector3f right = cameraBasis(1.0f, 0.0f, 0.0f);
            Vector3f up = cameraBasis(0.0f, 1.0f, 0.0f);
            int trailAlpha = Math.round(alpha);
            particleVertex(buffer, matrix, point, right, up, -s, s, 0.0f, 1.0f, trailAlpha, tint, camera);
            particleVertex(buffer, matrix, point, right, up, s, s, 1.0f, 1.0f, trailAlpha, tint, camera);
            particleVertex(buffer, matrix, point, right, up, s, -s, 1.0f, 0.0f, trailAlpha, tint, camera);
            particleVertex(buffer, matrix, point, right, up, -s, -s, 0.0f, 0.0f, trailAlpha, tint, camera);
        }
    }

    private static int randomInt(int min, int max) {
        return min + PARTICLE_RANDOM.nextInt(Math.max(1, max - min + 1));
    }

    public boolean overridesEnvironment() { return isEnabled(); }
    public int color(Color value) { return value.getRGB(); }

    public boolean isNewSkySelected() { return sky.getValue() && skyMode.getValue() == SkyMode.New; }

    public enum SkyMode { COLOR, TEXTURE, SHADER, New }
    public enum NewSkyStyle { Cine, Aurora, BlackHole, Dusk, Local, Nebula }
    public enum LocalSkyMode { MouseFollow, Fixed }

    public enum ShaderStyle {
        GALAXY,
        NEBULA,
        ECLIPSE,
        BLACKHOLE,
        BLACKHOLE2
    }

    public enum ParticleMode { OFF, SNOWFLAKE, STARS, HEARTS, DOLLARS, BLOOM }
    public enum ParticlePhysics { FLY, DROP }
}
