package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.event.impl.render.RenderBlockOutlineEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.combat.AutoCrystalModule;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class BlockHighlightModule extends Module {
    public static BlockHighlightModule INSTANCE;

    public final Setting<Color> box = color("Box", 255, 255, 255, 16);
    public final Setting<Color> line = color("Line", 248, 239, 239, 255);
    public final Setting<Float> width = num("Width", 1.2f, 0.0f, 2.0f);
    public final Setting<Boolean> depth = bool("Depth", false);
    public final Setting<Boolean> fade = bool("Fade", true);
    public final Setting<Long> time = num("Time", 500L, 0L, 1000L, 1L);
    public final Setting<Boolean> animation = bool("Animation", true);
    public final Setting<Float> speed = num("Speed", 1.0f, 0.0f, 1.0f);

    private final AnimatedBox animatedBox = new AnimatedBox();
    private final List<FadeBox> fadingBoxes = new ArrayList<>();
    private Block target;
    private long lastFrameTime;

    public BlockHighlightModule() {
        super("BlockHighlight", "Highlights the block you're looking at", Category.RENDER);
        INSTANCE = this;

        speed.setParent(animation);
        speed.setVisibility(v -> animation.getValue() && animation.isExpanded());
        time.setParent(fade);
        time.setVisibility(v -> fade.getValue() && fade.isExpanded());
    }

    @Oa7hExclude
    @Override
    public String getDisplayInfo() {
        return target != null ? target.getName().getString() : null;
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        target = null;
        fadingBoxes.clear();
    }

    @Oa7hExclude
    @Subscribe
    public void onRenderBlockOutline(RenderBlockOutlineEvent event) {
        event.cancel();
    }

    @Oa7hExclude
    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;

        long nowNs = System.nanoTime();
        float frameSeconds = lastFrameTime == 0L ? 0.0f : Math.min((nowNs - lastFrameTime) * 1.0E-9f, 0.25f);
        lastFrameTime = nowNs;
        animatedBox.update(speed.getValue() * 20.0f, frameSeconds);
        long now = System.currentTimeMillis();
        fadingBoxes.removeIf(fadeBox -> fadeBox.expired(now));

        BlockPos hitPos = hitBlock();
        if (hitPos == null) {
            target = null;
            drawFadingBoxes(event, now);
            return;
        }

        if (hitPos.equals(BlockPos.containing(mc.getEntityRenderDispatcher().camera.position()))) {
            drawFadingBoxes(event, now);
            return;
        }

        BlockPos breakPos = SpeedMineModule.getBreakPos();
        if (breakPos != null && breakPos.equals(hitPos)) {
            drawFadingBoxes(event, now);
            return;
        }
        BlockPos renderPos = AutoCrystalModule.getRenderPos();
        if (renderPos != null && renderPos.equals(hitPos)) {
            drawFadingBoxes(event, now);
            return;
        }

        BlockState state = mc.level.getBlockState(hitPos);
        VoxelShape shape = state.getShape(mc.level, hitPos);
        if (shape.isEmpty()) {
            target = state.getBlock();
            drawFadingBoxes(event, now);
            return;
        }

        target = state.getBlock();
        AABB exactBox = shape.bounds().move(hitPos.getX(), hitPos.getY(), hitPos.getZ());
        animatedBox.set(exactBox, false);

        if (fade.getValue()) {

            fadingBoxes.removeIf(fadeBox -> hitPos.equals(fadeBox.pos));
            AABB drawnBox = animation.getValue() ? animatedBox.get() : exactBox;
            fadingBoxes.add(new FadeBox(hitPos, drawnBox, box.getValue(), line.getValue(),
                    width.getValue(), depth.getValue(), now, time.getValue()));
        } else if (animation.getValue()) {
            drawBox(event, animatedBox.get(), box.getValue(), line.getValue(),
                    width.getValue(), depth.getValue());
        } else {
            drawBox(event, exactBox, box.getValue(), line.getValue(),
                    width.getValue(), depth.getValue());
        }

        drawFadingBoxes(event, now);
    }

    @Oa7hExclude
    private BlockPos hitBlock() {
        if (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) return null;
        return mc.hitResult instanceof BlockHitResult result ? result.getBlockPos() : null;
    }

    @Oa7hExclude
    private void drawFadingBoxes(Render3DEvent event, long now) {
        for (FadeBox fadeBox : fadingBoxes) {
            Color fill = fadeBox.color(fadeBox.fill, now);
            Color outline = fadeBox.color(fadeBox.line, now);
            drawBox(event, fadeBox.box, fill, outline, fadeBox.width, fadeBox.depth);
        }
    }

    @Oa7hExclude
    private void drawBox(Render3DEvent event, AABB box, Color fill, Color outline, float width, boolean depth) {
        RenderUtil.drawBoxFilled(event.getMatrix(), box, fill, depth);
        RenderUtil.drawBox(event.getMatrix(), box, outline, width, depth);
    }

    private static final class AnimatedBox {
        private final AnimationValue minX = new AnimationValue();
        private final AnimationValue minY = new AnimationValue();
        private final AnimationValue minZ = new AnimationValue();
        private final AnimationValue maxX = new AnimationValue();
        private final AnimationValue maxY = new AnimationValue();
        private final AnimationValue maxZ = new AnimationValue();
        private final AnimationValue[] values = {minX, minY, minZ, maxX, maxY, maxZ};

        void update(float speed, float frameSeconds) {
            for (AnimationValue value : values) {
                value.update(speed, frameSeconds);
            }
        }

        void set(AABB box, boolean snap) {
            if (snap) {
                minX.setCurrent((float) box.minX);
                minY.setCurrent((float) box.minY);
                minZ.setCurrent((float) box.minZ);
                maxX.setCurrent((float) box.maxX);
                maxY.setCurrent((float) box.maxY);
                maxZ.setCurrent((float) box.maxZ);
            } else {
                minX.setTarget((float) box.minX);
                minY.setTarget((float) box.minY);
                minZ.setTarget((float) box.minZ);
                maxX.setTarget((float) box.maxX);
                maxY.setTarget((float) box.maxY);
                maxZ.setTarget((float) box.maxZ);
            }
        }

        AABB get() {
            return new AABB(minX.getCurrent(), minY.getCurrent(), minZ.getCurrent(),
                    maxX.getCurrent(), maxY.getCurrent(), maxZ.getCurrent());
        }
    }

    private static final class AnimationValue {
        private float target;
        private float current;

        void setCurrent(float value) {
            current = value;
        }

        void setTarget(float value) {
            target = value;
        }

        float getCurrent() {
            return current;
        }

        void update(float speed, float frameSeconds) {
            if (frameSeconds <= 0.0f) return;
            float alpha = 1.0f - (float) Math.exp(-speed * frameSeconds);
            float next = current + (target - current) * alpha;
            if (Math.abs(target - next) < 1.0E-4f) next = target;
            current = next;
        }
    }

    private record FadeBox(BlockPos pos, AABB box, Color fill, Color line, float width, boolean depth,
                           long time, long fadeTime) {
        boolean expired(long now) {
            return fadeTime <= 0L || time + fadeTime < now;
        }

        Color color(Color source, long now) {
            if (fadeTime <= 0L) return source;
            float sourceAlpha = source.getAlpha();
            int alpha = (int) Math.max(0.0f, Math.min(sourceAlpha,
                    sourceAlpha / fadeTime * (time + fadeTime - now)));
            return new Color(source.getRed(), source.getGreen(), source.getBlue(), alpha);
        }
    }
}
