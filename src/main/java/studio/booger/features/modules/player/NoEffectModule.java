package studio.booger.features.modules.player;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class NoEffectModule extends Module {
    public static NoEffectModule INSTANCE;

    public final Setting<Boolean> levitation = bool("Levitation", true);
    public final Setting<Boolean> slowFalling = bool("SlowFalling", true);
    public final Setting<Boolean> slowness = bool("Slowness", true);

    private boolean wasSuppressingSlowness;

    public NoEffectModule() {
        super("NoEffect", "Disables selected movement effects locally.", Category.PLAYER);
        INSTANCE = this;
    }

    public static boolean disablesLevitation() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.levitation.getValue();
    }

    public static boolean disablesSlowFalling() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.slowFalling.getValue();
    }

    public static boolean disablesSlowness() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.slowness.getValue();
    }

    @Override
    public void onTick() {
        if (nullCheck()) {
            wasSuppressingSlowness = false;
            return;
        }

        if (slowness.getValue()) {
            removeSlownessModifier();
            wasSuppressingSlowness = true;
        } else if (wasSuppressingSlowness) {
            restoreSlownessModifier();
            wasSuppressingSlowness = false;
        }
    }

    @Override
    public void onDisable() {
        restoreSlownessModifier();
        wasSuppressingSlowness = false;
    }

    private void removeSlownessModifier() {
        MobEffects.SLOWNESS.value().removeAttributeModifiers(mc.player.getAttributes());
    }

    private void restoreSlownessModifier() {
        if (nullCheck()) {
            return;
        }

        MobEffectInstance effect = mc.player.getEffect(MobEffects.SLOWNESS);
        if (effect != null) {
            MobEffects.SLOWNESS.value().addAttributeModifiers(mc.player.getAttributes(), effect.getAmplifier());
        }
    }
}
