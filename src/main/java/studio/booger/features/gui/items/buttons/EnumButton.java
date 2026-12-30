package studio.booger.features.gui.items.buttons;

import studio.booger.Booger;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.gui.Widget;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.animation.AnimationFlag;
import studio.booger.util.animation.Easing;
import studio.booger.util.render.RenderUtil;
import studio.booger.util.render.ScissorUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;

public class EnumButton extends Button {
    private static final int ROW_HEIGHT = 11;

    public final Setting<Enum<?>> setting;
    private final AnimationFlag expandProgress = new AnimationFlag(Easing.OUT_CUBIC, 180.0f);
    private boolean expanded;

    public EnumButton(Setting<Enum<?>> setting) {
        super(setting.getDisplayName());
        this.setting = setting;
        this.height = ROW_HEIGHT;
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        offerDescription(this.setting, mouseX, mouseY);
        boolean hovering = this.isHovering(mouseX, mouseY);
        RenderUtil.rect(context, this.x, this.y, this.x + (float) this.width, this.y + (float) this.height - 0.5f,
                hovering ? 0x22FFFFFF : 0x0AFFFFFF);

        drawString(this.setting.getDisplayName() + " " + ChatFormatting.GRAY + this.setting.currentEnumName(),
                this.x + 3.0f, this.y + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, -1);
        ClickGuiModule settings = ClickGuiModule.getInstance();
        int indicatorColor = settings != null
                ? settings.subIndicatorColor.getValue().getRGB()
                : 0xFFC8C8C8;

        drawString(this.expanded ? "-" : "+", this.x + this.width - 6.5f,
                this.y + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, indicatorColor);

        float visibleHeight = getVisibleOptionHeight();
        if (visibleHeight <= 0.01f) {
            return;
        }

        int clipTop = Math.round(this.y + ROW_HEIGHT);
        int clipBottom = clipTop + Math.max(1, Math.round(visibleHeight));
        ScissorUtil.enable(context, Math.round(this.x), clipTop, Math.round(this.x + this.width), clipBottom);
        try {
            Enum<?> current = this.setting.getValue();
            float rowY = this.y + ROW_HEIGHT;
            for (Enum<?> value : enumValues()) {
                boolean selected = value == current;
                boolean rowHovered = isOptionHovered(mouseX, mouseY, rowY, visibleHeight);
                int color = selected ? 0x25FFFFFF : (rowHovered ? 0x1AFFFFFF : 0x07FFFFFF);
                RenderUtil.rect(context, this.x, rowY, this.x + (float) this.width, rowY + ROW_HEIGHT - 0.5f, color);

                if (selected) {
                    int accent = Booger.colorManager.getColorWithAlpha(rowY, ClickGuiModule.getInstance().color.getValue().getAlpha());
                    RenderUtil.rect(context, this.x, rowY, this.x + 1.5f, rowY + ROW_HEIGHT - 0.5f, accent);
                }

                drawString(displayName(value), this.x + 4.5f,
                        rowY + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, selected ? -1 : 0xFF7A7A80);
                rowY += ROW_HEIGHT;
            }
        } finally {
            ScissorUtil.disable(context);
        }
    }

    @Override
    public void update() {
        boolean visible = this.setting.isVisible();
        this.setHidden(!visible);
        if (!visible) {
            this.expanded = false;
        }
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        float visibleHeight = getVisibleOptionHeight();
        if (this.expanded && mouseButton == 0 && isOptionAreaHovered(mouseX, mouseY, visibleHeight)) {
            int option = (int) ((mouseY - (this.y + ROW_HEIGHT)) / ROW_HEIGHT);
            Enum<?>[] values = enumValues();
            if (option >= 0 && option < values.length) {
                this.setting.setValue(values[option]);
                this.expanded = false;
                playClickSound();
            }
            return;
        }

        if (!this.isHovering(mouseX, mouseY)) {
            return;
        }

        if (mouseButton == 0) {
            this.setting.increaseEnum();
            playClickSound();
        } else if (mouseButton == 1) {
            this.expanded = !this.expanded;
            playClickSound();
        }
    }

    @Override
    public int getHeight() {
        return ROW_HEIGHT + Math.round(getVisibleOptionHeight());
    }

    @Override
    public boolean getState() {
        return true;
    }

    @Override
    public boolean isHovering(int mouseX, int mouseY) {
        for (Widget widget : BoogerGui.getClickGui().getComponents()) {
            if (widget.drag) return false;
        }
        return mouseX >= getX() && mouseX <= getX() + getWidth()
                && mouseY >= getY() && mouseY < getY() + height;
    }

    private float getVisibleOptionHeight() {
        return enumValues().length * ROW_HEIGHT * expandProgress();
    }

    private float expandProgress() {
        float target = this.expanded ? 1.0f : 0.0f;
        ClickGuiModule settings = ClickGuiModule.getInstance();
        if (settings == null || settings.animation.getValue() == ClickGuiModule.AnimationMode.NONE) {
            this.expandProgress.force(target);
            return target;
        }

        this.expandProgress.setEasing(settings.animation.getValue() == ClickGuiModule.AnimationMode.EXPO
                ? Easing.OUT_EXPO : Easing.OUT_CUBIC);
        return this.expandProgress.getAndUpdate(target);
    }

    private boolean isOptionAreaHovered(int mouseX, int mouseY, float visibleHeight) {
        return mouseX >= this.x && mouseX <= this.x + this.width
                && mouseY >= this.y + ROW_HEIGHT && mouseY < this.y + ROW_HEIGHT + visibleHeight;
    }

    private boolean isOptionHovered(int mouseX, int mouseY, float rowY, float visibleHeight) {
        return isOptionAreaHovered(mouseX, mouseY, visibleHeight)
                && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
    }

    private Enum<?>[] enumValues() {
        Enum<?> current = this.setting.getValue();
        return current == null ? new Enum<?>[0] : current.getDeclaringClass().getEnumConstants();
    }

    private String displayName(Enum<?> value) {
        String text = value.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        StringBuilder result = new StringBuilder(text.length());
        boolean capitalize = true;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            result.append(capitalize ? Character.toUpperCase(character) : character);
            capitalize = character == ' ';
        }
        return result.toString();
    }

    private void playClickSound() {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
}
