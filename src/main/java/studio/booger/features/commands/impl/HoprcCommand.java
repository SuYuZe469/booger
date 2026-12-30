package studio.booger.features.commands.impl;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.commands.Command;
import studio.booger.manager.CommandManager;
import studio.booger.util.render.Layers;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import static com.mojang.brigadier.arguments.BoolArgumentType.getBool;

public final class HoprcCommand extends Command {
    private static final Identifier HEART = Identifier.fromNamespaceAndPath(
            "booger", "textures/particles/heart.png");
    private static final Identifier EFFECT_ID = Identifier.fromNamespaceAndPath("booger", "hoprc");
    private static Holder<MobEffect> EFFECT;
    private static final Random RANDOM = new Random();
    private static final int MAX_PARTICLES = 36;
    private static final int EFFECT_AMPLIFIER = 2;
    private static final String TARGET_NAME = "HoPRCandCHI";
    private static final double CHECK_RANGE_SQR = 64.0 * 64.0;

    public static void registerEffect() {
        if (EFFECT == null) {
            EFFECT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, EFFECT_ID,
                    new HoprcStatusEffect());
        }
    }

    private final List<HeartParticle> particles = new ArrayList<>();
    private boolean enabled;
    private boolean check = true;
    private boolean checkTriggered;
    private int ticks;

    public HoprcCommand() {
        super("hoprc");
        setDescription("Enables or disables the HoPRC effect");
        registerEffect();
        EVENT_BUS.register(this);
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(argument("enabled", BoolArgumentType.bool())
                .executes(context -> setEnabled(getBool(context, "enabled"))));
        builder.then(literal("check")
                .then(argument("enabled", BoolArgumentType.bool())
                        .executes(context -> setCheckEnabled(getBool(context, "enabled")))));
    }

    private int setEnabled(boolean value) {
        applyEnabled(value);
        persistState();
        return success("HoPRC is now %s", value ? "{green}enabled" : "{red}disabled");
    }

    private int setCheckEnabled(boolean value) {
        check = value;
        if (!value) checkTriggered = false;
        persistState();
        return success("HoPRC auto check is now %s", value ? "{green}enabled" : "{red}disabled");
    }

    private void applyEnabled(boolean value) {
        if (value && !enabled) {
            enabled = true;
            ticks = 0;
            particles.clear();
        } else if (!value) {
            enabled = false;
            checkTriggered = false;
            particles.clear();
            if (!nullCheck()) mc.player.removeEffect(EFFECT);
        }
    }

    private void persistState() {
        if (Booger.configManager != null) Booger.configManager.save();
    }

    public void restoreState(boolean enabled, boolean check) {
        this.check = check;
        applyEnabled(enabled);
    }

    public boolean isEnabledState() {
        return enabled;
    }

    public boolean isCheckEnabled() {
        return check;
    }

    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (nullCheck()) {
            particles.clear();
            checkTriggered = false;
            return;
        }

        if (!enabled && check) {
            Player target = mc.level.getEntitiesOfClass(Player.class,
                            mc.player.getBoundingBox().inflate(64.0),
                            player -> player != mc.player
                                    && player.isAlive()
                                    && TARGET_NAME.equals(player.getGameProfile().name()))
                    .stream()
                    .filter(player -> mc.player.distanceToSqr(player) <= CHECK_RANGE_SQR)
                    .findFirst()
                    .orElse(null);
            if (target == null) {
                checkTriggered = false;
            } else if (!checkTriggered) {
                checkTriggered = true;
                applyEnabled(true);
                persistState();
                mc.player.displayClientMessage(Component.literal(
                        "发现小涩猫娘 Ho，哇哇哇，发情了..."
                ).withStyle(style -> style.withColor(0xFF69B4)), false);
            }
        }

        if (!enabled) {
            particles.clear();
            return;
        }

        ticks++;
        updateVanillaEffect();
        for (Iterator<HeartParticle> iterator = particles.iterator(); iterator.hasNext();) {
            if (iterator.next().tick()) iterator.remove();
        }

        int level = getLevel();
        int target = Math.min(MAX_PARTICLES, 8 + level * 5);
        if (ticks % 2 == 0) {
            while (particles.size() < target) spawnParticle(level);
        }
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!enabled || nullCheck() || particles.isEmpty()) return;

        Vec3 camera = mc.getEntityRenderDispatcher().camera.position();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f matrix = event.getMatrix().last().pose();
        Vector3f right = cameraBasis(1.0f, 0.0f);
        Vector3f up = cameraBasis(0.0f, 1.0f);
        int rendered = 0;
        for (HeartParticle particle : particles) {
            if (camera.distanceToSqr(particle.x, particle.y, particle.z) > 64.0 * 64.0) continue;
            Vec3 position = particle.interpolate(event.getDelta());
            float size = particle.size * (0.85f + 0.15f * Mth.sin((ticks + event.getDelta()) * 0.15f));
            int alpha = Math.round(255.0f * particle.alpha(event.getDelta()));

            vertex(buffer, matrix, position, right, up, camera, -size, size, 0.0f, 0.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, size, size, 1.0f, 0.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, size, -size, 1.0f, 1.0f, alpha);
            vertex(buffer, matrix, position, right, up, camera, -size, -size, 0.0f, 1.0f, alpha);
            rendered++;
        }
        if (rendered > 0) Layers.particle(HEART).draw(buffer.buildOrThrow());
    }

    private void updateVanillaEffect() {

        MobEffectInstance current = mc.player.getEffect(EFFECT);
        if (current == null || current.getAmplifier() != EFFECT_AMPLIFIER
                || !current.isInfiniteDuration()) {
            mc.player.addEffect(new MobEffectInstance(EFFECT, MobEffectInstance.INFINITE_DURATION,
                    EFFECT_AMPLIFIER, false, true, true));
        }
    }

    private void spawnParticle(int level) {
        double angle = RANDOM.nextDouble() * Math.PI * 2.0;
        double radius = 0.2 + RANDOM.nextDouble() * 0.55;
        particles.add(new HeartParticle(
                mc.player.getX() + Math.cos(angle) * radius,
                mc.player.getY() + 0.15 + RANDOM.nextDouble() * 1.15,
                mc.player.getZ() + Math.sin(angle) * radius,
                (RANDOM.nextDouble() - 0.5) * 0.008,
                0.018 + level * 0.004 + RANDOM.nextDouble() * 0.018,
                (RANDOM.nextDouble() - 0.5) * 0.008,
                28 + RANDOM.nextInt(22),
                0.075f + level * 0.012f));
    }

    private int getLevel() {
        return EFFECT_AMPLIFIER + 1;
    }

    private static final class HoprcStatusEffect extends MobEffect {
        private HoprcStatusEffect() {
            super(MobEffectCategory.BENEFICIAL, 0xFFFF5F9E);
        }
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
        private double x, y, z;
        private double previousX, previousY, previousZ;
        private final double motionX, motionY, motionZ;
        private final int maxAge;
        private int age;
        private final float size;

        private HeartParticle(double x, double y, double z, double motionX, double motionY,
                              double motionZ, int maxAge, float size) {
            this.x = this.previousX = x;
            this.y = this.previousY = y;
            this.z = this.previousZ = z;
            this.motionX = motionX;
            this.motionY = motionY;
            this.motionZ = motionZ;
            this.maxAge = maxAge;
            this.age = maxAge;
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
            return new Vec3(Mth.lerp(delta, previousX, x), Mth.lerp(delta, previousY, y),
                    Mth.lerp(delta, previousZ, z));
        }

        private float alpha(float delta) {
            return Math.max(0.0f, Math.min(1.0f,
                    (float) (age - delta) / (float) maxAge));
        }
    }
}
