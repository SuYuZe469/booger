package studio.booger.features.modules.player;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.manager.TimerManager;

@Oa7hInclude
public class TimerModule extends Module {
    public enum Mode { NORMAL, INTAVE, GRIM }
    public final Setting<Mode> mode = mode("Mode", Mode.NORMAL);
    public final Setting<Float> speed = num("Speed", 1.9f, 0.1f, 15.0f, 0.05f);
    public final Setting<Boolean> lag = bool("Lag", false);
    public final Setting<Float> threshold = num("Threshold", 1.0f, 0.0f, 10.0f, 0.05f);
    public final Setting<Boolean> step = bool("Step", false);

    public TimerModule() {
        super("Timer", "Speeds up the game", Category.PLAYER);
    }

    @Override
    public void onEnable() {
        applyTimer();
    }

    @Override
    public void onTick() {
        applyTimer();
    }

    @Override
    public void onDisable() {
        releaseTimer();
    }

    private void applyTimer() {

        if (Booger.timerManager != null) {
            Booger.timerManager.request(this, getEffectiveSpeed(), TimerManager.PRIORITY_TIMER_MODULE);
        }
    }

    private void releaseTimer() {
        if (Booger.timerManager != null) {
            Booger.timerManager.release(this);
        }
    }

    public float getEffectiveSpeed() {
        float value = speed.getValue();
        if (mode.getValue() == Mode.INTAVE) value = Math.min(value, 1.5f);
        if (mode.getValue() == Mode.GRIM) value = Math.min(value, 1.2f);
        return value;
    }
}
