package studio.booger.features.gui.items.buttons;

import studio.booger.features.gui.DescriptionOverlay;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.gui.Widget;
import studio.booger.features.gui.items.Item;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.awt.Color;

public class Button extends Item {
    private boolean state;

    public Button(String name) {
        super(name);
        this.height = 12;
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        boolean hovering = this.isHovering(mouseX, mouseY);
        ClickGuiModule settings = ClickGuiModule.getInstance();

        Color idle = settings != null ? settings.moduleColor.getValue() : new Color(0, 0, 0, 0);
        int idleAlpha = hovering ? Math.min(255, idle.getAlpha() + 30) : idle.getAlpha();
        int idleRgb = withSearchAlpha(new Color(idle.getRed(), idle.getGreen(), idle.getBlue(), idleAlpha).getRGB());
        RenderUtil.rect(context, this.x, this.y, this.x + (float) this.width, this.y + (float) this.height - 0.5f, idleRgb);

        if (this.getState() && settings != null) {
            Color act = settings.activeColor.getValue();
            int baseAlpha = hovering ? Math.min(255, act.getAlpha() + 25) : act.getAlpha();

            if (settings.enableRenderMode.getValue() == ClickGuiModule.EnableRenderMode.FILL) {

                int fillRgb = withSearchAlpha(new Color(act.getRed(), act.getGreen(), act.getBlue(), baseAlpha).getRGB());
                RenderUtil.rect(context, this.x, this.y, this.x + (float) this.width, this.y + (float) this.height - 0.5f, fillRgb);
            } else {

                Color startColor = new Color(act.getRed(), act.getGreen(), act.getBlue(), baseAlpha);
                Color endColor = new Color(act.getRed(), act.getGreen(), act.getBlue(), 0);

                float fadeMultiplier = settings.fadeLength.getValue().floatValue();
                float fadeEnd = this.x + (this.width * fadeMultiplier);

                RenderUtil.horizontalGradient(context, this.x, this.y, fadeEnd, this.y + (float) this.height - 0.5f, startColor, endColor);

                int barAlpha = Math.min(255, baseAlpha + 40);
                int barRgb = withSearchAlpha(new Color(act.getRed(), act.getGreen(), act.getBlue(), barAlpha).getRGB());
                RenderUtil.rect(context, this.x, this.y, this.x + 1.5f, this.y + (float) this.height - 0.5f, barRgb);
            }
        }

        int textColor;
        if (this.getState()) {
            textColor = settings != null ? settings.enabledTextColor.getValue().getRGB() : 0xFFFFFFFF;
        } else {
            textColor = settings != null ? settings.disabledTextColor.getValue().getRGB() : (hovering ? 0xFFD0D0D0 : 0xFF8E8E93);
        }
        textColor = withSearchTextAlpha(textColor);

        float textX;
        if (settings != null && settings.centerText.getValue()) {
            float textWidth = FontRenderUtil.width(this.getName());
            textX = this.x + (this.width - textWidth) / 2.0f;
        } else {
            textX = this.x + 3.5f;
        }

        drawString(this.getName(), textX, this.y + 2.0f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, textColor);
    }

    protected int getSearchAlpha() {
        return 255;
    }

    protected int withSearchTextAlpha(int color) {
        return withSearchAlpha(color);
    }

    protected int withSearchAlpha(int color) {
        int alpha = (color >>> 24) * getSearchAlpha() / 255;
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && this.isHovering(mouseX, mouseY)) {
            this.onMouseClick();
        }
    }

    public void onMouseClick() {
        this.state = !this.state;
        this.toggle();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    public void toggle() {
    }

    public boolean getState() {
        return this.state;
    }

    protected final void offerDescription(Setting<?> setting, int mouseX, int mouseY) {
        if (this.isHovering(mouseX, mouseY)) {
            DescriptionOverlay.offer(setting.getDescription());
        }
    }

    @Override
    public int getHeight() {
        return 12;
    }

    public boolean isHovering(int mouseX, int mouseY) {
        for (Widget widget : BoogerGui.getClickGui().getComponents()) {
            if (!widget.drag) continue;
            return false;
        }
        return (float) mouseX >= this.getX() && (float) mouseX <= this.getX() + (float) this.getWidth() && (float) mouseY >= this.getY() && (float) mouseY < this.getY() + (float) this.height;
    }
}
