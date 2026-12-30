package mixin.render.gui;

import studio.booger.Booger;
import studio.booger.features.gui.MainMenuLoadingScreen;
import studio.booger.features.modules.client.ClientSetting;
import studio.booger.util.compat.IasAccountCompat;
import studio.booger.util.render.menu.MainMenuShaderRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import tech.Oa7hTeam.obfuscate.mixin.MixinObfuscate;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

@MixinObfuscate
@Mixin(TitleScreen.class)
public abstract class MixinTitleScreen extends Screen {

    @Unique
    private int booger$menuBottom = -1;

    @Unique
    private boolean booger$bottomLeftApplied;

    @Unique
    private Set<AbstractWidget> booger$knownWidgets;

    @Unique
    private int booger$shiftX;

    @Unique
    private int booger$shiftY;

    @Unique
    private Set<AbstractWidget> booger$shiftedWidgets;

    protected MixinTitleScreen(Component component) {
        super(component);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void booger$showEarthhackLoadingTransition(CallbackInfo ci) {
        booger$applyBottomLeftLayout();
        if (MainMenuShaderRenderer.claimLoadingScreen()) {
            Minecraft.getInstance().setScreen(new MainMenuLoadingScreen((Screen) (Object) this));
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void booger$syncBottomLeftLayout(CallbackInfo ci) {
        boolean wanted = ClientSetting.isMainMenuBottomLeft();
        if (wanted == booger$bottomLeftApplied) {
            return;
        }
        if (wanted) {
            booger$applyBottomLeftLayout();
        } else {
            booger$revertBottomLeftLayout();
        }
    }

    @Unique
    private void booger$revertBottomLeftLayout() {
        booger$bottomLeftApplied = false;
        if (booger$shiftedWidgets != null) {
            for (AbstractWidget widget : booger$shiftedWidgets) {
                widget.setX(widget.getX() - booger$shiftX);
                widget.setY(widget.getY() - booger$shiftY);
            }
            booger$shiftedWidgets.clear();
        }
        booger$shiftX = 0;
        booger$shiftY = 0;
        booger$menuBottom = -1;
    }

    @Unique
    private void booger$applyBottomLeftLayout() {
        booger$bottomLeftApplied = ClientSetting.isMainMenuBottomLeft();
        booger$menuBottom = -1;
        booger$shiftX = 0;
        booger$shiftY = 0;
        if (booger$knownWidgets == null) {
            booger$knownWidgets = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        booger$knownWidgets.clear();
        if (booger$shiftedWidgets == null) {
            booger$shiftedWidgets = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        booger$shiftedWidgets.clear();
        if (!booger$bottomLeftApplied) {
            return;
        }

        List<AbstractWidget> panel = new ArrayList<>();
        int center = this.width / 2;
        int top = this.height / 4;
        for (GuiEventListener child : this.children()) {
            if (!(child instanceof AbstractWidget widget)) continue;
            if (widget instanceof PlainTextButton) continue;
            if (widget.getY() < top) continue;
            if (widget.getX() < center - 160 || widget.getRight() > center + 160) continue;
            panel.add(widget);
        }
        booger$snapshotWidgets();
        if (panel.isEmpty()) {
            return;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (AbstractWidget widget : panel) {
            minX = Math.min(minX, widget.getX());
            minY = Math.min(minY, widget.getY());
            maxX = Math.max(maxX, widget.getRight());
            maxY = Math.max(maxY, widget.getBottom());
        }

        int margin = 6;
        int dx = margin - minX;
        int dy = (this.height - booger$bottomReserve()) - maxY;
        dy = Math.max(dy, -minY);
        dx = Math.min(dx, this.width - margin - maxX);

        for (AbstractWidget widget : panel) {
            widget.setX(widget.getX() + dx);
            widget.setY(widget.getY() + dy);
            booger$shiftedWidgets.add(widget);
        }
        booger$menuBottom = maxY + dy;
        booger$shiftX = dx;
        booger$shiftY = dy;
    }

    @Unique
    private void booger$snapshotWidgets() {
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget widget) {
                booger$knownWidgets.add(widget);
            }
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void booger$shiftLateMenuWidgets(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!booger$bottomLeftApplied || booger$knownWidgets == null) {
            return;
        }
        int center = this.width / 2;
        int top = this.height / 4;
        for (GuiEventListener child : this.children()) {
            if (!(child instanceof AbstractWidget widget)) continue;
            if (!booger$knownWidgets.add(widget)) continue;
            if (widget instanceof PlainTextButton) continue;
            if (widget.getY() < top) continue;
            if (widget.getX() < center - 160 || widget.getRight() > center + 160) continue;
            widget.setX(widget.getX() + booger$shiftX);
            widget.setY(widget.getY() + booger$shiftY);
            booger$shiftedWidgets.add(widget);
        }
    }

    @Unique
    private int booger$bottomReserve() {
        return this.font.lineHeight * 3 + 12;
    }

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"
            )
    )
    private void booger$cancelVersionDraw(GuiGraphics instance, Font font, String text, int x, int y, int color) {
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void booger$renderBottomLeftBrand(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (ClientSetting.isMainMenuBottomLeft()) {
            booger$renderAccountLine(guiGraphics);
        }

        String line1 = "Booger";

        int fontH = this.font.lineHeight;
        int paddingLeft = 4;
        int paddingBottom = 4;

        int y1 = this.height - paddingBottom - fontH;

        booger$drawBrightRainbowString(guiGraphics, line1, paddingLeft, y1, 0L);
    }

    @Unique
    private void booger$renderAccountLine(GuiGraphics graphics) {

        if (IasAccountCompat.isLoaded() && !IasAccountCompat.isInterceptActive()) {
            return;
        }

        String name = IasAccountCompat.currentAccountName();
        if (name.isEmpty()) {
            return;
        }

        Component line = Component.translatable("booger.menu.account", name);
        int color = Booger.colorManager != null
                ? Booger.colorManager.getColorWithAlpha(0.0f, 255)
                : 0xFFA855F7;
        int baseY = booger$menuBottom > 0
                ? booger$menuBottom
                : this.height - booger$bottomReserve();

        graphics.drawString(this.font, line, 6, baseY + 2, color, true);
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
