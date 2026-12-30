package studio.booger.features.modules.movement;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.world.entity.ai.attributes.Attributes;

public class StepModule extends Module {
    public final Setting<Mode> mode = mode("Mode", Mode.VANILLA);
    public final Setting<Float> height = num("Height", 2.5f, 0.6f, 5f);

    public StepModule() {
        super("Step", "step..", Category.MOVEMENT);
        height.setVisibility(value -> mode.getValue() != Mode.NORMAL);
    }

    private float prev;

    @Override
    public void onEnable() {
        if (nullCheck()) {
            prev = 0.6f;
            return;
        }
        HoleSnapModule holeSnap = Booger.moduleManager == null ? null
                : Booger.moduleManager.getModuleByClass(HoleSnapModule.class);
        if (holeSnap != null && holeSnap.isEnabled() && holeSnap.hasStepOverride()) {

            prev = holeSnap.getSavedStepHeight();
        } else {
            prev = mc.player.maxUpStep();
        }
    }

    @Override
    public void onDisable() {
        if (nullCheck()) return;
        HoleSnapModule holeSnap = Booger.moduleManager == null ? null
                : Booger.moduleManager.getModuleByClass(HoleSnapModule.class);
        if (holeSnap != null && holeSnap.isEnabled() && holeSnap.step.getValue()) {

            mc.player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(holeSnap.stepHeight.getValue());
        } else {
            mc.player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(prev);
        }
    }

    @Override
    public void onTick() {
        if (nullCheck()) return;
        mc.player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(height.getValue());
    }

    public float getSavedStepHeight() {
        return prev;
    }

    public enum Mode {
        VANILLA,
        NORMAL
    }
}
