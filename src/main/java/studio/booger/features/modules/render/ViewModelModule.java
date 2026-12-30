package studio.booger.features.modules.render;

import studio.booger.features.modules.Module;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import studio.booger.features.settings.Setting;

public class ViewModelModule extends Module {
    private static ViewModelModule INSTANCE;

    public enum Page { General, Swing, Eating }
    public enum SwingAniMode { Vanilla, Smooth, Custom }

    public final Setting<Page> page = mode("Page", Page.General);

    public final Setting<Boolean> noSway = bool("NoSway", true);
    public final Setting<Boolean> mainhandSwap = bool("MainhandSwap", false);
    public final Setting<Boolean> offhandSwap = bool("OffhandSwap", false);

    public final Setting<Float> scaleMainX = num("ScaleMainX", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> scaleMainY = num("ScaleMainY", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> scaleMainZ = num("ScaleMainZ", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> positionMainX = num("PositionMainX", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> positionMainY = num("PositionMainY", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> positionMainZ = num("PositionMainZ", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> rotationMainX = num("RotationMainX", 0.0f, -180.0f, 180.0f, 0.01f);
    public final Setting<Float> rotationMainY = num("RotationMainY", 0.0f, -180.0f, 180.0f, 0.01f);
    public final Setting<Float> rotationMainZ = num("RotationMainZ", 0.0f, -180.0f, 180.0f, 0.01f);

    public final Setting<Float> scaleOffX = num("ScaleOffX", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> scaleOffY = num("ScaleOffY", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> scaleOffZ = num("ScaleOffZ", 0.65f, 0.1f, 5.0f, 0.01f);
    public final Setting<Float> positionOffX = num("PositionOffX", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> positionOffY = num("PositionOffY", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> positionOffZ = num("PositionOffZ", 0.0f, -3.0f, 3.0f, 0.01f);
    public final Setting<Float> rotationOffX = num("RotationOffX", 0.0f, -180.0f, 180.0f, 0.01f);
    public final Setting<Float> rotationOffY = num("RotationOffY", 0.0f, -180.0f, 180.0f, 0.01f);
    public final Setting<Float> rotationOffZ = num("RotationOffZ", 0.0f, -180.0f, 180.0f, 0.01f);
    public final Setting<SwingAniMode> swingAniMode = mode("SwingAniMode", SwingAniMode.Vanilla);
    public final Setting<Boolean> slowAnimation = bool("SwingSpeed", true);
    public final Setting<Integer> slowAnimationVal = num("Value", 15, 1, 50, 1);
    public final Setting<Integer> swingRange = num("SwingRange", 100, 0, 100, 1);
    public final Setting<Boolean> swingX = bool("SwingX", true)
            .description("Enable left/right swing translation in Custom mode.");
    public final Setting<Float> swingXScale = num("SwingXScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Left/right swing amplitude multiplier; 1 is vanilla.");
    public final Setting<Boolean> swingY = bool("SwingY", true)
            .description("Enable up/down swing translation in Custom mode.");
    public final Setting<Float> swingYScale = num("SwingYScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Up/down swing amplitude multiplier; 1 is vanilla.");
    public final Setting<Boolean> swingZ = bool("SwingZ", true)
            .description("Enable forward/back swing translation in Custom mode.");
    public final Setting<Float> swingZScale = num("SwingZScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Forward/back swing amplitude multiplier; 1 is vanilla.");
    public final Setting<Boolean> swingRotateX = bool("SwingRotateX", true)
            .description("Enable pitch rotation during a Custom swing.");
    public final Setting<Float> swingRotateXScale = num("SwingRotateXScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Swing pitch amplitude multiplier; 1 is vanilla.");
    public final Setting<Boolean> swingRotateY = bool("SwingRotateY", true)
            .description("Enable yaw rotation during a Custom swing.");
    public final Setting<Float> swingRotateYScale = num("SwingRotateYScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Swing yaw amplitude multiplier; 1 is vanilla. Keeps the resting grip unchanged.");
    public final Setting<Boolean> swingRotateZ = bool("SwingRotateZ", true)
            .description("Enable roll rotation during a Custom swing.");
    public final Setting<Float> swingRotateZScale = num("SwingRotateZScale", 1.0f, 0.0f, 3.0f, 0.01f)
            .description("Swing roll amplitude multiplier; 1 is vanilla.");

    public final Setting<Boolean> eating = bool("Eating", true);

    public final Setting<Boolean> eatAnimiDebug = bool("EatAnimiDebug", false);
    public final Setting<Boolean> eatingTranslate = bool("EatingTranslate", true);
    public final Setting<Float> eatingTranslateX = num("EatingTranslateX", -0.12000011f, -5.0f, 5.0f, 0.005f)
            .sliderRange(-0.5f, 0.5f).description("View-relative horizontal offset; positive moves right.");
    public final Setting<Float> eatingTranslateY = num("EatingTranslateY", -0.12000011f, -5.0f, 5.0f, 0.005f)
            .sliderRange(-0.5f, 0.5f).description("View-relative vertical offset; positive moves up.");
    public final Setting<Float> eatingTranslateZ = num("EatingTranslateZ", 0.05f, -5.0f, 5.0f, 0.005f)
            .sliderRange(-0.5f, 0.5f).description("View-relative depth offset; positive moves closer, negative moves away.");
    public final Setting<Boolean> eatingRotate = bool("EatingRotate", true);
    public final Setting<Float> eatingRotateX = num("EatingRotateX", 12.0f, -180.0f, 180.0f, 0.01f)
            .sliderRange(-45.0f, 45.0f);
    public final Setting<Float> eatingRotateY = num("EatingRotateY", 4.339996f, -180.0f, 180.0f, 0.01f)
            .sliderRange(-45.0f, 45.0f);
    public final Setting<Float> eatingRotateZ = num("EatingRotateZ", 17.349995f, -180.0f, 180.0f, 0.01f)
            .sliderRange(-45.0f, 45.0f);
    public final Setting<Boolean> eatingScale = bool("EatingScale", true);
    public final Setting<Float> eatingScaleX = num("EatingScaleX", 0.6f, 0.1f, 5.0f, 0.01f)
            .sliderRange(0.1f, 1.5f);
    public final Setting<Float> eatingScaleY = num("EatingScaleY", 0.6f, 0.1f, 5.0f, 0.01f)
            .sliderRange(0.1f, 1.5f);
    public final Setting<Float> eatingScaleZ = num("EatingScaleZ", 0.6f, 0.1f, 5.0f, 0.01f)
            .sliderRange(0.1f, 1.5f);
    public final Setting<Float> eatFactor = num("EatingFactor", 6.2000003f, 0.1f, 500.0f, 0.1f)
            .sliderRange(0.1f, 20.0f);

    public ViewModelModule() {
        super("ViewModel", "First-person held item transform editor.", Category.RENDER);
        INSTANCE = this;

        for (Setting<?> setting : new Setting<?>[]{noSway, mainhandSwap, offhandSwap,
                scaleMainX, scaleMainY, scaleMainZ, positionMainX, positionMainY, positionMainZ,
                rotationMainX, rotationMainY, rotationMainZ,
                scaleOffX, scaleOffY, scaleOffZ, positionOffX, positionOffY, positionOffZ,
                rotationOffX, rotationOffY, rotationOffZ}) {
            setting.setVisibility(v -> page.getValue() == Page.General);
        }
        for (Setting<?> setting : new Setting<?>[]{swingAniMode, slowAnimation, swingRange}) {
            setting.setVisibility(v -> page.getValue() == Page.Swing);
        }
        slowAnimationVal.setVisibility(v -> page.getValue() == Page.Swing && slowAnimation.getValue());
        for (Setting<?> setting : new Setting<?>[]{swingX, swingY, swingZ,
                swingRotateX, swingRotateY, swingRotateZ}) {
            setting.setVisibility(v -> isCustomSwingPage());
        }
        swingXScale.setVisibility(v -> isCustomSwingPage() && swingX.getValue());
        swingYScale.setVisibility(v -> isCustomSwingPage() && swingY.getValue());
        swingZScale.setVisibility(v -> isCustomSwingPage() && swingZ.getValue());
        swingRotateXScale.setVisibility(v -> isCustomSwingPage() && swingRotateX.getValue());
        swingRotateYScale.setVisibility(v -> isCustomSwingPage() && swingRotateY.getValue());
        swingRotateZScale.setVisibility(v -> isCustomSwingPage() && swingRotateZ.getValue());

        eating.setVisibility(v -> page.getValue() == Page.Eating);
        for (Setting<?> setting : new Setting<?>[]{eatAnimiDebug, eatingTranslate, eatingRotate, eatingScale, eatFactor}) {
            setting.setVisibility(v -> page.getValue() == Page.Eating && eating.getValue());
        }
        for (Setting<?> setting : new Setting<?>[]{eatingTranslateX, eatingTranslateY, eatingTranslateZ}) {
            setting.setVisibility(v -> page.getValue() == Page.Eating && eating.getValue() && eatingTranslate.getValue());
        }
        for (Setting<?> setting : new Setting<?>[]{eatingRotateX, eatingRotateY, eatingRotateZ}) {
            setting.setVisibility(v -> page.getValue() == Page.Eating && eating.getValue() && eatingRotate.getValue());
        }
        for (Setting<?> setting : new Setting<?>[]{eatingScaleX, eatingScaleY, eatingScaleZ}) {
            setting.setVisibility(v -> page.getValue() == Page.Eating && eating.getValue() && eatingScale.getValue());
        }
    }

    private boolean isCustomSwingPage() {
        return page.getValue() == Page.Swing && swingAniMode.getValue() == SwingAniMode.Custom;
    }

    public boolean isEating(InteractionHand hand) {
        return eating.getValue()
                && mc.player != null
                && mc.player.isUsingItem()
                && hand == mc.player.getUsedItemHand()
                && mc.player.getUseItem().has(DataComponents.FOOD);
    }

    public boolean isEatingDebug(InteractionHand hand) {
        if (!eating.getValue() || !eatAnimiDebug.getValue() || mc.player == null) return false;
        if (mc.player.getOffhandItem().has(DataComponents.FOOD) && !mc.player.getMainHandItem().has(DataComponents.FOOD)) {
            return hand == InteractionHand.OFF_HAND;
        }
        return hand == InteractionHand.MAIN_HAND;
    }

    public static ViewModelModule getInstance() {
        return INSTANCE;
    }

    public float getSwingProgress(float progress) {
        float limit = Math.clamp(swingRange.getValue() / 100.0f, 0.0f, 1.0f);
        if (limit >= 1.0f) return progress;
        if (limit <= 0.0f) return 0.0f;

        float phase = Math.clamp(progress, 0.0f, 1.0f);

        if (phase <= limit) {
            float t = phase / limit;
            return limit * (t + t * t - t * t * t);
        }
        float t = (phase - limit) / (1.0f - limit);
        return limit * (1.0f - t * t * (3.0f - 2.0f * t));
    }
}
