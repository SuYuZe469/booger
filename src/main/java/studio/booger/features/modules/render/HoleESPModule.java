package studio.booger.features.modules.render;

import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.manager.HoleManager;
import studio.booger.util.render.PhobosHoleRenderer;
import studio.booger.util.render.TrollHoleRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

public class HoleESPModule extends Module {
    public enum RenderMode { Phobos, TrollHack }
    public final Setting<RenderMode> renderMode = mode("RenderMode", RenderMode.Phobos);
    public final Setting<TrollHoleRenderer.Style> trollStyle = mode("TrollStyle", TrollHoleRenderer.Style.Glow);
    public final Setting<Boolean> filled = bool("Filled", true);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Boolean> flatOutline = bool("FlatOutline", true);
    public final Setting<Double> range = num("Range", 12.3, 1.0, 100.0);
    public final Setting<Integer> limit = num("Limit", 31, 0, 300);
    public final Setting<Float> glowAlpha = num("GlowAlpha", 1.2f, 0.1f, 8.0f, 0.05f);

    public final Setting<Boolean> safe = bool("Safe", true);
    public final Setting<Color> safeBox = color("SafeBox", 85, 150, 85, 75);
    public final Setting<Color> safeLine = color("SafeLine", 0, 255, 0, 255);
    public final Setting<Float> safeWidth = num("SafeWidth", 1.0f, 0.0f, 3.0f);
    public final Setting<Float> safeHeight = num("SafeHeight", 0.8f, 0.0f, 2.0f);
    public final Setting<Boolean> safeGlow = bool("SafeGlow", true);
    public final Setting<Color> safeGlowColor = color("SafeGlowColor", 0, 255, 0, 30);
    public final Setting<Boolean> unsafe = bool("Unsafe", false);
    public final Setting<Color> unsafeBox = color("UnsafeBox", 108, 43, 43, 50);
    public final Setting<Color> unsafeLine = color("UnsafeLine", 255, 0, 0, 255);
    public final Setting<Float> unsafeWidth = num("UnsafeWidth", 1.0f, 0.0f, 3.0f);
    public final Setting<Float> unsafeHeight = num("UnsafeHeight", 1.0f, 0.0f, 2.0f);
    public final Setting<Boolean> unsafeGlow = bool("UnsafeGlow", true);
    public final Setting<Color> unsafeGlowColor = color("UnsafeGlowColor", 255, 0, 0, 30);
    public final Setting<Boolean> longHoles = bool("Long", false);
    public final Setting<Color> longBox = color("LongBox", 255, 0, 255, 50);
    public final Setting<Color> longLine = color("LongLine", 255, 0, 255, 255);
    public final Setting<Float> longWidth = num("LongWidth", 1.0f, 0.0f, 3.0f);
    public final Setting<Float> longHeight = num("LongHeight", 1.0f, 0.0f, 2.0f);
    public final Setting<Boolean> longGlow = bool("LongGlow", true);
    public final Setting<Color> longGlowColor = color("LongGlowColor", 255, 0, 255, 30);
    public final Setting<Boolean> wide = bool("Wide", false);
    public final Setting<Color> wideBox = color("WideBox", 0, 255, 255, 50);
    public final Setting<Color> wideLine = color("WideLine", 0, 255, 255, 255);
    public final Setting<Float> wideWidth = num("WideWidth", 1.0f, 0.0f, 3.0f);
    public final Setting<Float> wideHeight = num("WideHeight", 1.0f, 0.0f, 2.0f);
    public final Setting<Boolean> wideGlow = bool("WideGlow", true);
    public final Setting<Color> wideGlowColor = color("WideGlowColor", 0, 255, 255, 30);
    public final Setting<Boolean> fade = bool("Fade", true);
    public final Setting<Double> minRange = num("MinRange", 5.2, 1.0, 64.0), maxRange = num("MaxRange", 8.8, 2.0, 128.0);
    private List<TrollHoleRenderer.Entry> trollEntries = List.of();
    private ClientLevel trollLevel;
    private TrollHoleRenderer.Style cachedStyle;
    private long trollUpdateTime;
    private final List<PhobosHoleRenderer.Entry> phobosEntries = new ArrayList<>();

    public HoleESPModule() {
        super("HoleESP", "Shows safe and unsafe holes", Category.RENDER);
        trollStyle.setVisibility(v -> renderMode.getValue() == RenderMode.TrollHack);
        filled.setVisibility(v -> renderMode.getValue() == RenderMode.TrollHack);
        outline.setVisibility(v -> renderMode.getValue() == RenderMode.TrollHack);
        flatOutline.setVisibility(v -> renderMode.getValue() == RenderMode.TrollHack
                && trollStyle.getValue() == TrollHoleRenderer.Style.Glow && outline.getValue());
        glowAlpha.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos);
        safeBox.setParent(safe); safeLine.setParent(safe); safeWidth.setParent(safe); safeHeight.setParent(safe);
        safeGlow.setParent(safe); safeGlowColor.setParent(safeGlow);
        unsafeBox.setParent(unsafe); unsafeLine.setParent(unsafe); unsafeWidth.setParent(unsafe); unsafeHeight.setParent(unsafe);
        unsafeGlow.setParent(unsafe); unsafeGlowColor.setParent(unsafeGlow);
        longBox.setParent(longHoles); longLine.setParent(longHoles); longWidth.setParent(longHoles); longHeight.setParent(longHoles);
        longGlow.setParent(longHoles); longGlowColor.setParent(longGlow);
        wideBox.setParent(wide); wideLine.setParent(wide); wideWidth.setParent(wide); wideHeight.setParent(wide);
        wideGlow.setParent(wide); wideGlowColor.setParent(wideGlow);
        safeBox.setVisibility(v -> safe.getValue() && safe.isExpanded());
        safeLine.setVisibility(v -> safe.getValue() && safe.isExpanded());
        safeWidth.setVisibility(v -> safe.getValue() && safe.isExpanded());
        safeHeight.setVisibility(v -> safe.getValue() && safe.isExpanded() && usesHeight());
        safeGlow.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && safe.getValue() && safe.isExpanded());
        safeGlowColor.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && safe.getValue() && safe.isExpanded() && safeGlow.getValue());
        unsafeBox.setVisibility(v -> unsafe.getValue() && unsafe.isExpanded());
        unsafeLine.setVisibility(v -> unsafe.getValue() && unsafe.isExpanded());
        unsafeWidth.setVisibility(v -> unsafe.getValue() && unsafe.isExpanded());
        unsafeHeight.setVisibility(v -> unsafe.getValue() && unsafe.isExpanded() && usesHeight());
        unsafeGlow.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && unsafe.getValue() && unsafe.isExpanded());
        unsafeGlowColor.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && unsafe.getValue() && unsafe.isExpanded() && unsafeGlow.getValue());
        longBox.setVisibility(v -> longHoles.getValue() && longHoles.isExpanded());
        longLine.setVisibility(v -> longHoles.getValue() && longHoles.isExpanded());
        longWidth.setVisibility(v -> longHoles.getValue() && longHoles.isExpanded());
        longHeight.setVisibility(v -> longHoles.getValue() && longHoles.isExpanded() && usesHeight());
        longGlow.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && longHoles.getValue() && longHoles.isExpanded());
        longGlowColor.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && longHoles.getValue() && longHoles.isExpanded() && longGlow.getValue());
        wideBox.setVisibility(v -> wide.getValue() && wide.isExpanded());
        wideLine.setVisibility(v -> wide.getValue() && wide.isExpanded());
        wideWidth.setVisibility(v -> wide.getValue() && wide.isExpanded());
        wideHeight.setVisibility(v -> wide.getValue() && wide.isExpanded() && usesHeight());
        wideGlow.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && wide.getValue() && wide.isExpanded());
        wideGlowColor.setVisibility(v -> renderMode.getValue() == RenderMode.Phobos && wide.getValue() && wide.isExpanded() && wideGlow.getValue());
        minRange.setVisibility(v -> fade.getValue());
        maxRange.setVisibility(v -> fade.getValue());
    }
    @Override
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) {
            clearTrollCache();
            phobosEntries.clear();
            return;
        }
        if (renderMode.getValue() == RenderMode.TrollHack) {
            phobosEntries.clear();
            renderTroll(event);
            return;
        }
        clearTrollCache();
        renderPhobos(event);
    }

    private void renderPhobos(Render3DEvent event) {
        phobosEntries.clear();
        int maxHoles = limit.getValue();
        if (maxHoles <= 0) return;
        double rangeSq = range.getValue() * range.getValue();
        boolean fading = fade.getValue();
        double far = maxRange.getValue(), span = far - minRange.getValue();
        float glowFactor = glowAlpha.getValue();
        var profiles = new EnumMap<HoleManager.HoleType, Profile>(HoleManager.HoleType.class);
        int visited = 0;
        for (HoleManager.Hole hole : studio.booger.Booger.holeManager.getHoles()) {

            if (visited++ >= maxHoles) break;
            double distanceSq = mc.player.distanceToSqr(hole.pos().getX() + 0.5,
                    hole.pos().getY() + 0.5, hole.pos().getZ() + 0.5);
            if (distanceSq > rangeSq) continue;
            Profile p = profiles.computeIfAbsent(hole.holeType(), this::profile);
            if (!p.enabled) continue;
            float opacity = fading ? (float) Math.max(0.0, Math.min(1.0,
                    (far - Math.sqrt(distanceSq)) / span)) : 1.0f;
            int boxColor = scaledColor(p.box, opacity);
            int lineColor = p.width > 0.0f ? scaledColor(p.line, opacity) : 0;
            int glowColor = p.glow && p.height > 0.0f ? scaledColor(p.glowColor, opacity * glowFactor) : 0;
            if (((boxColor | lineColor | glowColor) >>> 24) == 0) continue;
            AABB box = new AABB(hole.pos().getX(), hole.pos().getY(), hole.pos().getZ(),
                    hole.pos().getX() + hole.width(), hole.pos().getY() + p.height, hole.pos().getZ() + hole.depth());
            phobosEntries.add(new PhobosHoleRenderer.Entry(box, boxColor, lineColor, glowColor, p.width, p.glow));
        }
        PhobosHoleRenderer.render(event.getMatrix(), mc.getEntityRenderDispatcher().camera.position(), phobosEntries);
    }
    private void renderTroll(Render3DEvent event) {
        if (limit.getValue() <= 0 || (!filled.getValue() && !outline.getValue())) {
            clearTrollCache();
            return;
        }
        long now = System.nanoTime();
        TrollHoleRenderer.Style style = trollStyle.getValue();
        if (trollLevel != mc.level || cachedStyle != style || now - trollUpdateTime >= 41_000_000L) {

            var entries = new ArrayList<TrollHoleRenderer.Entry>();
            var profiles = new EnumMap<HoleManager.HoleType, Profile>(HoleManager.HoleType.class);
            for (HoleManager.HoleType type : HoleManager.HoleType.values()) profiles.put(type, profile(type));
            double rangeSq = range.getValue() * range.getValue();
            double near = Math.min(minRange.getValue(), maxRange.getValue());
            double far = Math.max(minRange.getValue(), maxRange.getValue());
            for (HoleManager.Hole hole : studio.booger.Booger.holeManager.getHoles()) {
                Profile p = profiles.get(hole.holeType());
                if (!p.enabled) continue;
                double distanceSq = mc.player.distanceToSqr(hole.pos().getX() + hole.width() * 0.5,
                        hole.pos().getY() + 0.5, hole.pos().getZ() + hole.depth() * 0.5);
                if (distanceSq > rangeSq) continue;
                double distance = Math.sqrt(distanceSq);
                float opacity = !fade.getValue() ? 1.0f : far == near ? (distance < far ? 1.0f : 0.0f)
                        : (float) Math.clamp((far - distance) / (far - near), 0.0, 1.0);
                if (opacity <= 0.0f) continue;
                int fillColor = alpha(p.box, opacity).getRGB();
                int lineColor = alpha(p.line, opacity).getRGB();
                if ((!filled.getValue() || (fillColor >>> 24) == 0)
                        && (!outline.getValue() || (lineColor >>> 24) == 0 || p.width <= 0.0f)) continue;
                double y = hole.pos().getY() - (style == TrollHoleRenderer.Style.BlockFloor ? 1.0 : 0.0);
                double height = style == TrollHoleRenderer.Style.Glow ? p.height : 1.0;
                AABB box = new AABB(hole.pos().getX(), y, hole.pos().getZ(),
                        hole.pos().getX() + hole.width(), y + height, hole.pos().getZ() + hole.depth());
                entries.add(new TrollHoleRenderer.Entry(box, fillColor, lineColor, p.width));
                if (entries.size() >= limit.getValue()) break;
            }
            trollEntries = entries;
            trollLevel = mc.level;
            cachedStyle = style;
            trollUpdateTime = now;
        }
        TrollHoleRenderer.render(event.getMatrix(), mc.gameRenderer.getMainCamera().position(),
                trollEntries, style, filled.getValue(), outline.getValue(), flatOutline.getValue());
    }

    @Override
    public void onDisable() {
        clearTrollCache();
        phobosEntries.clear();
    }

    private void clearTrollCache() {
        trollEntries = List.of();
        trollLevel = null;
        cachedStyle = null;
        trollUpdateTime = 0L;
    }

    private boolean usesHeight() {
        return renderMode.getValue() == RenderMode.Phobos || trollStyle.getValue() == TrollHoleRenderer.Style.Glow;
    }

    private Profile profile(HoleManager.HoleType type) {
        if (type == HoleManager.HoleType.SAFE) return new Profile(safe.getValue(), safeBox.getValue(), safeLine.getValue(), safeGlowColor.getValue(), safeGlow.getValue(), safeHeight.getValue(), safeWidth.getValue());
        if (type == HoleManager.HoleType.UNSAFE) return new Profile(unsafe.getValue(), unsafeBox.getValue(), unsafeLine.getValue(), unsafeGlowColor.getValue(), unsafeGlow.getValue(), unsafeHeight.getValue(), unsafeWidth.getValue());
        if (type == HoleManager.HoleType.LONG_SAFE || type == HoleManager.HoleType.LONG_UNSAFE) return new Profile(longHoles.getValue(), longBox.getValue(), longLine.getValue(), longGlowColor.getValue(), longGlow.getValue(), longHeight.getValue(), longWidth.getValue());
        return new Profile(wide.getValue(), wideBox.getValue(), wideLine.getValue(), wideGlowColor.getValue(), wideGlow.getValue(), wideHeight.getValue(), wideWidth.getValue());
    }
    private static Color alpha(Color c, float factor) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(c.getAlpha() * factor)))); }
    private static int scaledColor(Color color, float factor) {
        int opacity = Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor)));
        return (color.getRGB() & 0x00FFFFFF) | (opacity << 24);
    }
    private record Profile(boolean enabled, Color box, Color line, Color glowColor, boolean glow, float height, float width) {}
}
