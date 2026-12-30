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
    private static final int PARTICLE_COUNT = 28;
    private static final int PARTICLE_LIFETIME = 60;
    private static final double SPAWN_RADIUS = 1.35;
    private final List<HeartParticle> particles = new ArrayList<>();
    private double lastPlayerX;
    private double lastPlayerY;
    private double lastPlayerZ;
    private boolean trackingPlayer;

    public ParticleModule() {
        super("Particle", "Shows floating heart particles around the player.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        particles.clear();
        trackingPlayer = false;
    }

    @Override
    public void onDisable() {
        particles.clear();
        trackingPlayer = false;
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            particles.clear();
            trackingPlayer = false;
            return;
        }

        double playerX = mc.player.getX();
        double playerY = mc.player.getY();
        double playerZ = mc.player.getZ();
        if (trackingPlayer) {
            double deltaX = playerX - lastPlayerX;
            double deltaY = playerY - lastPlayerY;
            double deltaZ = playerZ - lastPlayerZ;
            for (HeartParticle particle : particles) particle.translate(deltaX, deltaY, deltaZ);
        }
        lastPlayerX = playerX;
        lastPlayerY = playerY;
        lastPlayerZ = playerZ;
        trackingPlayer = true;

        for (Iterator<HeartParticle> iterator = particles.iterator(); iterator.hasNext();) {
            if (iterator.next().tick()) iterator.remove();
        }

        while (particles.size() < PARTICLE_COUNT) {
            particles.add(spawnParticle());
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
            if (camera.distanceToSqr(position) > 32.0 * 32.0) continue;

            float progress = Math.max(0.0f, Math.min(1.0f,
                    (particle.age - partial) / (float) PARTICLE_LIFETIME));
            float pulse = 0.88f + 0.12f * Mth.sin((particle.age + partial) * 0.16f);
            float size = particle.size * pulse;
            int alpha = Math.round(220.0f * progress);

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
        double radius = 0.25 + RANDOM.nextDouble() * SPAWN_RADIUS;
        double x = mc.player.getX() + Math.cos(angle) * radius;
        double z = mc.player.getZ() + Math.sin(angle) * radius;
        double y = mc.player.getY() + 0.15 + RANDOM.nextDouble() * 1.75;
        double drift = 0.002 + RANDOM.nextDouble() * 0.006;
        return new HeartParticle(x, y, z,
                -Math.cos(angle) * drift, 0.012 + RANDOM.nextDouble() * 0.012,
                -Math.sin(angle) * drift, PARTICLE_LIFETIME, 0.075f + RANDOM.nextFloat() * 0.055f);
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

        private void translate(double deltaX, double deltaY, double deltaZ) {
            x += deltaX;
            previousX += deltaX;
            y += deltaY;
            previousY += deltaY;
            z += deltaZ;
            previousZ += deltaZ;
        }

        private Vec3 interpolate(float delta) {
            return new Vec3(Mth.lerp(delta, previousX, x),
                    Mth.lerp(delta, previousY, y), Mth.lerp(delta, previousZ, z));
        }
    }
}
