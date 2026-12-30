package mixin.compat;

import studio.booger.features.modules.client.ClientSetting;
import studio.booger.util.compat.IasAccountCompat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "ru.vidtu.ias.IASMinecraft", remap = false)
public class MixinIasMinecraft {

    @Inject(method = "onDraw", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void booger$hideIasAccountLine(Screen screen, Font font, GuiGraphics graphics, CallbackInfo ci) {
        if (!(screen instanceof TitleScreen) || !ClientSetting.isMainMenuBottomLeft()) {
            return;
        }
        IasAccountCompat.markIntercepted();
        ci.cancel();
    }
}
