package studio.booger.features.modules.render;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

import java.awt.Color;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public class CrystalChamsModule extends Module {
    public static CrystalChamsModule INSTANCE;

    public enum Page { COLOR, ANIMATION }

    public final Setting<Page> page = mode("Page", Page.COLOR);

    public final Setting<Float> scale = num("Scale", 0.8f, 0.1f, 4.0f, 0.1f);
    public final Setting<Integer> modelAlpha = num("ModelAlpha", 51, 0, 255, 1);
    public final Setting<Boolean> renderCore = bool("VanillaCore", false);
    public final Setting<Float> coreScale = num("CoreScale", 1.0f, 0.0f, 3.0f, 0.05f);

    public final Setting<Boolean> renderInner = bool("VanillaInner", false);
    public final Setting<Float> innerScale = num("InnerScale", 1.0f, 0.0f, 3.0f, 0.05f);

    public final Setting<Boolean> renderOuter = bool("VanillaOuter", false);
    public final Setting<Float> outerScale = num("OuterScale", 1.0f, 0.0f, 3.0f, 0.05f);

    public final Setting<Boolean> renderBase = bool("VanillaBase", false);
    public final Setting<Float> baseScale = num("BaseScale", 1.0f, 0.0f, 3.0f, 0.05f);
    public final Setting<Boolean> filled = bool("Filled", true);
    public final Setting<Boolean> fillCore = bool("FillCore", true);
    public final Setting<Boolean> fillInner = bool("FillInner", true);
    public final Setting<Boolean> fillOuter = bool("FillOuter", true);
    public final Setting<Boolean> fillBase = bool("FillBase", false);
    public final Setting<Boolean> filledDepth = bool("FilledDepth", true);
    public final Setting<Color> filledColor = color("FilledColor", 116, 222, 222, 42);
    public final Setting<Boolean> outline = bool("Outline", true);
    public final Setting<Boolean> outlineCore = bool("OutlineCore", true);
    public final Setting<Boolean> outlineInner = bool("OutlineInner", true);
    public final Setting<Boolean> outlineOuter = bool("OutlineOuter", true);
    public final Setting<Boolean> outlineBase = bool("OutlineBase", false);
    public final Setting<Boolean> outlineDepth = bool("OutlineDepth", true);
    public final Setting<Color> outlineColor = color("OutlineColor", 116, 222, 222, 255);
    public final Setting<Float> lineWidth = num("LineWidth", 1.75f, 0.25f, 8.0f, 0.25f);

    public final Setting<Boolean> throughWall = bool("ThroughWall", true);
    public final Setting<Double> range = num("Range", 16.0, 0.0, 64.0, 0.5);

    public final Setting<Boolean> spin = bool("Spin", true);
    public final Setting<Float> spinSpeed = num("SpinSpeed", 1.9f, 0.0f, 5.0f, 0.1f);
    public final Setting<Boolean> bob = bool("Bob", true);
    public final Setting<Float> bobHeight = num("BobHeight", 0.0f, 0.0f, 3.0f, 0.05f);
    public final Setting<Boolean> baseHeight = bool("BaseHeight", true);
    public final Setting<Float> baseHeightOffset = num("BaseHeightOffset", 0.10000002f, -1.0f, 2.0f, 0.05f);

    private final Set<EndCrystalRenderState> states =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private final Map<EndCrystalRenderState, Model> baseModels =
            Collections.synchronizedMap(new WeakHashMap<>());

    public CrystalChamsModule() {
        super("CrystalChams", "Renders custom chams for end crystals with layer controls.", Category.RENDER);
        INSTANCE = this;

        for (Setting<?> setting : new Setting<?>[]{scale, modelAlpha, renderCore, coreScale,
                renderInner, innerScale, renderOuter, outerScale, renderBase, baseScale,
                filled, fillCore, fillInner, fillOuter, fillBase, filledDepth, filledColor,
                outline, outlineCore, outlineInner, outlineOuter, outlineBase, outlineDepth, outlineColor,
                lineWidth, throughWall, range}) {
            setting.setVisibility(v -> page.getValue() == Page.COLOR);
        }

        spin.setVisibility(v -> page.getValue() == Page.ANIMATION);
        spinSpeed.setVisibility(v -> page.getValue() == Page.ANIMATION && spin.getValue());
        bob.setVisibility(v -> page.getValue() == Page.ANIMATION);
        bobHeight.setVisibility(v -> page.getValue() == Page.ANIMATION && bob.getValue());
        baseHeight.setVisibility(v -> page.getValue() == Page.ANIMATION);
        baseHeightOffset.setVisibility(v -> page.getValue() == Page.ANIMATION && baseHeight.getValue());

        coreScale.setParent(renderCore);
        innerScale.setParent(renderInner);
        outerScale.setParent(renderOuter);
        baseScale.setParent(renderBase);

        fillCore.setParent(filled);
        fillInner.setParent(filled);
        fillOuter.setParent(filled);
        fillBase.setParent(filled);
        filledDepth.setParent(filled);
        filledColor.setParent(filled);

        outlineCore.setParent(outline);
        outlineInner.setParent(outline);
        outlineOuter.setParent(outline);
        outlineBase.setParent(outline);
        outlineDepth.setParent(outline);
        outlineColor.setParent(outline);
        lineWidth.setParent(outline);
    }

    public boolean shouldRender(EndCrystal crystal) {
        if (!isEnabled() || nullCheck() || crystal == null || !crystal.isAlive()) return false;
        return mc.player.distanceToSqr(crystal) <= range.getValue() * range.getValue();
    }

    public void markState(EndCrystal crystal, Object state) {
        if (!(state instanceof EndCrystalRenderState crystalState)) return;
        if (shouldRender(crystal)) states.add(crystalState);
        else states.remove(crystalState);
    }

    public boolean isCrystalState(Object state) {
        return state instanceof EndCrystalRenderState crystalState && states.contains(crystalState);
    }

    public void markBaseModel(Object state, Model model) {
        if (state instanceof EndCrystalRenderState crystalState) baseModels.put(crystalState, model);
    }

    public boolean isBaseModel(Object state, Model model) {
        return state instanceof EndCrystalRenderState crystalState && baseModels.get(crystalState) == model;
    }

    public boolean shouldFill() {
        return isEnabled() && filled.getValue();
    }

    public boolean shouldOutline() {
        return isEnabled() && outline.getValue();
    }

    public boolean shouldCancelVanilla() {
        return isEnabled() && !renderCore.getValue() && !renderInner.getValue() && !renderOuter.getValue() && !renderBase.getValue();
    }

    public int getFillColor() {
        return filledColor.getValue().getRGB();
    }

    public int getOutlineColor() {
        return outlineColor.getValue().getRGB();
    }

    public float getScale() {
        return scale.getValue();
    }

    public float getLineWidth() {
        return lineWidth.getValue();
    }

    public boolean shouldFillDepth() {
        return filledDepth.getValue() && !throughWall.getValue();
    }

    public boolean shouldOutlineDepth() {
        return outlineDepth.getValue() && !throughWall.getValue();
    }

    public int getModelAlphaColor() {
        return (modelAlpha.getValue() << 24) | 0x00FFFFFF;
    }
}
