package mixin.render;

import studio.booger.Booger;
import studio.booger.event.impl.RunGameLoopEvent;
import studio.booger.features.modules.render.DeadESPModule;
import studio.booger.features.modules.render.ShaderModule;
import studio.booger.features.modules.player.SwitchEatModule;
import studio.booger.features.modules.client.SilentDisconnectModule;
import studio.booger.util.render.StrinovaBlur;
import studio.booger.util.traits.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;

@MixinObfuscate
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    private void booger$markManualDisconnshouldEntityAppearGlowect(net.minecraft.client.gui.screens.Screen screen, boolean waitForServer,
                                                CallbackInfo ci) {
        SilentDisconnectModule.markManualDisconnect((Minecraft) (Object) this);
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void booger$markManualDisconnectWithProgress(net.minecraft.client.gui.screens.Screen screen,
                                                            boolean waitForServer, boolean closeConnection,
                                                            CallbackInfo ci) {
        SilentDisconnectModule.markManualDisconnect((Minecraft) (Object) this);
    }

    @Unique
    private boolean booger$iconApplied = false;
    @Inject(method = "runTick", at = @At("HEAD"))
    private void booger$runTickPre(boolean tick, CallbackInfo ci) {
        Util.EVENT_BUS.post(new RunGameLoopEvent.Pre());

        Minecraft mc = (Minecraft) (Object) this;
        if (mc.getWindow() != null) {
            if (!this.booger$iconApplied) {
                this.booger$iconApplied = true;
                booger$applyCustomIcon(mc.getWindow().handle());
            }
        }
    }

    @Inject(method = "runTick", at = @At("RETURN"))
    private void booger$runTickPost(boolean tick, CallbackInfo ci) {
        Util.EVENT_BUS.post(new RunGameLoopEvent.Post());
    }

    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void didahack$windowTitle(CallbackInfoReturnable<String> cir) {
        Minecraft minecraft = (Minecraft) (Object) this;
        String username = minecraft.getUser() == null ? "" : minecraft.getUser().getName();
        cir.setReturnValue("Booger-1.21.1 " + username);
    }
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void booger$switchEatImmediately(CallbackInfo ci) {
        if (SwitchEatModule.tryStartEating()) {
            ci.cancel();
        }
    }

    @Inject(method = "resizeDisplay", at = @At("TAIL"))
    private void booger$resizeBlurTargets(CallbackInfo ci) {
        StrinovaBlur.onResize();
    }

    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void booger$selectShaderEntities(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (DeadESPModule.isFakeEntity(entity)) {
            cir.setReturnValue(false);
            return;
        }

        Minecraft mc = (Minecraft) (Object) this;
        if (mc.screen != null && entity == mc.player) {
            cir.setReturnValue(false);
            return;
        }

        ShaderModule module = ShaderModule.getInstance();
        if (module != null && module.isEnabled()) {
            boolean selected = module.apply(entity);
            if (selected && Booger.shaderManager != null) Booger.shaderManager.markEntityMaskRequested();
            cir.setReturnValue(selected);
        }
    }
    @Unique
    private static void booger$applyCustomIcon(long windowHandle) {
        if (windowHandle == 0L) return;

        try {
            InputStream stream = Minecraft.class.getResourceAsStream("/assets/booger/textures/title.png");
            if (stream == null) {
                stream = Minecraft.class.getClassLoader().getResourceAsStream("assets/booger/textures/title.png");
            }
            if (stream == null) return;

            BufferedImage image = ImageIO.read(stream);
            stream.close();
            if (image == null) return;

            int width = image.getWidth();
            int height = image.getHeight();
            int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
            ByteBuffer buffer = ByteBuffer.allocateDirect(width * height * 4);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int pixel = pixels[y * width + x];
                    buffer.put((byte) ((pixel >> 16) & 0xFF));
                    buffer.put((byte) ((pixel >> 8) & 0xFF));
                    buffer.put((byte) (pixel & 0xFF));
                    buffer.put((byte) ((pixel >> 24) & 0xFF));
                }
            }
            buffer.flip();
            GLFWImage.Buffer imageBuffer = GLFWImage.malloc(1);
            GLFWImage glfwImage = GLFWImage.malloc();
            glfwImage.set(width, height, buffer);
            imageBuffer.put(0, glfwImage);

            GLFW.glfwSetWindowIcon(windowHandle, imageBuffer);
            imageBuffer.free();
            glfwImage.free();
        } catch (Throwable ignored) {
        }
    }
}
