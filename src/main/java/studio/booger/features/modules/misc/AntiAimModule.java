package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Angles;
import net.minecraft.util.Mth;

public class AntiAimModule extends Module {
    public static AntiAimModule INSTANCE;
    private static final int ANTI_AIM_PRIORITY = 1;

    public final Setting<Double> rotateSpeed = num("RotateSpeed", 50.0, 1.0, 50.0, 1.0);
    public final Setting<Double> pitch = num("Pitch", 90.0, -90.0, 90.0, 1.0);

    private float currentYaw = 0.0f;

    public AntiAimModule() {
        super("AntiAim", "Smoothly spinbots your player silently.", Category.MISC);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        if (mc.player != null) {
            currentYaw = mc.player.getYRot();
        }
    }

    @Override
    public void onDisable() {
        if (Booger.rotationManager != null) {
            Booger.rotationManager.cancel(this);
        }
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || Booger.rotationManager == null) {
            return;
        }
        if (Booger.rotationManager.hasHigherPriorityActive(ANTI_AIM_PRIORITY)) {
            return;
        }

        currentYaw = Mth.wrapDegrees(currentYaw + rotateSpeed.getValue().floatValue());
        float targetPitch = Mth.clamp(pitch.getValue().floatValue(), -90.0f, 90.0f);

        Angles targetAngles = new Angles(currentYaw, targetPitch);
        Booger.rotationManager.sync(
                targetAngles,
                ANTI_AIM_PRIORITY,
                null,
                AntiCheatModule.RotateMode.SMOOTH,
                this,
                this::isEnabled
        );
    }
}
