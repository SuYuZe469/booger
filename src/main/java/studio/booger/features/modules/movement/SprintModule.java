package studio.booger.features.modules.movement;

import studio.booger.features.modules.Module;

public class SprintModule extends Module {
    public enum Mode { Legit, Rage, Directional }
    public final studio.booger.features.settings.Setting<Mode> mode = mode("Mode", Mode.Legit);
    public final studio.booger.features.settings.Setting<Boolean> omni = bool("Omni", false);

    public SprintModule() { super("Sprint", "Modifies sprint", Category.MOVEMENT); }

    @Override public void onTick() {
        if (nullCheck() || mc.screen != null || mc.player.isFallFlying() || mc.player.isInWater() || mc.player.isInLava()) return;
        var input = mc.player.input.keyPresses;
        boolean forward = input.forward();
        boolean moving = forward || input.backward() || input.left() || input.right();
        boolean allowed = mode.getValue() == Mode.Rage ? moving : (mode.getValue() == Mode.Directional ? moving : forward);
        if (omni.getValue()) allowed = moving;
        mc.player.setSprinting(allowed && !mc.player.isShiftKeyDown() && mc.player.getFoodData().hasEnoughFood());
    }
}
