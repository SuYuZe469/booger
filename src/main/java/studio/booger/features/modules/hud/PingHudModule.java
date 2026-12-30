package studio.booger.features.modules.hud;

import studio.booger.Booger;

public final class PingHudModule extends TextHudModule {
    public PingHudModule() {
        super("Ping", "Displays the current server latency.", 0.01f, 0.16f);
    }

    @Override
    protected String text() {
        int ping = Booger.serverManager == null ? 0 : Booger.serverManager.getPing();
        return "Ping: " + ping + "ms";
    }
}
