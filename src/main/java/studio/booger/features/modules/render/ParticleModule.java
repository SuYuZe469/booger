package studio.booger.features.modules.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.util.render.Layers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public final class ParticleModule extends Module {
    private static final Identifier HEART = Identifier.fromNamespaceAndPath(
            "booger", "textures/particles/heart.png");
    private static final Random RANDOM = new Random();
    private static final int PARTICLE_COUNT = 23;
    private static final int PARTICLE_LEVEL = 3;
    private final List<HeartParticle> particles = new ArrayList<>();
    private int ticks;

    public ParticleModule() {
        super("Particle", "Shows floating heart particles around the player.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        particles.clear();
        ticks = 0;
    }

    @Override
    public void onDisable() {
        particles.clear();
        ticks = 0;
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            particles.clear();
            return;
        }

        ticks++;
        for (Iterator<HeartParticle> iterator = particles.iterator(); iterator.hasNext();) {
            if (iterator.next().tick()) iterator.remove();
        }

        if (ticks % 2 == 0) {
            while (particles.size() < PARTICLE_COUNT) {
                particles.add(spawnParticle());
            }
        }
    }

    @Override
    public void onRender3D(Render3DEvent event) {
        if (nullCheck() || particles.isEmpty()) return;

        Vec3 camera = mc.getEntityRenderDispatcher().camera.position();
        Matrix4f matrix = event.getMatrix().last().pose();
        Vector3f right = cameraBasis(1.0f, 0.0f);
        Vector3f up = cameraBasis(0.0f, 1.0f);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        float partial = event.getDelta();
        int rendered = 0;

        for (HeartParticle particle : particles) {
            Vec3 position = particle.interpolate(partial);
            if (camera.distanceToSqr(position) > 64.0 * 64.0) continue;

            float size = particle.size
                    * (0.85f + 0.15f * Mth.sin((ticks + partial) * 0.15f));
            int alpha = Math.round(255.0f * particle.alpha(partial));

            vertex(buffer, matrix, position, right, up, camera, -size, size, 0.0f, 0.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, size, size, 1.0f, 0.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, size, -size, 1.0f, 1.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, -size, -size, 0.0f, 1.0f, alpha);
            rendered++;
        }

        if (rendered > 0) Layers.particle(HEART).draw(buffer.buildOrThrow());
    }

    private HeartParticle spawnParticle() {
        double angle = RANDOM.nextDouble() * Math.PI * 2.0;
        double radius = 0.2 + RANDOM.nextDouble() * 0.55;
        double x = mc.player.getX() + Math.cos(angle) * radius;
        double y = mc.player.getY() + 0.15 + RANDOM.nextDouble() * 1.15;
        double z = mc.player.getZ() + Math.sin(angle) * radius;
        double motionX = (RANDOM.nextDouble() - 0.5) * 0.008;
        double motionY = 0.018 + PARTICLE_LEVEL * 0.004 + RANDOM.nextDouble() * 0.018;
        double motionZ = (RANDOM.nextDouble() - 0.5) * 0.008;
        return new HeartParticle(x, y, z, motionX, motionY, motionZ,
                28 + RANDOM.nextInt(22), 0.075f + PARTICLE_LEVEL * 0.012f);
    }

    private Vector3f cameraBasis(float x, float y) {
        return new Vector3f(x, y, 0.0f)
                .rotate(new org.joml.Quaternionf(mc.gameRenderer.getMainCamera().rotation()));
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, Vec3 center,
                               Vector3f right, Vector3f up, Vec3 camera,
                               float x, float y, float u, float v, int alpha) {
        float px = (float) (center.x - camera.x) + right.x() * x + up.x() * y;
        float py = (float) (center.y - camera.y) + right.y() * x + up.y() * y;
        float pz = (float) (center.z - camera.z) + right.z() * x + up.z() * y;
        buffer.addVertex(matrix, px, py, pz).setUv(u, v).setColor(255, 110, 170, alpha);
    }

    private static final class HeartParticle {
        private double x;
        private double y;
        private double z;
        private double previousX;
        private double previousY;
        private double previousZ;
        private final double motionX;
        private final double motionY;
        private final double motionZ;
        private int age;
        private final int maxAge;
        private final float size;

        private HeartParticle(double x, double y, double z, double motionX, double motionY,
                              double motionZ, int maxAge, float size) {
            this.x = this.previousX = x;
            this.y = this.previousY = y;
            this.z = this.previousZ = z;
            this.motionX = motionX;
            this.motionY = motionY;
            this.motionZ = motionZ;
            this.age = this.maxAge = maxAge;
            this.size = size;
        }

        private boolean tick() {
            previousX = x;
            previousY = y;
            previousZ = z;
            x += motionX;
            y += motionY;
            z += motionZ;
            return --age <= 0;
        }

        private Vec3 interpolate(float delta) {
            return new Vec3(Mth.lerp(delta, previousX, x),
                    Mth.lerp(delta, previousY, y), Mth.lerp(delta, previousZ, z));
        }

        private float alpha(float delta) {
            return Math.max(0.0f, Math.min(1.0f,
                    (float) (age - delta) / (float) maxAge));
        }
    }
}
