package studio.booger.features.modules.hud;

import studio.booger.Booger;

import java.util.Locale;

public final class SpeedHudModule extends TextHudModule {
    public SpeedHudModule() {
        super("Speed", "Displays horizontal movement in blocks per second.", 0.01f, 0.19f);
    }

    @Override
    protected String text() {
        double speed = nullCheck() || Booger.speedManager == null ? 0.0 : Booger.speedManager.getSpeedBpS(mc.player);
        return String.format(Locale.ROOT, "Speed: %.2f BPS", speed);
    }
}
