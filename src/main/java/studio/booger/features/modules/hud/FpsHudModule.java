package studio.booger.features.modules.hud;

public final class FpsHudModule extends TextHudModule {
    public FpsHudModule() {
        super("FPS", "Displays the current client frame rate.", 0.01f, 0.10f);
    }

    @Override
    protected String text() {
        return "FPS: " + mc.getFps();
    }
}
