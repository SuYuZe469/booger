package studio.booger.features.gui.items.buttons;

import studio.booger.Booger;
import studio.booger.features.gui.BoogerGui;
import studio.booger.features.gui.Widget;
import studio.booger.features.modules.client.ClickGuiModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class Slider extends Button {
    private final Number min;
    private final Number max;
    private final double difference;
    public Setting<Number> setting;
    private boolean editing;
    private boolean dragging;
    private String input = "";

    public Slider(Setting<Number> setting) {
        super(setting.getDisplayName());
        this.setting = setting;
        this.min = setting.getSliderMin();
        this.max = setting.getSliderMax();
        this.difference = this.max.doubleValue() - this.min.doubleValue();
        this.height = 11;
    }

    @Override
    public void drawScreen(GuiGraphics context, int mouseX, int mouseY, float partialTicks) {
        offerDescription(this.setting, mouseX, mouseY);
        if (!editing && dragging) this.dragSetting(mouseX);
        boolean hovering = this.isHovering(mouseX, mouseY);

        RenderUtil.rect(context, this.x, this.y, this.x + (float) this.width, this.y + (float) this.height - 0.5f,
                hovering ? 0x22FFFFFF : 0x0AFFFFFF);

        float fillWidth = (this.setting.getValue()).floatValue() <= this.min.floatValue() ? 0 : ((float) this.width) * this.partialMultiplier();
        int accent = Booger.colorManager.getColorWithAlpha(y, ClickGuiModule.getInstance().color.getValue().getAlpha());
        RenderUtil.rect(context, this.x, this.y, this.x + fillWidth, this.y + (float) this.height - 0.5f, (accent & 0x00FFFFFF) | 0x33000000);

        if (fillWidth > 1.0f) {
            RenderUtil.rect(context, this.x + fillWidth - 1.0f, this.y, this.x + fillWidth, this.y + (float) this.height - 0.5f, accent);
        }

        String value = editing ? input + StringButton.getIdleSign()
                : String.valueOf(this.setting.getValue() instanceof Float ? this.setting.getValue() : Double.valueOf(this.setting.getValue().doubleValue()));
        drawString(this.setting.getDisplayName() + " " + ChatFormatting.GRAY + value, this.x + 3.0f, this.y + 1.5f - (float) BoogerGui.getClickGui().getTextOffset() - 6.0f, -1);
    }

    @Override
    public int getHeight() {
        return 11;
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 1 && this.isHovering(mouseX, mouseY)) {
            dragging = false;
            editing = true;
            input = String.valueOf(setting.getValue());
            return;
        }
        if (mouseButton == 0 && !editing && this.isHovering(mouseX, mouseY)) {
            dragging = true;
            this.setSettingFromX(mouseX);
        }
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY, int releaseButton) {
        if (releaseButton == 0) dragging = false;
    }

    @Override
    public void onKeyTyped(String typedChar, int keyCode) {
        if (editing && typedChar.length() == 1 && "0123456789+-.eE".indexOf(typedChar.charAt(0)) >= 0) {
            input += typedChar;
        }
    }

    @Override
    public boolean onKeyPressed(int key) {
        if (!editing) return false;
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (input.isBlank()) {
                setting.reset();
                editing = false;
                return true;
            }
            try {
                setNumberValue(Double.parseDouble(input), false);
                editing = false;
            } catch (NumberFormatException ignored) {
            }
        } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
        } else if (key == GLFW.GLFW_KEY_ESCAPE) {
            editing = false;
        }
        return true;
    }

    @Override
    public boolean isHovering(int mouseX, int mouseY) {
        for (Widget widget : BoogerGui.getClickGui().getComponents()) {
            if (!widget.drag) continue;
            return false;
        }
        return (float) mouseX >= this.getX() && (float) mouseX <= this.getX() + (float) this.getWidth() && (float) mouseY >= this.getY() && (float) mouseY < this.getY() + (float) this.height;
    }

    @Override
    public void update() {
        this.setHidden(!this.setting.isVisible());
    }

    private void dragSetting(int mouseX) {
        this.setSettingFromX(mouseX);
    }

    private void setSettingFromX(int mouseX) {
        double percent = Math.max(0.0, Math.min(1.0, ((double) mouseX - this.x) / ((double) this.width)));
        double result = this.min.doubleValue() + this.difference * percent;
        setNumberValue(result, true);
    }

    private void setNumberValue(double value, boolean applyStep) {
        double result = applyStep ? snap(value) : value;
        if (this.setting.getValue() instanceof Double) {
            this.setting.setValue(result);
        } else if (this.setting.getValue() instanceof Float) {
            this.setting.setValue((float) result);
        } else if (this.setting.getValue() instanceof Integer) {
            this.setting.setValue((int) Math.round(result));
        } else if (this.setting.getValue() instanceof Long) {
            this.setting.setValue(Math.round(result));
        } else if (this.setting.getValue() instanceof Short) {
            this.setting.setValue((short) Math.round(result));
        } else if (this.setting.getValue() instanceof Byte) {
            this.setting.setValue((byte) Math.round(result));
        }
    }

    private double snap(double value) {
        Number step = this.setting.getStep();
        if (step == null || step.doubleValue() <= 0.0) {
            return Math.round(10.0 * value) / 10.0;
        }

        double min = this.min.doubleValue();
        double max = this.max.doubleValue();
        double snapped = min + Math.round((value - min) / step.doubleValue()) * step.doubleValue();
        return Math.max(min, Math.min(max, snapped));
    }

    private float middle() {
        return this.max.floatValue() - this.min.floatValue();
    }

    private float part() {
        return (this.setting.getValue()).floatValue() - this.min.floatValue();
    }

    private float partialMultiplier() {
        return Math.clamp(this.part() / this.middle(), 0.0f, 1.0f);
    }
}
