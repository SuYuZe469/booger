package studio.booger.features.gui.items.buttons;

import studio.booger.Booger;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.gui.Widget;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.awt.Color;

public class BooleanButton extends Button {
    private final Setting<Boolean> setting;

    public BooleanButton(Setting<Boolean> setting) {
        super(setting.getDisplayName());
        this.setting = setting;
        this.height = 11;
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        offerDescription(this.setting, mouseX, mouseY);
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
            float textWidth = FontRenderUtil.width(this.setting.getDisplayName());
            textX = this.x + (this.width - textWidth) / 2.0f;
        } else {
            textX = this.x + 3.5f;
        }

        drawString(this.setting.getDisplayName(), textX, this.y + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, textColor);

        if (this.setting.hasChildren()) {
            int indicatorColor = settings != null
                    ? settings.subIndicatorColor.getValue().getRGB()
                    : 0xFFC8C8C8;

            drawString(this.setting.isExpanded() ? "-" : "+", this.x + this.width - 6.5f,
                    this.y + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f,
                    withSearchTextAlpha(indicatorColor));
        }

    }

    @Override
    public int getHeight() {
        return 11;
    }

    @Override
    public void update() {
        this.setHidden(!this.setting.isVisible());
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 1 && this.isHovering(mouseX, mouseY) && this.setting.hasChildren()) {
            this.setting.toggleExpanded();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.isHovering(mouseX, mouseY)) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        }
    }

    @Override
    public void toggle() {
        this.setting.setValue(!this.setting.getValue());
    }

    @Override
    public boolean getState() {
        return this.setting.getValue();
    }

    @Override
    public boolean isHovering(int mouseX, int mouseY) {
        for (Widget widget : BoogerGui.getClickGui().getComponents()) {
            if (widget.drag) return false;
        }
        return mouseX >= getX() && mouseX <= getX() + getWidth()
                && mouseY >= getY() && mouseY < getY() + height;
    }
}
