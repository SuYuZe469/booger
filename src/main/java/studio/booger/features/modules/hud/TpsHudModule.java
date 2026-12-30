package studio.booger.features.modules.hud;

import studio.booger.Booger;

import java.util.Locale;

public final class TpsHudModule extends TextHudModule {
    public TpsHudModule() {
        super("TPS", "Displays the server tick rate.", 0.01f, 0.13f);
    }

    @Override
    protected String text() {
        float tps = Booger.serverManager == null ? 20.0f : Booger.serverManager.getTps();
        return String.format(Locale.ROOT, "TPS: %.1f", tps);
    }
}
