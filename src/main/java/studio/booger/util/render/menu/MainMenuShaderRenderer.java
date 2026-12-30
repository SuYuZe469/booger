package studio.booger.util.render.menu;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.Booger;
import studio.booger.features.modules.client.ClientSetting;
import studio.booger.util.render.strinova.PostProcessRenderer;
import studio.booger.util.render.strinova.Shader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

public final class MainMenuShaderRenderer {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final long START_NANOS = System.nanoTime();

    private static Shader backgroundShader;
    private static Shader buttonShader;
    private static Shader loadingShader;
    private static boolean backgroundUnavailable;
    private static boolean buttonUnavailable;
    private static boolean loadingUnavailable;
    private static boolean loadingScreenShown;
    private static boolean enabled = true;

    private MainMenuShaderRenderer() {
    }

    public static boolean isEnabled() {
        ClientSetting settings = ClientSetting.getInstance();
        return enabled && (settings == null || settings.theme.getValue());
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isTitleScreenActive() {
        return isEnabled() && MC.screen instanceof TitleScreen;
    }

    public static boolean isMenuBackgroundActive() {
        return isEnabled() && MC.level == null && MC.screen != null;
    }

    public static boolean claimLoadingScreen() {
        if (!isEnabled() || loadingScreenShown) return false;
        loadingScreenShown = true;
        return true;
    }

    public static boolean drawTitleBackground(GuiGraphics graphics) {
        if (!isMenuBackgroundActive()) return false;
        Shader shader = background();
        return shader != null && draw(graphics, shader, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 1.0f, false);
    }

    public static boolean isMenuButtonScreen() {
        return isEnabled() && (MC.screen instanceof TitleScreen
                || MC.screen instanceof SelectWorldScreen
                || MC.screen instanceof JoinMultiplayerScreen);
    }

    public static boolean drawButton(GuiGraphics graphics, int x, int y, int width, int height, float alpha) {
        if (!isMenuButtonScreen()) return false;
        Shader shader = button();
        return shader != null && draw(graphics, shader, x, y, width, height, alpha, true);
    }

    public static boolean drawLoading(GuiGraphics graphics, float alpha) {
        if (!isEnabled()) return false;
        Shader shader = loading();
        return shader != null && draw(graphics, shader, 0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha, true);
    }

    private static Shader background() {
        if (backgroundShader == null && !backgroundUnavailable) {
            try {
                backgroundShader = new Shader("earthhack_menu.vert", "earthhack_menu.frag");
            } catch (Throwable throwable) {
                backgroundUnavailable = true;
                logLoadFailure("menu", throwable);
            }
        }
        return backgroundShader;
    }

    private static Shader button() {
        if (buttonShader == null && !buttonUnavailable) {
            try {
                buttonShader = new Shader("earthhack_menu.vert", "earthhack_menu_button.frag");
            } catch (Throwable throwable) {
                buttonUnavailable = true;
                logLoadFailure("menu button", throwable);
            }
        }
        return buttonShader;
    }

    private static Shader loading() {
        if (loadingShader == null && !loadingUnavailable) {
            try {
                loadingShader = new Shader("earthhack_menu.vert", "earthhack_loading.frag");
            } catch (Throwable throwable) {
                loadingUnavailable = true;
                logLoadFailure("loading", throwable);
            }
        }
        return loadingShader;
    }

    private static boolean draw(GuiGraphics graphics, Shader shader, int x, int y, int width, int height, float alpha, boolean useColor) {
        if (width <= 0 || height <= 0) return false;

        int previousProgram = 0;
        boolean programCaptured = false;
        try {
            graphics.renderDeferredElements();

            previousProgram = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
            programCaptured = true;
            if (!bindMainTarget()) return false;

            Window window = MC.getWindow();
            float scaleX = window.getWidth() / (float) window.getGuiScaledWidth();
            float scaleY = window.getHeight() / (float) window.getGuiScaledHeight();

            GlStateManager._disableDepthTest();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(
                    GL11C.GL_SRC_ALPHA,
                    GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE,
                    GL11C.GL_ONE_MINUS_SRC_ALPHA
            );

            shader.bind();
            shader.set("InputResolution", window.getWidth(), window.getHeight());
            shader.set("time", elapsedSeconds());
            if (useColor) {
                shader.set("color", 1.0, 1.0, 1.0, clamp(alpha));
            }

            PostProcessRenderer.renderRect(
                    x * scaleX,
                    y * scaleY,
                    width * scaleX,
                    height * scaleY,
                    window.getWidth(),
                    window.getHeight()
            );
            return true;
        } catch (Throwable throwable) {
            Booger.LOGGER.error("Failed to render Earthhack menu shader", throwable);
            return false;
        } finally {
            if (programCaptured) {
                GlStateManager._glUseProgram(previousProgram);
            }
            GlStateManager._enableBlend();
        }
    }

    private static boolean bindMainTarget() {
        if (!(MC.getMainRenderTarget().getColorTexture() instanceof GlTexture texture)) return false;

        int framebuffer = texture.getFbo(((GlDevice) RenderSystem.getDevice()).directStateAccess(), null);
        if (framebuffer <= 0) return false;

        Window window = MC.getWindow();
        GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._viewport(0, 0, window.getWidth(), window.getHeight());
        return true;
    }

    private static float elapsedSeconds() {

        return (System.nanoTime() - START_NANOS) / 1_000_000_000.0f * 0.6f;
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static void logLoadFailure(String shader, Throwable throwable) {
        Booger.LOGGER.error("Unable to compile Earthhack {} shader; vanilla rendering will be used for that surface", shader, throwable);
    }
}
