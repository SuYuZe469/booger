package studio.booger.features.gui;

import studio.booger.util.render.menu.MainMenuShaderRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class MainMenuLoadingScreen extends Screen {
    private static final long HOLD_TIME_MS = 6_000L;
    private static final long TOTAL_TIME_MS = 8_000L;

    private final Screen titleScreen;
    private final long startTime = System.currentTimeMillis();
    private long previousFrameNanos = System.nanoTime();
    private float animationAlpha;
    private boolean finished;

    public MainMenuLoadingScreen(Screen titleScreen) {
        super(Component.empty());
        this.titleScreen = titleScreen;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long elapsed = System.currentTimeMillis() - startTime;
        long nowNanos = System.nanoTime();
        float frameDuration = previousFrameNanos == 0L
                ? 0.0f
                : Mth.clamp((nowNanos - previousFrameNanos) / 1_000_000_000.0f, 0.0f, 0.25f);
        previousFrameNanos = nowNanos;

        float target = elapsed < HOLD_TIME_MS ? 1.0f : 0.0f;
        float distance = Math.abs(target - animationAlpha);
        float frameTicks = frameDuration * 60.0f;
        float step = Math.min(10.0f, distance * 0.02f) * 6.7f * frameTicks;
        if (step >= distance) {
            animationAlpha = target;
        } else if (target > animationAlpha) {
            animationAlpha += step;
        } else {
            animationAlpha -= step;
        }

        if (!MainMenuShaderRenderer.drawLoading(graphics, animationAlpha)) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
        }

        if (!finished && elapsed >= TOTAL_TIME_MS) {
            finished = true;
            Minecraft.getInstance().setScreen(titleScreen);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
