package mixin.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;

import java.awt.Color;

@MixinObfuscate
@Mixin(PauseScreen.class)
public abstract class MixinPauseScreen extends Screen {

    protected MixinPauseScreen(Component component) {
        super(component);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void booger$renderBrand(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        String line1 = "Booger";

        int w1 = this.font.width(line1);
        int fontH = this.font.lineHeight;

        int paddingRight = 5;
        int paddingBottom = 4;

        int y1 = this.height - paddingBottom - fontH;

        int x1 = this.width - paddingRight - w1;

        booger$drawBrightRainbowString(guiGraphics, line1, x1, y1, 0L);
    }

    @Unique
    private void booger$drawBrightRainbowString(GuiGraphics graphics, String text, int startX, int y, long offsetMs) {
        long now = System.currentTimeMillis() + offsetMs;
        int curX = startX;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String ch = String.valueOf(c);

            float hue = ((now + i * 65L) % 1300L) / 1300.0f;

            int color = Color.HSBtoRGB(hue, 0.48f, 1.0f);

            graphics.drawString(this.font, ch, curX, y, color, true);
            curX += this.font.width(ch);
        }
    }
}
