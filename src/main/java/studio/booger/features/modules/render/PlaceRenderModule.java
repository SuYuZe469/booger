package studio.booger.features.modules.render;

import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.animation.Easing;
import studio.booger.util.render.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

import java.awt.Color;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class PlaceRenderModule extends Module {
    public static PlaceRenderModule INSTANCE;
    private final Map<BlockPos, PlaceEntry> entries = new LinkedHashMap<>();

    public final Setting<Integer> fadeTime = num("FadeTime", 777, 0, 3000);
    public final Setting<Integer> timeout = num("Timeout", 500, 0, 3000);
    public final Setting<Color> box = color("Box", 105, 216, 216, 255);
    public final Setting<Boolean> boxDraw = bool("BoxDraw", true);
    public final Setting<Color> fill = color("Fill", 98, 207, 216, 21);
    public final Setting<Boolean> fillDraw = bool("FillDraw", true);
    public final Setting<Color> tryPlaceBox = color("TryPlaceBox", 178, 178, 178, 255);
    public final Setting<Boolean> tryBoxDraw = bool("TryBoxDraw", false);
    public final Setting<Color> tryPlaceFill = color("TryPlaceFill", 255, 119, 119, 157);
    public final Setting<Boolean> tryFillDraw = bool("TryFillDraw", false);
    public final Setting<Boolean> noFail = bool("NoFail", false);
    public final Setting<Boolean> through = bool("Through", true);
    public final Setting<Easing> ease = mode("Ease", Easing.OUT_CUBIC);
    public final Setting<Mode> mode = mode("Mode", Mode.SHRINK);

    public PlaceRenderModule() {
        super("PlaceRender", "Renders recently placed blocks.", Category.RENDER);
        INSTANCE = this;
        enabled.setValue(true);
    }

    public static void notifyPlaced(BlockPos pos) {
        if (INSTANCE != null && INSTANCE.isEnabled()) INSTANCE.create(pos);
    }

    public void create(BlockPos pos) {
        if (pos != null) entries.put(pos.immutable(), new PlaceEntry(pos.immutable()));
    }

    @Override
    public void onDisable() {
        entries.clear();
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck() || entries.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, PlaceEntry>> iterator = entries.entrySet().iterator();
        while (iterator.hasNext()) {
            PlaceEntry entry = iterator.next().getValue();
            if (entry.draw(event, now)) iterator.remove();
        }
    }

    public enum Mode { FADE, SHRINK, ALL }

    private final class PlaceEntry {
        private final BlockPos pos;
        private final long created = System.currentTimeMillis();
        private long becameSolid;
        private boolean solid;

        private PlaceEntry(BlockPos pos) {
            this.pos = pos;
        }

        private boolean draw(Render3DEvent event, long now) {
            boolean air = mc.level.getBlockState(pos).isAir();
            if (!solid) {
                if (air) {
                    if (!noFail.getValue() && now - created <= timeout.getValue()) {
                        AABB aabb = new AABB(pos);
                        if (tryFillDraw.getValue()) RenderUtil.drawBoxFilled(event.getMatrix(), aabb, tryPlaceFill.getValue());
                        if (tryBoxDraw.getValue()) RenderUtil.drawBox(event.getMatrix(), aabb, tryPlaceBox.getValue(), 1.0f);
                        return false;
                    }
                    return true;
                }
                solid = true;
                becameSolid = now;
            }

            float progress = fadeTime.getValue() == 0 ? 1.0f
                    : Easing.toDelta(becameSolid, fadeTime.getValue().floatValue());
            float eased = ease.getValue().inc(progress);
            if (eased >= 1.0f) return true;
            float alpha = mode.getValue() == Mode.SHRINK ? 1.0f : 1.0f - eased;
            float shrink = mode.getValue() == Mode.FADE ? 0.0f : eased;
            AABB aabb = new AABB(pos).inflate(-shrink * 0.5);
            if (fillDraw.getValue()) RenderUtil.drawBoxFilled(event.getMatrix(), aabb, withAlpha(fill.getValue(), alpha));
            if (boxDraw.getValue()) RenderUtil.drawBox(event.getMatrix(), aabb, withAlpha(box.getValue(), alpha), 1.0f);
            return false;
        }
    }

    private static Color withAlpha(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor))));
    }
}
